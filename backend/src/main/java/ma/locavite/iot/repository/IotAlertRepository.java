package ma.locavite.iot.repository;

import ma.locavite.iot.domain.IotAlert;
import ma.locavite.iot.domain.IotAlertType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface IotAlertRepository extends JpaRepository<IotAlert, Long> {
    Optional<IotAlert> findFirstByVehicleIdAndTypeAndResolvedAtIsNull(Long vehicleId, IotAlertType type);
    List<IotAlert> findByVehicleIdAndResolvedAtIsNullOrderByDetectedAtDesc(Long vehicleId);
    long deleteByDetectedAtBefore(Instant cutoff);
}
