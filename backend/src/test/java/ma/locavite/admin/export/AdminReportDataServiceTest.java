package ma.locavite.admin.export;

import ma.locavite.admin.service.AdminUserService;
import ma.locavite.payment.service.PaymentService;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.dto.ReservationFilter;
import ma.locavite.reservation.service.ReservationService;
import ma.locavite.sale.service.SaleListingService;
import ma.locavite.vehicle.service.FleetService;
import ma.locavite.vehicle.service.MaintenanceService;
import ma.locavite.vehicle.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminReportDataServiceTest {

    @Test
    void appliesReservationListFiltersToTheExportQuery() {
        FleetService fleetService = mock(FleetService.class);
        ReservationService reservationService = mock(ReservationService.class);
        PaymentService paymentService = mock(PaymentService.class);
        AdminUserService adminUserService = mock(AdminUserService.class);
        SaleListingService saleListingService = mock(SaleListingService.class);
        MaintenanceService maintenanceService = mock(MaintenanceService.class);
        VehicleRepository vehicleRepository = mock(VehicleRepository.class);
        AdminReportDataService service = new AdminReportDataService(
                fleetService, reservationService, paymentService, adminUserService,
                saleListingService, maintenanceService, vehicleRepository);
        AdminExportFilters filters = new AdminExportFilters(
                "CONFIRMED", null, null, 12L, 34L, "RES-8",
                "2026-02-01", "2026-02-28", null, null, null, null, null, null, null,
                false, null, null, null, null, null, null, null, null);
        when(reservationService.getAll(any(), any())).thenReturn(Page.empty());

        service.countRows(AdminExportType.RESERVATIONS, filters);

        verify(reservationService).getAll(
                eq(new ReservationFilter(
                        12L, 34L, ReservationStatus.CONFIRMED, "RES-8",
                        java.time.LocalDate.parse("2026-02-01"), java.time.LocalDate.parse("2026-02-28")
                )),
                any(org.springframework.data.domain.Pageable.class)
        );
    }
}
