package ma.locavite.admin.export;

import ma.locavite.admin.dto.AdminUserExportRow;
import ma.locavite.admin.service.AdminUserService;
import ma.locavite.auth.domain.User;
import ma.locavite.payment.domain.PaymentMethod;
import ma.locavite.payment.domain.PaymentStatus;
import ma.locavite.payment.dto.PaymentFilter;
import ma.locavite.payment.dto.PaymentResponse;
import ma.locavite.payment.service.PaymentService;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.dto.ReservationFilter;
import ma.locavite.reservation.dto.ReservationResponse;
import ma.locavite.reservation.service.ReservationService;
import ma.locavite.sale.domain.SaleStatus;
import ma.locavite.sale.domain.VehicleCondition;
import ma.locavite.sale.dto.SaleListingFilter;
import ma.locavite.sale.dto.SaleListingResponse;
import ma.locavite.sale.service.SaleListingService;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import ma.locavite.vehicle.domain.MaintenanceType;
import ma.locavite.vehicle.domain.VehicleStatus;
import ma.locavite.vehicle.dto.FleetVehicleResponse;
import ma.locavite.vehicle.dto.MaintenanceResponse;
import ma.locavite.vehicle.service.FleetService;
import ma.locavite.vehicle.service.MaintenanceService;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class AdminReportDataService {

    private static final int EXPORT_PAGE_SIZE = 1000;

    private final FleetService fleetService;
    private final ReservationService reservationService;
    private final PaymentService paymentService;
    private final AdminUserService adminUserService;
    private final SaleListingService saleListingService;
    private final MaintenanceService maintenanceService;
    private final VehicleRepository vehicleRepository;

    public AdminReportDataService(
            FleetService fleetService,
            ReservationService reservationService,
            PaymentService paymentService,
            AdminUserService adminUserService,
            SaleListingService saleListingService,
            MaintenanceService maintenanceService,
            VehicleRepository vehicleRepository) {
        this.fleetService = fleetService;
        this.reservationService = reservationService;
        this.paymentService = paymentService;
        this.adminUserService = adminUserService;
        this.saleListingService = saleListingService;
        this.maintenanceService = maintenanceService;
        this.vehicleRepository = vehicleRepository;
    }

    public long countRows(AdminExportType type, AdminExportFilters filters) {
        if (type == AdminExportType.FLEET) {
            return fleetService.countFleet(enumValue(VehicleStatus.class, filters.statut()), filters.categorie(), filters.ville());
        }
        if (type == AdminExportType.STATISTICS) {
            return vehicleRepository.count();
        }
        return fetchPage(type, filters, PageRequest.of(0, 1, sortFor(type))).getTotalElements();
    }

    public AdminExportData loadAll(AdminExportType type, AdminExportFilters filters) {
        if (type == AdminExportType.FLEET) {
            List<FleetVehicleResponse> fleet = fleetService.getFleet(
                    enumValue(VehicleStatus.class, filters.statut()), filters.categorie(), filters.ville());
            return data(
                    List.of("id", "matricule", "marque", "modele", "annee", "categorie", "statut", "ville",
                            "localisationActuelle", "prochaineReservationId", "prochaineReservation", "kilometrage",
                            "derniereMaintenance", "prochaineMaintenance", "revenusMois", "revenusAnnee",
                            "tauxOccupation", "agenceId", "createdAt"),
                    fleet.stream().map(vehicle -> List.of(
                            text(vehicle.id()), text(vehicle.matricule()), text(vehicle.marque()), text(vehicle.modele()),
                            text(vehicle.annee()), text(vehicle.categorie()), text(vehicle.statut()), text(vehicle.ville()),
                            text(vehicle.localisationActuelle()), text(vehicle.prochaineReservationId()),
                            text(vehicle.prochaineReservation()), text(vehicle.kilometrage()), text(vehicle.derniereMaintenance()),
                            text(vehicle.prochaineMaintenance()), text(vehicle.revenusMois()), text(vehicle.revenusAnnee()),
                            text(vehicle.tauxOccupation()), text(vehicle.agenceId()), text(vehicle.createdAt())
                    )).toList());
        }

        List<String> headers = headersFor(type);
        List<List<String>> rows = new ArrayList<>();
        long total = countRows(type, filters);
        int pages = (int) Math.ceil((double) total / EXPORT_PAGE_SIZE);
        for (int page = 0; page < pages; page++) {
            Page<ReportRow> content = fetchRows(type, filters, PageRequest.of(page, EXPORT_PAGE_SIZE, sortFor(type)));
            rows.addAll(content.getContent().stream().map(ReportRow::values).toList());
        }
        return data(headers, rows);
    }

    private Page<ReportRow> fetchRows(AdminExportType type, AdminExportFilters filters, Pageable pageable) {
        return switch (type) {
            case RESERVATIONS -> reservationService.getAll(reservationFilter(filters), pageable)
                    .map(this::reservationRow);
            case PAYMENTS -> paymentService.getAll(paymentFilter(filters), pageable)
                    .map(this::paymentRow);
            case CLIENTS -> {
                validateClientRole(filters);
                yield adminUserService.searchUsersForExport(
                                filters.search(), filters.status(), filters.documentStatus(),
                                filters.includeDeleted(), pageable)
                        .map(this::clientRow);
            }
            case SALES -> saleListingService.search(saleFilter(filters), pageable).map(this::saleRow);
            case MAINTENANCE -> maintenanceService.list(
                            filters.vehicleId(), enumValue(MaintenanceType.class, filters.type()),
                            enumValue(MaintenanceStatus.class, filters.statut()),
                            localDate(filters.dateDebut(), "dateDebut"), localDate(filters.dateFin(), "dateFin"),
                            pageable)
                    .map(this::maintenanceRow);
            default -> throw new IllegalArgumentException("Type de rapport tabulaire non supporté : " + type.slug());
        };
    }

    private Page<ReportRow> fetchPage(AdminExportType type, AdminExportFilters filters, Pageable pageable) {
        return fetchRows(type, filters, pageable);
    }

    private ReportRow reservationRow(ReservationResponse row) {
        return new ReportRow(List.of(
                text(row.id()), text(row.code()), text(row.userId()), text(row.vehicleId()),
                text(row.dateDebut()), text(row.dateFin()), text(row.lieuPriseEnCharge()), text(row.lieuRetour()),
                text(row.prixTotal()), text(row.caution()), text(row.cautionStatut()), text(row.statut()),
                text(row.createdAt())
        ));
    }

    private ReportRow paymentRow(PaymentResponse row) {
        return new ReportRow(List.of(
                text(row.id()), text(row.code()), text(row.reservationId()), text(row.userId()),
                text(row.montant()), text(row.devise()), text(row.methode()), text(row.statut()),
                text(row.reference()), text(row.transactionId()), text(row.createdAt()), text(row.paidAt())
        ));
    }

    private ReportRow clientRow(AdminUserExportRow row) {
        return new ReportRow(List.of(
                text(row.id()), text(row.nom()), text(row.prenom()), text(row.email()), text(row.telephone()),
                String.join("|", row.roles()), text(row.active()), text(row.deleted()), text(row.createdAt()),
                text(row.documentStatus())
        ));
    }

    private void validateClientRole(AdminExportFilters filters) {
        if (filters.role() != null && !filters.role().isBlank()
                && !"CLIENT".equalsIgnoreCase(filters.role().trim())) {
            throw new IllegalArgumentException("Le rapport clients accepte uniquement le rôle CLIENT");
        }
    }

    private ReportRow saleRow(SaleListingResponse row) {
        return new ReportRow(List.of(
                text(row.id()), text(row.code()), text(row.vehicleId()), text(row.agenceId()), text(row.titre()),
                text(row.prixVente()), text(row.etat()), text(row.kilometrage()), text(row.statut()), text(row.marque()),
                text(row.modele()), text(row.annee()), text(row.ville()), text(row.createdAt()),
                text(row.publishedAt()), text(row.soldAt())
        ));
    }

    private ReportRow maintenanceRow(MaintenanceResponse row) {
        return new ReportRow(List.of(
                text(row.id()), text(row.vehicleId()), text(row.type()), text(row.dateDebut()), text(row.dateFin()),
                text(row.kilometrage()), text(row.cout()), text(row.garage()), text(row.description()),
                text(row.statut()), text(row.intervalKm()), text(row.intervalMois()), text(row.echeance()),
                text(row.createdAt()), text(row.updatedAt())
        ));
    }

    private ReservationFilter reservationFilter(AdminExportFilters filters) {
        return new ReservationFilter(
                filters.userId(), filters.vehicleId(), enumValue(ReservationStatus.class, filters.statut()),
                filters.code(), localDate(filters.dateDebut(), "dateDebut"), localDate(filters.dateFin(), "dateFin")
        );
    }

    private PaymentFilter paymentFilter(AdminExportFilters filters) {
        return new PaymentFilter(
                filters.reservationId(), filters.userId(), enumValue(PaymentStatus.class, filters.statut()),
                enumValue(PaymentMethod.class, filters.methode()), filters.code(), filters.reference(),
                instant(filters.dateDebut(), false, "dateDebut"), instant(filters.dateFin(), true, "dateFin")
        );
    }

    private SaleListingFilter saleFilter(AdminExportFilters filters) {
        return new SaleListingFilter(
                filters.search(), enumValue(VehicleCondition.class, filters.etat()),
                enumValue(SaleStatus.class, filters.statut()), filters.prixMin(), filters.prixMax(),
                filters.kilometrageMax(), filters.vehicleId(), filters.agenceId()
        );
    }

    private List<String> headersFor(AdminExportType type) {
        return switch (type) {
            case RESERVATIONS -> List.of("id", "code", "userId", "vehicleId", "dateDebut", "dateFin",
                    "lieuPriseEnCharge", "lieuRetour", "prixTotal", "caution", "cautionStatut", "statut", "createdAt");
            case PAYMENTS -> List.of("id", "code", "reservationId", "userId", "montant", "devise", "methode",
                    "statut", "reference", "transactionId", "createdAt", "paidAt");
            case CLIENTS -> List.of("id", "nom", "prenom", "email", "telephone", "roles", "active", "deleted",
                    "createdAt", "documentStatus");
            case SALES -> List.of("id", "code", "vehicleId", "agenceId", "titre", "prixVente", "etat", "kilometrage",
                    "statut", "marque", "modele", "annee", "ville", "createdAt", "publishedAt", "soldAt");
            case MAINTENANCE -> List.of("id", "vehicleId", "type", "dateDebut", "dateFin", "kilometrage", "cout",
                    "garage", "description", "statut", "intervalKm", "intervalMois", "echeance", "createdAt", "updatedAt");
            default -> throw new IllegalArgumentException("Type de rapport tabulaire non supporté : " + type.slug());
        };
    }

    private Sort sortFor(AdminExportType type) {
        return Sort.by(Sort.Direction.DESC, type == AdminExportType.MAINTENANCE ? "dateDebut" : "createdAt");
    }

    private LocalDate localDate(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Format de date invalide pour " + name + " (AAAA-MM-JJ)");
        }
    }

    private Instant instant(String value, boolean endOfDay, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            try {
                LocalDate date = LocalDate.parse(value);
                return (endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay()).toInstant(ZoneOffset.UTC);
            } catch (DateTimeParseException exception) {
                throw new IllegalArgumentException("Format de date invalide pour " + name);
            }
        }
    }

    private <T extends Enum<T>> T enumValue(Class<T> enumType, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Valeur invalide pour " + enumType.getSimpleName() + " : " + value);
        }
    }

    private AdminExportData data(List<String> headers, List<List<String>> rows) {
        return new AdminExportData(headers, rows);
    }

    private String text(Object value) {
        return value == null ? "" : value.toString();
    }

    private record ReportRow(List<String> values) {
    }
}
