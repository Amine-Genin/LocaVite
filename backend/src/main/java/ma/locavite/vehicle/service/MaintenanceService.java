package ma.locavite.vehicle.service;

import ma.locavite.reservation.exception.VehicleNotAvailableException;
import ma.locavite.vehicle.domain.*;
import ma.locavite.vehicle.dto.MaintenanceRequest;
import ma.locavite.vehicle.dto.MaintenanceResponse;
import ma.locavite.vehicle.event.MaintenanceScheduledEvent;
import ma.locavite.vehicle.exception.VehicleNotFoundException;
import ma.locavite.vehicle.repository.MaintenanceRepository;
import ma.locavite.vehicle.repository.VehicleRepository;
import ma.locavite.document.service.MinioService;
import org.apache.tika.Tika;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
public class MaintenanceService {
    private static final long MAX_DOCUMENT_SIZE = 8L * 1024 * 1024;

    private final MaintenanceRepository maintenanceRepository;
    private final VehicleRepository vehicleRepository;
    private final CurrentUserService currentUser;
    private final ApplicationEventPublisher eventPublisher;
    private final MinioService minioService;
    private final Tika tika = new Tika();

    public MaintenanceService(MaintenanceRepository maintenanceRepository, VehicleRepository vehicleRepository,
                              CurrentUserService currentUser, ApplicationEventPublisher eventPublisher,
                              MinioService minioService) {
        this.maintenanceRepository = maintenanceRepository;
        this.vehicleRepository = vehicleRepository;
        this.currentUser = currentUser;
        this.eventPublisher = eventPublisher;
        this.minioService = minioService;
    }

    @Transactional
    public MaintenanceResponse create(MaintenanceRequest request) {
        Vehicle vehicle = manageableVehicle(request.vehicleId());
        validateDates(request.dateDebut(), request.dateFin());
        Maintenance maintenance = new Maintenance();
        apply(maintenance, request);
        maintenance.setVehicleId(vehicle.getId());
        MaintenanceStatus status = request.statut() == null ? MaintenanceStatus.PLANNED : request.statut();
        maintenance.setStatut(status);
        maintenance.setCreatedBy(currentUser.getCurrentUserId().orElseThrow(
                () -> new AccessDeniedException("Utilisateur non authentifié")));
        Maintenance saved = maintenanceRepository.save(maintenance);

        if (status == MaintenanceStatus.PLANNED || status == MaintenanceStatus.IN_PROGRESS) {
            vehicle.setStatut(VehicleStatus.MAINTENANCE);
            vehicleRepository.save(vehicle);
        }
        eventPublisher.publishEvent(new MaintenanceScheduledEvent(
                saved.getId(), saved.getVehicleId(), saved.getDateDebut(), saved.getDateFin()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<MaintenanceResponse> list(Long vehicleId, MaintenanceType type,
                                          MaintenanceStatus statut, LocalDate dateDebut,
                                          LocalDate dateFin, Pageable pageable) {
        if (vehicleId != null) {
            manageableVehicle(vehicleId);
        }
        Page<Maintenance> page = maintenanceRepository.findAll((root, query, cb) -> {
            var predicates = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (vehicleId != null) predicates.add(cb.equal(root.get("vehicleId"), vehicleId));
            if (type != null) predicates.add(cb.equal(root.get("type"), type));
            if (statut != null) predicates.add(cb.equal(root.get("statut"), statut));
            if (dateDebut != null) predicates.add(cb.greaterThanOrEqualTo(root.get("dateDebut"), dateDebut));
            if (dateFin != null) predicates.add(cb.lessThanOrEqualTo(
                    cb.coalesce(root.get("dateFin"), root.get("dateDebut")), dateFin));
            applyAgencyScope(predicates, root, cb);
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        }, pageable);
        return page.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public MaintenanceResponse get(Long id) {
        Maintenance maintenance = maintenanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance introuvable"));
        manageableVehicle(maintenance.getVehicleId());
        return toResponse(maintenance);
    }

    @Transactional
    public MaintenanceResponse update(Long id, MaintenanceRequest request) {
        Maintenance maintenance = maintenanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance introuvable"));
        manageableVehicle(maintenance.getVehicleId());
        validateDates(request.dateDebut(), request.dateFin());
        if (!maintenance.getVehicleId().equals(request.vehicleId())) {
            manageableVehicle(request.vehicleId());
        }
        apply(maintenance, request);
        maintenance.setVehicleId(request.vehicleId());
        maintenance.setStatut(request.statut() == null ? MaintenanceStatus.PLANNED : request.statut());
        Maintenance saved = maintenanceRepository.save(maintenance);
        syncVehicleStatus(saved);
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Maintenance maintenance = maintenanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance introuvable"));
        manageableVehicle(maintenance.getVehicleId());
        maintenanceRepository.delete(maintenance);
        if (maintenance.getStatut() == MaintenanceStatus.PLANNED
                || maintenance.getStatut() == MaintenanceStatus.IN_PROGRESS) {
            syncVehicleStatus(maintenance);
        }
    }

    @Transactional
    public MaintenanceResponse complete(Long id) {
        Maintenance maintenance = maintenanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance introuvable"));
        Vehicle vehicle = manageableVehicle(maintenance.getVehicleId());
        maintenance.setStatut(MaintenanceStatus.COMPLETED);
        maintenance.setDateFin(LocalDate.now());
        Maintenance saved = maintenanceRepository.save(maintenance);
        vehicle.setKilometrage(saved.getKilometrage());
        vehicle.setDerniereMaintenance(saved.getDateDebut());
        vehicleRepository.save(vehicle);
        syncVehicleStatus(saved);
        return toResponse(saved);
    }

    @Transactional
    public MaintenanceResponse uploadDocument(Long id, MultipartFile file) {
        Maintenance maintenance = maintenanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance introuvable"));
        manageableVehicle(maintenance.getVehicleId());
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Le fichier est obligatoire");
        }
        if (file.getSize() > MAX_DOCUMENT_SIZE) {
            throw new IllegalArgumentException("Le fichier ne doit pas dépasser 8 Mo");
        }

        try {
            byte[] content = file.getBytes();
            String contentType = tika.detect(content);
            if (!List.of("application/pdf", "image/jpeg", "image/png").contains(contentType)) {
                throw new IllegalArgumentException("Formats autorisés : PDF, JPG et PNG");
            }
            String path = "maintenances/" + id + "/" + UUID.randomUUID();
            minioService.putObject(path, new java.io.ByteArrayInputStream(content), content.length, contentType);
            String existing = maintenance.getDocuments();
            maintenance.setDocuments(existing == null || existing.isBlank() ? path : existing + "," + path);
            return toResponse(maintenanceRepository.save(maintenance));
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Impossible de lire le document téléversé", e);
        }
    }

    @Transactional(readOnly = true)
    public String getDocumentUrl(Long id, int index) {
        Maintenance maintenance = maintenanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance introuvable"));
        manageableVehicle(maintenance.getVehicleId());
        List<String> documents = maintenance.getDocuments() == null || maintenance.getDocuments().isBlank()
                ? List.of() : Arrays.asList(maintenance.getDocuments().split(","));
        if (index < 0 || index >= documents.size()) {
            throw new IllegalArgumentException("Document introuvable");
        }
        return minioService.getPresignedUrl(documents.get(index));
    }

    public boolean overlaps(Long vehicleId, LocalDate dateDebut, LocalDate dateFin) {
        return !maintenanceRepository.findOverlapping(
                vehicleId, dateDebut, dateFin,
                List.of(MaintenanceStatus.PLANNED, MaintenanceStatus.IN_PROGRESS)).isEmpty();
    }

    private void syncVehicleStatus(Maintenance maintenance) {
        Vehicle vehicle = vehicleRepository.findById(maintenance.getVehicleId())
                .orElseThrow(() -> new VehicleNotFoundException(maintenance.getVehicleId()));
        boolean active = maintenanceRepository.findOverlapping(
                vehicle.getId(), LocalDate.now(), LocalDate.now(),
                List.of(MaintenanceStatus.PLANNED, MaintenanceStatus.IN_PROGRESS)).stream()
                .anyMatch(m -> m.getStatut() != MaintenanceStatus.CANCELLED
                        && m.getStatut() != MaintenanceStatus.COMPLETED);
        vehicle.setStatut(active ? VehicleStatus.MAINTENANCE : VehicleStatus.PUBLISHED);
        vehicleRepository.save(vehicle);
    }

    private Vehicle manageableVehicle(Long vehicleId) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new VehicleNotFoundException(vehicleId));
        if (!currentUser.isAdmin()) {
            Long agencyId = currentUser.getCurrentUserId()
                    .orElseThrow(() -> new AccessDeniedException("Utilisateur non authentifié"));
            if (!agencyId.equals(vehicle.getAgenceId())) throw new AccessDeniedException("Accès refusé");
        }
        return vehicle;
    }

    private void applyAgencyScope(java.util.List<jakarta.persistence.criteria.Predicate> predicates,
                                  jakarta.persistence.criteria.Root<Maintenance> root,
                                  jakarta.persistence.criteria.CriteriaBuilder cb) {
        if (currentUser.isAdmin()) return;
        Long agencyId = currentUser.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Utilisateur non authentifié"));
        predicates.add(root.get("vehicleId").in(vehicleRepository.findIdsByAgenceId(agencyId)));
    }

    private static void validateDates(LocalDate dateDebut, LocalDate dateFin) {
        if (dateDebut == null) throw new IllegalArgumentException("La date de début est obligatoire");
        if (dateFin != null && dateFin.isBefore(dateDebut)) {
            throw new IllegalArgumentException("La date de fin doit être postérieure ou égale à la date de début");
        }
    }

    private void apply(Maintenance maintenance, MaintenanceRequest request) {
        maintenance.setType(request.type());
        maintenance.setDateDebut(request.dateDebut());
        maintenance.setDateFin(request.dateFin());
        maintenance.setKilometrage(request.kilometrage());
        maintenance.setCout(request.cout());
        maintenance.setGarage(request.garage());
        maintenance.setDescription(request.description());
        maintenance.setDocuments(request.documents() == null ? null : String.join(",", request.documents()));
        maintenance.setIntervalKm(request.intervalKm());
        maintenance.setIntervalMois(request.intervalMois());
        maintenance.setEcheance(request.echeance());
    }

    private MaintenanceResponse toResponse(Maintenance maintenance) {
        List<String> documents = maintenance.getDocuments() == null || maintenance.getDocuments().isBlank()
                ? List.of() : Arrays.asList(maintenance.getDocuments().split(","));
        return new MaintenanceResponse(
                maintenance.getId(), maintenance.getVehicleId(), maintenance.getType(),
                maintenance.getDateDebut(), maintenance.getDateFin(), maintenance.getKilometrage(),
                maintenance.getCout(), maintenance.getGarage(), maintenance.getDescription(),
                maintenance.getStatut(), documents, maintenance.getIntervalKm(),
                maintenance.getIntervalMois(), maintenance.getEcheance(),
                maintenance.getCreatedAt(), maintenance.getUpdatedAt());
    }
}
