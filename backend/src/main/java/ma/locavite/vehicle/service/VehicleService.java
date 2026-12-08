package ma.locavite.vehicle.service;

import ma.locavite.common.config.RedisConfig;
import ma.locavite.catalog.domain.Brand;
import ma.locavite.catalog.domain.Category;
import ma.locavite.catalog.repository.BrandRepository;
import ma.locavite.catalog.repository.CategoryRepository;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.domain.VehicleStatus;
import ma.locavite.vehicle.dto.VehicleFilter;
import ma.locavite.vehicle.dto.VehicleRequest;
import ma.locavite.vehicle.dto.VehicleResponse;
import ma.locavite.vehicle.event.VehiclePublishedEvent;
import ma.locavite.vehicle.exception.MatriculeAlreadyExistsException;
import ma.locavite.vehicle.exception.VehicleNotFoundException;
import ma.locavite.vehicle.mapper.VehicleMapper;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class VehicleService {

    private final VehicleRepository repository;
    private final VehicleMapper mapper;
    private final CurrentUserService currentUser;
    private final BrandRepository brandRepository;
    private final CategoryRepository categoryRepository;
    private final ApplicationEventPublisher eventPublisher;

    public VehicleService(
            VehicleRepository repository,
            VehicleMapper mapper,
            CurrentUserService currentUser,
            BrandRepository brandRepository,
            CategoryRepository categoryRepository) {
        this(repository, mapper, currentUser, brandRepository, categoryRepository, null);
    }

    @Autowired
    public VehicleService(
            VehicleRepository repository,
            VehicleMapper mapper,
            CurrentUserService currentUser,
            BrandRepository brandRepository,
            CategoryRepository categoryRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.mapper = mapper;
        this.currentUser = currentUser;
        this.brandRepository = brandRepository;
        this.categoryRepository = categoryRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "vehicleSearch", allEntries = true),
            @CacheEvict(value = "vehicles", allEntries = true),
            @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    })
    public VehicleResponse create(VehicleRequest request) {
        Long agenceId = currentUser.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Utilisateur non authentifié"));

        String matricule = normalize(request.matricule());
        if (repository.existsByMatriculeIgnoreCase(matricule)) {
            throw new MatriculeAlreadyExistsException(matricule);
        }

        Vehicle vehicle = mapper.toEntity(request);
        vehicle.setBrand(findBrand(request.brandId()));
        vehicle.setCategory(findCategory(request.categoryId()));
        vehicle.setMatricule(matricule);
        vehicle.setAgenceId(agenceId);
        vehicle.setStatut(request.statut() != null ? request.statut() : VehicleStatus.DRAFT);

        Vehicle saved = saveOrConflict(vehicle, matricule);
        if (saved.getStatut() == VehicleStatus.PUBLISHED && eventPublisher != null) {
            eventPublisher.publishEvent(new VehiclePublishedEvent(saved));
        }
        return mapper.toResponse(saved);
    }

    @Cacheable(value = "vehicles", keyGenerator = "md5KeyGenerator")
    public VehicleResponse getById(Long id) {
        Vehicle vehicle = repository.findById(id).orElseThrow(() -> new VehicleNotFoundException(id));
        if (vehicle.getStatut() == VehicleStatus.ARCHIVED) {
            throw new VehicleNotFoundException(id);
        }
        // Un brouillon n'est visible que par son propriétaire ou un admin
        if (vehicle.getStatut() == VehicleStatus.DRAFT && !canManage(vehicle)) {
            throw new VehicleNotFoundException(id);
        }
        return mapper.toResponse(vehicle);
    }

    public Page<VehicleResponse> search(VehicleFilter filter, Pageable pageable) {
        return repository.findAll(ma.locavite.vehicle.spec.VehicleSpecifications.publicSearch(filter), pageable)
                .map(mapper::toResponse);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "vehicleSearch", allEntries = true),
            @CacheEvict(value = "vehicles", allEntries = true),
            @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    })
    public VehicleResponse update(Long id, VehicleRequest request) {
        Vehicle vehicle = findManageable(id);

        String matricule = normalize(request.matricule());
        if (!matricule.equalsIgnoreCase(vehicle.getMatricule())
                && repository.existsByMatriculeIgnoreCase(matricule)) {
            throw new MatriculeAlreadyExistsException(matricule);
        }

        VehicleStatus previousStatus = vehicle.getStatut();
        mapper.updateEntity(request, vehicle);
        vehicle.setBrand(findBrand(request.brandId()));
        vehicle.setCategory(findCategory(request.categoryId()));
        vehicle.setMatricule(matricule);
        if (request.statut() != null) {
            vehicle.setStatut(request.statut());
        }

        Vehicle saved = saveOrConflict(vehicle, matricule);
        if (previousStatus != VehicleStatus.PUBLISHED
                && saved.getStatut() == VehicleStatus.PUBLISHED
                && eventPublisher != null) {
            eventPublisher.publishEvent(new VehiclePublishedEvent(saved));
        }
        return mapper.toResponse(saved);
    }

    /** Soft delete : le véhicule passe en ARCHIVED. */
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "vehicleSearch", allEntries = true),
            @CacheEvict(value = "vehicles", allEntries = true),
            @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    })
    public void delete(Long id) {
        Vehicle vehicle = findManageable(id);
        vehicle.setStatut(VehicleStatus.ARCHIVED);
        repository.save(vehicle);
    }

    /**
     * À appeler par le module réservation lorsqu'une réservation est confirmée.
     */
    @Caching(evict = {
            @CacheEvict(value = "vehicleSearch", allEntries = true),
            @CacheEvict(value = "vehicles", allEntries = true),
            @CacheEvict(value = RedisConfig.CACHE_SALE_SEARCH, allEntries = true)
    })
    public void invalidateSearchCache() {
        // L'invalidation est portée par l'annotation afin de rester atomique avec le proxy Spring.
    }

    // ---------- helpers ----------

    private Vehicle findManageable(Long id) {
        Vehicle vehicle = repository.findById(id).orElseThrow(() -> new VehicleNotFoundException(id));
        if (vehicle.getStatut() == VehicleStatus.ARCHIVED) {
            throw new VehicleNotFoundException(id);
        }
        if (!canManage(vehicle)) {
            throw new AccessDeniedException("Vous n'êtes pas propriétaire de ce véhicule");
        }
        return vehicle;
    }

    private boolean canManage(Vehicle vehicle) {
        return currentUser.isAdmin()
                || currentUser.getCurrentUserId().filter(id -> id.equals(vehicle.getAgenceId())).isPresent();
    }

    private Vehicle saveOrConflict(Vehicle vehicle, String matricule) {
        try {
            return repository.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException e) {
            // Course critique : deux requêtes simultanées avec le même matricule
            throw new MatriculeAlreadyExistsException(matricule);
        }
    }

    private static String normalize(String matricule) {
        return matricule.trim().toUpperCase(Locale.ROOT);
    }

    private Brand findBrand(Long id) {
        return brandRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Marque introuvable : " + id));
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Catégorie introuvable : " + id));
    }
}
