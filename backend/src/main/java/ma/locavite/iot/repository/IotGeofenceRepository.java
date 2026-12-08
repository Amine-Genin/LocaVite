package ma.locavite.iot.repository;

import ma.locavite.iot.domain.IotGeofence;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface IotGeofenceRepository extends JpaRepository<IotGeofence, Long> {
    Optional<IotGeofence> findByVehicleId(Long vehicleId);
}
