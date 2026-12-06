package ma.locavite.sale.service;

import ma.locavite.common.config.RedisConfig;
import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.domain.SaleStatus;
import ma.locavite.sale.domain.VehicleCondition;
import ma.locavite.sale.dto.SaleListingFilter;
import ma.locavite.sale.dto.SaleListingRequest;
import ma.locavite.sale.dto.SaleListingResponse;
import ma.locavite.sale.dto.SaleListingSearchFilter;
import ma.locavite.sale.dto.MlEstimateRequest;
import ma.locavite.sale.dto.MlEstimateResponse;
import ma.locavite.sale.dto.PriceEstimateResponse;
import ma.locavite.sale.exception.SaleListingNotFoundException;
import ma.locavite.sale.exception.VinAlreadyExistsException;
import ma.locavite.sale.event.SaleListingPublishedEvent;
import ma.locavite.sale.event.SaleListingSoldEvent;
import ma.locavite.sale.mapper.SaleListingMapper;
import ma.locavite.sale.repository.SaleListingRepository;
import ma.locavite.sale.spec.SaleListingSpecifications;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.exception.VehicleNotFoundException;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.vehicle.service.CurrentUserService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class SaleListingService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SaleListingRepository repository;
    private final VehicleRepository vehicleRepository;
    private final SaleListingMapper mapper;
    private final CurrentUserService currentUser;
    private final ApplicationEventPublisher eventPublisher;
    private final MlPricingClient mlPricingClient;

    public SaleListingService(
            SaleListingRepository repository,
            VehicleRepository vehicleRepository,
            SaleListingMapper mapper,
            CurrentUserService currentUser) {
        this(repository, vehicleRepository, mapper, currentUser, null, null);
    }

    public SaleListingService(
            SaleListingRepository repository,
            VehicleRepository vehicleRepository,
            SaleListingMapper mapper,
            CurrentUserService currentUser,
            ApplicationEventPublisher eventPublisher) {
        this(repository, vehicleRepository, mapper, currentUser, eventPublisher, null);
    }

    @Autowired
    public SaleListingService(
            SaleListingRepository repository,
            VehicleRepository vehicleRepository,
            SaleListingMapper mapper,
            CurrentUserService currentUser,
            ApplicationEventPublisher eventPublisher,
            @Autowired(required = false) MlPricingClient mlPricingClient) {
        this.repository = repository;
        this.vehicleRepository = vehicleRepository;
        this.mapper = mapper;
        this.currentUser = currentUser;
        this.eventPublisher = eventPublisher;
        this.mlPricingClient = mlPricingClient;
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    public SaleListingResponse create(SaleListingRequest request) {
        validateCondition(request);
        Long currentUserId = currentUser.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Utilisateur non authentifié"));

        Vehicle vehicle = vehicleRepository.findById(request.vehicleId())
                .orElseThrow(() -> new VehicleNotFoundException(request.vehicleId()));

        if (!canManageVehicle(vehicle, currentUserId)) {
            throw new AccessDeniedException("Vous ne pouvez créer une annonce que pour vos propres véhicules");
        }

        String vin = normalizeVin(request.numeroChassis());
        if (vin != null && repository.existsByNumeroChassisIgnoreCaseAndDeletedFalse(vin)) {
            throw new VinAlreadyExistsException(vin);
        }

        SaleListing listing = mapper.toEntity(request);
        listing.setVehicle(vehicle);
        listing.setAgenceId(vehicle.getAgenceId());
        listing.setCode(generateUniqueCode());
        listing.setNumeroChassis(vin);
        listing.setDeleted(false);

        if (request.prixNego() != null) {
            listing.setPrixNego(request.prixNego());
        } else {
            listing.setPrixNego(false);
        }

        if (request.premierProprietaire() != null) {
            listing.setPremierProprietaire(request.premierProprietaire());
        } else {
            listing.setPremierProprietaire(request.etat() == VehicleCondition.NEW);
        }

        if (request.nombreProprietaires() != null) {
            listing.setNombreProprietaires(request.nombreProprietaires());
        } else {
            listing.setNombreProprietaires(request.etat() == VehicleCondition.NEW ? 0 : 1);
        }

        SaleStatus statut = request.statut() != null ? request.statut() : SaleStatus.DRAFT;
        listing.setStatut(statut);
        if (statut == SaleStatus.PUBLISHED) {
            listing.setPublishedAt(Instant.now());
        } else if (statut == SaleStatus.SOLD) {
            listing.setSoldAt(Instant.now());
        }

        SaleListing saved = repository.save(listing);
        return mapper.toResponse(saved);
    }

    public SaleListingResponse getById(Long id) {
        SaleListing listing = repository.findById(id)
                .filter(l -> !Boolean.TRUE.equals(l.getDeleted()))
                .orElseThrow(() -> new SaleListingNotFoundException(id));

        if (listing.getStatut() == SaleStatus.ARCHIVED) {
            throw new SaleListingNotFoundException(id);
        }

        if (listing.getStatut() == SaleStatus.DRAFT && !canManage(listing)) {
            throw new SaleListingNotFoundException(id);
        }

        return mapper.toResponse(listing);
    }

    public Page<SaleListingResponse> search(SaleListingFilter filter, Pageable pageable) {
        boolean isOwnerFilteringOwn = filter != null
                && filter.agenceId() != null
                && currentUser.getCurrentUserId().filter(uid -> uid.equals(filter.agenceId())).isPresent();

        boolean onlyPublished = !currentUser.isAdmin() && !isOwnerFilteringOwn;

        return repository.findAll(SaleListingSpecifications.search(filter, onlyPublished), pageable)
                .map(mapper::toResponse);
    }

    @Cacheable(value = RedisConfig.CACHE_SALE_SEARCH, keyGenerator = "md5KeyGenerator")
    public Page<SaleListingResponse> searchPublished(SaleListingSearchFilter filter, Pageable pageable) {
        validateSearchFilter(filter);
        Pageable sortedPageable = normalizeSearchPageable(pageable);
        return repository.findAll(SaleListingSpecifications.publicSearch(filter), sortedPageable)
                .map(mapper::toResponse);
    }

    public PriceEstimateResponse estimatePrice(SaleListingSearchFilter filter) {
        validateSearchFilter(filter);
        Page<SaleListing> comparable = repository.findAll(
                SaleListingSpecifications.publicSearch(filter),
                PageRequest.of(0, 100)
        );
        List<BigDecimal> prices = comparable.getContent().stream()
                .map(SaleListing::getPrixVente)
                .filter(java.util.Objects::nonNull)
                .filter(price -> price.compareTo(BigDecimal.ZERO) > 0)
                .sorted()
                .toList();

        if (mlPricingClient != null && hasVehicleCharacteristics(filter)) {
            Optional<MlEstimateResponse> mlEstimate = mlPricingClient.estimatePrice(toMlEstimateRequest(filter));
            if (mlEstimate.isPresent()) {
                MlEstimateResponse ml = mlEstimate.get();
                BigDecimal estimated = scaleRound500(ml.prixEstime());
                BigDecimal minPrice = ml.fourchetteMin() != null
                        ? scaleRound500(ml.fourchetteMin())
                        : estimated.multiply(new BigDecimal("0.90")).setScale(0, RoundingMode.HALF_UP);
                BigDecimal maxPrice = ml.fourchetteMax() != null
                        ? scaleRound500(ml.fourchetteMax())
                        : estimated.multiply(new BigDecimal("1.10")).setScale(0, RoundingMode.HALF_UP);
                return new PriceEstimateResponse(
                        estimated,
                        minPrice,
                        maxPrice,
                        prices.size(),
                        ml.confiance(),
                        ml.featureImportance() != null ? ml.featureImportance() : Map.of(),
                        "ML"
                );
            }
        }

        if (!prices.isEmpty()) {
            int middle = prices.size() / 2;
            BigDecimal estimated = prices.size() % 2 == 1
                    ? prices.get(middle)
                    : prices.get(middle - 1).add(prices.get(middle)).divide(BigDecimal.valueOf(2), RoundingMode.HALF_UP);
            return new PriceEstimateResponse(
                    estimated.setScale(0, RoundingMode.HALF_UP),
                    prices.get(0).setScale(0, RoundingMode.HALF_UP),
                    prices.get(prices.size() - 1).setScale(0, RoundingMode.HALF_UP),
                    prices.size(),
                    null,
                    Map.of(),
                    "HEURISTIC"
            );
        }

        if (!hasVehicleCharacteristics(filter)) {
            return new PriceEstimateResponse(null, null, null, 0);
        }

        return computeHeuristicRuleEstimate(filter);
    }

    private boolean hasVehicleCharacteristics(SaleListingSearchFilter filter) {
        return (filter.marque() != null && !filter.marque().isBlank())
                || (filter.modele() != null && !filter.modele().isBlank())
                || (filter.categorie() != null && !filter.categorie().isBlank());
    }

    private MlEstimateRequest toMlEstimateRequest(SaleListingSearchFilter filter) {
        int annee = resolveReferenceYear(filter);
        int kilometrage = filter.kilometrageMax() != null
                ? filter.kilometrageMax()
                : (filter.etat() == VehicleCondition.NEW ? 0 : 65000);
        return new MlEstimateRequest(
                filter.marque() != null && !filter.marque().isBlank() ? filter.marque().trim() : "Dacia",
                filter.modele() != null && !filter.modele().isBlank() ? filter.modele().trim() : "Logan",
                annee,
                kilometrage,
                filter.carburant() != null ? filter.carburant().name() : "DIESEL",
                filter.transmission() != null ? filter.transmission().name() : "MANUELLE",
                filter.categorie() != null && !filter.categorie().isBlank() ? filter.categorie().trim() : "Citadine",
                filter.ville() != null && !filter.ville().isBlank() ? filter.ville().trim() : "Casablanca"
        );
    }

    private PriceEstimateResponse computeHeuristicRuleEstimate(SaleListingSearchFilter filter) {
        int currentYear = Year.now().getValue();
        int annee = resolveReferenceYear(filter);
        int age = Math.max(0, currentYear - annee);
        int km = filter.kilometrageMax() != null ? filter.kilometrageMax() : (filter.etat() == VehicleCondition.NEW ? 0 : 65000);

        double basePrice = resolveCategoryBasePrice(filter.categorie(), filter.marque());
        double depreciation = Math.pow(0.915, age);
        double mileageFactor = Math.max(0.58, 1.0 - (km / 480000.0));
        double fuelFactor = filter.carburant() == null ? 1.0 : switch (filter.carburant()) {
            case DIESEL -> 1.06;
            case HYBRIDE -> 1.14;
            case ELECTRIQUE -> 1.18;
            case ESSENCE -> 0.94;
        };
        double transFactor = filter.transmission() != null && filter.transmission().name().equals("AUTOMATIQUE") ? 1.09 : 1.0;

        BigDecimal estimated = scaleRound500(BigDecimal.valueOf(basePrice * depreciation * mileageFactor * fuelFactor * transFactor));
        BigDecimal minPrice = scaleRound500(estimated.multiply(new BigDecimal("0.90")));
        BigDecimal maxPrice = scaleRound500(estimated.multiply(new BigDecimal("1.10")));
        return new PriceEstimateResponse(estimated, minPrice, maxPrice, 0, 0.55, Map.of(), "HEURISTIC");
    }

    private int resolveReferenceYear(SaleListingSearchFilter filter) {
        if (filter.anneeMin() != null && filter.anneeMax() != null) {
            return (filter.anneeMin() + filter.anneeMax()) / 2;
        }
        if (filter.anneeMin() != null) {
            return filter.anneeMin();
        }
        if (filter.anneeMax() != null) {
            return filter.anneeMax();
        }
        return Year.now().getValue() - 4;
    }

    private double resolveCategoryBasePrice(String categorie, String marque) {
        String brand = marque != null ? marque.trim().toLowerCase(Locale.ROOT) : "";
        if (brand.contains("mercedes") || brand.contains("bmw") || brand.contains("audi")) {
            return 420000.0;
        }
        String cat = categorie != null ? categorie.trim().toLowerCase(Locale.ROOT) : "";
        if (cat.contains("luxe")) {
            return 430000.0;
        }
        if (cat.contains("suv")) {
            return 285000.0;
        }
        if (cat.contains("berline")) {
            return 260000.0;
        }
        return 175000.0;
    }

    private BigDecimal scaleRound500(BigDecimal value) {
        return value.divide(BigDecimal.valueOf(500), 0, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(500));
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    public SaleListingResponse update(Long id, SaleListingRequest request) {
        validateCondition(request);
        SaleListing listing = findManageable(id);

        if (request.vehicleId() != null && !request.vehicleId().equals(listing.getVehicle().getId())) {
            Vehicle newVehicle = vehicleRepository.findById(request.vehicleId())
                    .orElseThrow(() -> new VehicleNotFoundException(request.vehicleId()));
            if (!canManageVehicle(newVehicle, listing.getAgenceId())) {
                throw new AccessDeniedException("Le véhicule associé doit appartenir à votre agence");
            }
            listing.setVehicle(newVehicle);
            listing.setAgenceId(newVehicle.getAgenceId());
        }

        String vin = normalizeVin(request.numeroChassis());
        if (vin != null && repository.existsByNumeroChassisIgnoreCaseAndIdNotAndDeletedFalse(vin, id)) {
            throw new VinAlreadyExistsException(vin);
        }

        mapper.updateEntity(request, listing);
        listing.setNumeroChassis(vin);

        if (request.prixNego() != null) {
            listing.setPrixNego(request.prixNego());
        }
        if (request.premierProprietaire() != null) {
            listing.setPremierProprietaire(request.premierProprietaire());
        }
        if (request.nombreProprietaires() != null) {
            listing.setNombreProprietaires(request.nombreProprietaires());
        }

        if (request.statut() != null && request.statut() != listing.getStatut()) {
            applyStatusTransition(listing, request.statut());
        }

        SaleListing saved = repository.save(listing);
        return mapper.toResponse(saved);
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    public void delete(Long id) {
        SaleListing listing = findManageable(id);
        listing.setDeleted(true);
        listing.setStatut(SaleStatus.ARCHIVED);
        repository.save(listing);
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    public SaleListingResponse publish(Long id) {
        SaleListing listing = findManageable(id);
        listing.setStatut(SaleStatus.PUBLISHED);
        if (listing.getPublishedAt() == null) {
            listing.setPublishedAt(Instant.now());
        }
        SaleListing saved = repository.save(listing);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new SaleListingPublishedEvent(saved));
        }
        return mapper.toResponse(saved);
    }

    @Transactional
    @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    public SaleListingResponse markSold(Long id) {
        SaleListing listing = findManageable(id);
        listing.setStatut(SaleStatus.SOLD);
        listing.setSoldAt(Instant.now());
        SaleListing saved = repository.save(listing);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new SaleListingSoldEvent(saved));
        }
        return mapper.toResponse(saved);
    }

    // ---------- helpers ----------

    private SaleListing findManageable(Long id) {
        SaleListing listing = repository.findById(id)
                .filter(l -> !Boolean.TRUE.equals(l.getDeleted()))
                .orElseThrow(() -> new SaleListingNotFoundException(id));

        if (!canManage(listing)) {
            throw new AccessDeniedException("Vous n'êtes pas propriétaire de cette annonce de vente");
        }
        return listing;
    }

    private boolean canManage(SaleListing listing) {
        return currentUser.isAdmin()
                || currentUser.getCurrentUserId().filter(uid -> uid.equals(listing.getAgenceId())).isPresent();
    }

    private boolean canManageVehicle(Vehicle vehicle, Long userId) {
        return currentUser.isAdmin()
                || (vehicle.getAgenceId() != null && vehicle.getAgenceId().equals(userId));
    }

    private void validateCondition(SaleListingRequest request) {
        String error = request.conditionValidationError();
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
    }

    private void validateSearchFilter(SaleListingSearchFilter filter) {
        if (filter != null && !filter.isRangesValid()) {
            throw new IllegalArgumentException("Les bornes minimales doivent être inférieures ou égales aux bornes maximales");
        }
    }

    private Pageable normalizeSearchPageable(Pageable pageable) {
        if (pageable.getSort().isUnsorted()) {
            return PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    Sort.by(Sort.Direction.DESC, "publishedAt"));
        }

        List<Sort.Order> orders = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            String property = switch (order.getProperty()) {
                case "prix", "prixVente" -> "prixVente";
                case "annee" -> "vehicle.annee";
                case "kilometrage" -> "kilometrage";
                case "datePublication", "publishedAt" -> "publishedAt";
                default -> throw new IllegalArgumentException("Critère de tri non pris en charge : " + order.getProperty());
            };

            boolean supportedDirection = switch (property) {
                case "prixVente", "vehicle.annee" -> true;
                case "kilometrage" -> order.isAscending();
                case "publishedAt" -> order.isDescending();
                default -> false;
            };
            if (!supportedDirection) {
                throw new IllegalArgumentException("Sens de tri non pris en charge pour : " + order.getProperty());
            }
            orders.add(new Sort.Order(order.getDirection(), property));
        }

        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(orders));
    }

    private void applyStatusTransition(SaleListing listing, SaleStatus newStatus) {
        listing.setStatut(newStatus);
        if (newStatus == SaleStatus.PUBLISHED && listing.getPublishedAt() == null) {
            listing.setPublishedAt(Instant.now());
        } else if (newStatus == SaleStatus.SOLD && listing.getSoldAt() == null) {
            listing.setSoldAt(Instant.now());
        }
    }

    private String generateUniqueCode() {
        String code;
        int attempts = 0;
        do {
            if (++attempts > 20) {
                throw new IllegalStateException("Impossible de générer un code unique pour l'annonce de vente");
            }
            StringBuilder sb = new StringBuilder("SL-");
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            }
            code = sb.toString();
        } while (repository.existsByCode(code));
        return code;
    }

    private static String normalizeVin(String vin) {
        if (vin == null || vin.isBlank()) {
            return null;
        }
        return vin.trim().toUpperCase(Locale.ROOT);
    }
}
