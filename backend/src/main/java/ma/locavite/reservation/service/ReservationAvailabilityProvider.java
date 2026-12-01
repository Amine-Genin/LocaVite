package ma.locavite.reservation.service;

import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.domain.ReservationStatus;
import ma.locavite.reservation.repository.ReservationRepository;
import ma.locavite.vehicle.dto.UnavailablePeriod;
import ma.locavite.vehicle.service.ReservationProvider;
import ma.locavite.vehicle.repository.MaintenanceRepository;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
@Primary
public class ReservationAvailabilityProvider implements ReservationProvider {

    private final ReservationRepository reservationRepository;
    private final MaintenanceRepository maintenanceRepository;

    public ReservationAvailabilityProvider(ReservationRepository reservationRepository,
                                           MaintenanceRepository maintenanceRepository) {
        this.reservationRepository = reservationRepository;
        this.maintenanceRepository = maintenanceRepository;
    }

    @Override
    public List<UnavailablePeriod> getUnavailablePeriods(Long vehicleId, LocalDate from, LocalDate to) {
        List<ReservationStatus> activeStatuses = List.of(
                ReservationStatus.PENDING,
                ReservationStatus.CONFIRMED,
                ReservationStatus.ACTIVE
        );
        List<Reservation> overlapping = reservationRepository.findOverlapping(
                vehicleId,
                from,
                to,
                null
        );
        if (overlapping.isEmpty()) {
            overlapping = reservationRepository.findOverlappingReservations(
                    vehicleId,
                    from,
                    to,
                    activeStatuses,
                    null
            );
        }

        java.util.List<UnavailablePeriod> periods = new java.util.ArrayList<>(overlapping.stream()
                .map(r -> new UnavailablePeriod(r.getDateDebut(), r.getDateFin(), "RESERVATION"))
                .toList());
        maintenanceRepository.findOverlapping(vehicleId, from, to,
                        List.of(MaintenanceStatus.PLANNED, MaintenanceStatus.IN_PROGRESS))
                .forEach(m -> periods.add(new UnavailablePeriod(
                        m.getDateDebut(),
                        m.getDateFin() != null ? m.getDateFin() : m.getDateDebut(),
                        "MAINTENANCE")));
        return periods;
    }
}
