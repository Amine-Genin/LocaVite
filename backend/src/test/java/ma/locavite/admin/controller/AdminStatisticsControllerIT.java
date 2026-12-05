package ma.locavite.admin.controller;

import ma.locavite.admin.domain.AdminNotification;
import ma.locavite.admin.domain.AdminNotificationType;
import ma.locavite.admin.repository.AdminNotificationRepository;
import ma.locavite.audit.repository.AuditLogRepository;
import ma.locavite.auth.domain.Role;
import ma.locavite.auth.domain.RoleType;
import ma.locavite.auth.domain.User;
import ma.locavite.auth.repository.RoleRepository;
import ma.locavite.auth.repository.UserRepository;
import ma.locavite.auth.service.JwtService;
import ma.locavite.catalog.domain.Brand;
import ma.locavite.catalog.domain.Category;
import ma.locavite.catalog.repository.BrandRepository;
import ma.locavite.catalog.repository.CategoryRepository;
import ma.locavite.document.repository.DocumentRepository;
import ma.locavite.payment.domain.Payment;
import ma.locavite.payment.domain.PaymentMethod;
import ma.locavite.payment.domain.PaymentStatus;
import ma.locavite.payment.repository.InvoiceRepository;
import ma.locavite.payment.repository.PaymentRepository;
import ma.locavite.payment.repository.RefundRepository;
import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.repository.ReservationRepository;
import ma.locavite.sale.domain.SaleListing;
import ma.locavite.sale.domain.SaleStatus;
import ma.locavite.sale.domain.VehicleCondition;
import ma.locavite.sale.repository.SaleListingRepository;
import ma.locavite.vehicle.domain.FuelType;
import ma.locavite.vehicle.domain.TransmissionType;
import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.domain.VehicleStatus;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.cache.type=none")
@AutoConfigureMockMvc
class AdminStatisticsControllerIT {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private BrandRepository brandRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private VehicleRepository vehicleRepository;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private SaleListingRepository saleListingRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private RefundRepository refundRepository;
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private DocumentRepository documentRepository;
    @Autowired
    private AdminNotificationRepository adminNotificationRepository;

    private String adminToken;
    private String clientToken;
    private Long adminId;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        Role roleAdmin = roleRepository.findByName(RoleType.ADMIN.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.ADMIN.name()).build()));
        Role roleClient = roleRepository.findByName(RoleType.CLIENT.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.CLIENT.name()).build()));
        Role roleAgence = roleRepository.findByName(RoleType.AGENCE.name())
                .orElseGet(() -> roleRepository.save(Role.builder().name(RoleType.AGENCE.name()).build()));

        User admin = createUser("stats.admin@locavite.ma", "Admin", "Stats", roleAdmin);
        User client1 = createUser("stats.client1@locavite.ma", "Sara", "Alami", roleClient);
        User client2 = createUser("stats.client2@locavite.ma", "Karim", "Bennani", roleClient);
        User agence = createUser("stats.agence@locavite.ma", "Agence", "Casa", roleAgence);

        adminId = admin.getId();
        adminToken = jwtService.generateToken(admin);
        clientToken = jwtService.generateToken(client1);

        Brand dacia = findOrCreateBrand("Dacia");
        Brand toyota = findOrCreateBrand("Toyota");
        Category citadine = findOrCreateCategory("Citadine");
        Category suv = findOrCreateCategory("SUV");

        Vehicle logan = saveVehicle(agence.getId(), dacia, citadine, "Logan", "ST-LOGAN-1");
        Vehicle rav4 = saveVehicle(agence.getId(), toyota, suv, "RAV4", "ST-RAV4-2");

        Reservation r1 = saveReservation(client1.getId(), rav4.getId(), "LV-ST-001",
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 6), new BigDecimal("2500.00"), ReservationStatus.COMPLETED);
        Reservation r2 = saveReservation(client1.getId(), rav4.getId(), "LV-ST-002",
                LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 15), new BigDecimal("2500.00"), ReservationStatus.CONFIRMED);
        Reservation r3 = saveReservation(client2.getId(), logan.getId(), "LV-ST-003",
                LocalDate.of(2026, 6, 20), LocalDate.of(2026, 6, 25), new BigDecimal("1200.00"), ReservationStatus.CANCELLED);
        Reservation prevYearRes = saveReservation(client2.getId(), logan.getId(), "LV-ST-OLD",
                LocalDate.of(2025, 6, 5), LocalDate.of(2025, 6, 10), new BigDecimal("2000.00"), ReservationStatus.COMPLETED);

        savePayment("PAY-ST-1", r1.getId(), client1.getId(), new BigDecimal("2500.00"), Instant.parse("2026-06-02T10:00:00Z"));
        savePayment("PAY-ST-2", r2.getId(), client1.getId(), new BigDecimal("1500.00"), Instant.parse("2026-06-11T12:00:00Z"));
        savePayment("PAY-ST-OLD", prevYearRes.getId(), client2.getId(), new BigDecimal("2000.00"), Instant.parse("2025-06-06T12:00:00Z"));

        saveSaleListing(rav4, agence.getId(), "SL-ST-1", SaleStatus.SOLD, new BigDecimal("280000.00"),
                Instant.parse("2026-06-01T00:00:00Z"), Instant.parse("2026-06-11T00:00:00Z"), "VIN-ST-0001");
        saveSaleListing(logan, agence.getId(), "SL-ST-2", SaleStatus.PUBLISHED, new BigDecimal("110000.00"),
                Instant.parse("2026-06-05T00:00:00Z"), null, "VIN-ST-0002");
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    @DisplayName("Refuse l'accès aux utilisateurs non authentifiés (401) et aux clients (403)")
    void shouldEnforceAdminAccessControl() throws Exception {
        mockMvc.perform(get("/api/admin/stats/revenue"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/notifications"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/admin/stats/revenue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clientToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Les notifications admin sont privées, marquables comme lues et configurables par canal")
    void shouldManageAdminNotificationsAndPreferences() throws Exception {
        AdminNotification notification = adminNotificationRepository.save(new AdminNotification(
                adminId, AdminNotificationType.RESERVATION_CREATED.name(),
                "Nouvelle réservation", "Réservation LV-1 reçue.", "/admin/reservations"));

        mockMvc.perform(get("/api/admin/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].titre").value("Nouvelle réservation"))
                .andExpect(jsonPath("$.content[0].lu").value(false));

        mockMvc.perform(get("/api/admin/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(put("/api/admin/notifications/{id}/read", notification.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lu").value(true));

        mockMvc.perform(get("/api/admin/notifications/unread-count")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));

        adminNotificationRepository.save(new AdminNotification(
                adminId, AdminNotificationType.PAYMENT_SUCCEEDED.name(),
                "Nouveau paiement", "Paiement PAY-2 reçu.", "/admin/payments"));
        mockMvc.perform(put("/api/admin/notifications/read-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string("1"));

        mockMvc.perform(get("/api/admin/notifications/preferences")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailEnabled").value(true))
                .andExpect(jsonPath("$.smsEnabled").value(true));

        mockMvc.perform(put("/api/admin/notifications/preferences")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailEnabled\":true,\"smsEnabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailEnabled").value(true))
                .andExpect(jsonPath("$.smsEnabled").value(false));
    }

    @Test
    @DisplayName("GET /api/admin/stats/revenue retourne les revenus, ventilations et saisonnalité N vs N-1")
    void shouldReturnRevenueStats() throws Exception {
        mockMvc.perform(get("/api/admin/stats/revenue")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .param("groupBy", "month")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupBy").value("month"))
                .andExpect(jsonPath("$.totalRevenue").value(4000.0))
                .andExpect(jsonPath("$.transactionCount").value(2))
                .andExpect(jsonPath("$.timeline", hasSize(1)))
                .andExpect(jsonPath("$.timeline[0].period").value("2026-06"))
                .andExpect(jsonPath("$.byVehicle", hasSize(1)))
                .andExpect(jsonPath("$.byCategory[0].categoryName").value("SUV"))
                .andExpect(jsonPath("$.seasonality.previousYearValue").value(2000.0))
                .andExpect(jsonPath("$.seasonality.changePercentage").value(100.0));
    }

    @Test
    @DisplayName("GET /api/admin/stats/reservations, vehicles/top, customers/top, occupancy et sales retournent les métriques attendues")
    void shouldReturnAllAnalyticsEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/stats/reservations")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(3))
                .andExpect(jsonPath("$.cancelledCount").value(1))
                .andExpect(jsonPath("$.cancellationRate").value(33.33))
                .andExpect(jsonPath("$.averageDurationDays").value(5.0));

        mockMvc.perform(get("/api/admin/stats/vehicles/top")
                        .param("limit", "5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].modele").value("RAV4"))
                .andExpect(jsonPath("$[0].reservationCount").value(2));

        mockMvc.perform(get("/api/admin/stats/customers/top")
                        .param("limit", "5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(2))
                .andExpect(jsonPath("$.activeCustomers").value(2))
                .andExpect(jsonPath("$.topCustomers[0].email").value("stats.client1@locavite.ma"))
                .andExpect(jsonPath("$.topCustomers[0].totalSpent").value(4000.0));

        mockMvc.perform(get("/api/admin/stats/occupancy")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodDays").value(30))
                .andExpect(jsonPath("$.vehicleCount").value(2))
                .andExpect(jsonPath("$.globalOccupancyRate").value(20.0));

        mockMvc.perform(get("/api/admin/stats/sales")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalListings").value(2))
                .andExpect(jsonPath("$.activeListings").value(1))
                .andExpect(jsonPath("$.soldCount").value(1))
                .andExpect(jsonPath("$.averageSaleAmount").value(280000.0))
                .andExpect(jsonPath("$.averageTimeToSellDays").value(10.0));
    }

    @Test
    @DisplayName("GET /api/admin/stats/export génère un CSV, Excel et PDF valides")
    void shouldExportMultiFormatReports() throws Exception {
        MvcResult csvResult = mockMvc.perform(get("/api/admin/stats/export")
                        .param("format", "csv")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();

        String csvContent = csvResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csvContent).contains("\"Revenue\",\"Total Revenue (MAD)\",\"4000.00\"");

        MvcResult excelResult = mockMvc.perform(get("/api/admin/stats/export")
                        .param("format", "excel")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".xlsx")))
                .andReturn();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(excelResult.getResponse().getContentAsByteArray()))) {
            assertThat(workbook.getSheet("Summary")).isNotNull();
        }

        MvcResult pdfResult = mockMvc.perform(get("/api/admin/stats/export")
                        .param("format", "pdf")
                        .param("from", "2026-06-01")
                        .param("to", "2026-06-30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".pdf")))
                .andExpect(content().contentTypeCompatibleWith("application/pdf"))
                .andReturn();

        assertThat(new String(pdfResult.getResponse().getContentAsByteArray(), 0, 4, StandardCharsets.US_ASCII))
                .isEqualTo("%PDF");
    }

    private void cleanDatabase() {
        auditLogRepository.deleteAll();
        refundRepository.deleteAll();
        invoiceRepository.deleteAll();
        paymentRepository.deleteAll();
        reservationRepository.deleteAll();
        saleListingRepository.deleteAll();
        documentRepository.deleteAll();
        vehicleRepository.deleteAll();
        userRepository.deleteAll();
    }

    private User createUser(String email, String prenom, String nom, Role role) {
        User u = User.builder()
                .email(email)
                .prenom(prenom)
                .nom(nom)
                .telephone("+212600000001")
                .password(passwordEncoder.encode("Password123!"))
                .roles(Set.of(role))
                .build();
        return userRepository.save(u);
    }

    private Brand findOrCreateBrand(String name) {
        return brandRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> {
                    Brand b = new Brand();
                    b.setName(name);
                    return brandRepository.save(b);
                });
    }

    private Category findOrCreateCategory(String name) {
        return categoryRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> {
                    Category c = new Category();
                    c.setName(name);
                    return categoryRepository.save(c);
                });
    }

    private Vehicle saveVehicle(Long agenceId, Brand brand, Category category, String modele, String matricule) {
        Vehicle v = new Vehicle();
        v.setAgenceId(agenceId);
        v.setBrand(brand);
        v.setCategory(category);
        v.setModele(modele);
        v.setAnnee(2024);
        v.setVille("Casablanca");
        v.setMatricule(matricule);
        v.setCarburant(FuelType.DIESEL);
        v.setTransmission(TransmissionType.AUTOMATIQUE);
        v.setPlaces(5);
        v.setPrixJour(new BigDecimal("400.00"));
        v.setPrixVente(new BigDecimal("250000.00"));
        v.setStatut(VehicleStatus.PUBLISHED);
        v.setDescription("Véhicule test stats");
        return vehicleRepository.saveAndFlush(v);
    }

    private Reservation saveReservation(
            Long userId,
            Long vehicleId,
            String code,
            LocalDate debut,
            LocalDate fin,
            BigDecimal prixTotal,
            ReservationStatus statut) {
        Reservation r = new Reservation();
        r.setCode(code);
        r.setUserId(userId);
        r.setVehicleId(vehicleId);
        r.setDateDebut(debut);
        r.setDateFin(fin);
        r.setLieuPriseEnCharge("Casablanca");
        r.setLieuRetour("Casablanca");
        r.setPrixTotal(prixTotal);
        r.setCaution(new BigDecimal("2000.00"));
        r.setStatut(statut);
        return reservationRepository.saveAndFlush(r);
    }

    private void savePayment(String code, Long reservationId, Long userId, BigDecimal montant, Instant paidAt) {
        Payment p = new Payment();
        p.setCode(code);
        p.setReservationId(reservationId);
        p.setUserId(userId);
        p.setMontant(montant);
        p.setDevise("MAD");
        p.setMethode(PaymentMethod.CMI);
        p.setStatut(PaymentStatus.SUCCESS);
        p.setPaidAt(paidAt);
        paymentRepository.saveAndFlush(p);
    }

    private void saveSaleListing(
            Vehicle vehicle,
            Long agenceId,
            String code,
            SaleStatus statut,
            BigDecimal prixVente,
            Instant publishedAt,
            Instant soldAt,
            String vin) {
        SaleListing listing = new SaleListing();
        listing.setCode(code);
        listing.setVehicle(vehicle);
        listing.setAgenceId(agenceId);
        listing.setTitre("Annonce " + vehicle.getModele());
        listing.setDescription("Description test");
        listing.setPrixVente(prixVente);
        listing.setPrixNego(false);
        listing.setEtat(VehicleCondition.USED);
        listing.setKilometrage(15000);
        listing.setPremierProprietaire(true);
        listing.setNumeroChassis(vin);
        listing.setStatut(statut);
        listing.setPublishedAt(publishedAt);
        listing.setSoldAt(soldAt);
        listing.setDeleted(false);
        saleListingRepository.saveAndFlush(listing);
    }
}
