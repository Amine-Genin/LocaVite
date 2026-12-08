package ma.locavite.iot.repository;

import ma.locavite.iot.domain.IotDevice;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface IotDeviceRepository extends JpaRepository<IotDevice, Long> {
    Optional<IotDevice> findByVehicleId(Long vehicleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM IotDevice d WHERE d.vehicleId = :vehicleId AND d.enabled = true")
    Optional<IotDevice> findEnabledByVehicleIdForUpdate(@Param("vehicleId") Long vehicleId);
}
