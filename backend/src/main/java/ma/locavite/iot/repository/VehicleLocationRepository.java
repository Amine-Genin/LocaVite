package ma.locavite.iot.repository;

import ma.locavite.iot.domain.VehicleLocation;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface VehicleLocationRepository extends JpaRepository<VehicleLocation, Long> {
    Optional<VehicleLocation> findFirstByVehicleIdOrderByCapturedAtDesc(Long vehicleId);
    Optional<VehicleLocation> findFirstByVehicleIdAndCapturedAtBeforeOrderByCapturedAtDesc(
            Long vehicleId, Instant capturedAt);
    List<VehicleLocation> findByVehicleIdAndCapturedAtBetweenOrderByCapturedAtAsc(
            Long vehicleId, Instant from, Instant to, Pageable pageable);
    long deleteByCapturedAtBefore(Instant cutoff);
}
