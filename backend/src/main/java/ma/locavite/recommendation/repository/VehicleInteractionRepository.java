package ma.locavite.recommendation.repository;

import ma.locavite.recommendation.domain.VehicleInteraction;
import ma.locavite.recommendation.domain.VehicleInteractionType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VehicleInteractionRepository extends JpaRepository<VehicleInteraction, Long> {

    List<VehicleInteraction> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<VehicleInteraction> findByUserIdAndVehicleIdAndType(
            Long userId, Long vehicleId, VehicleInteractionType type);

    void deleteByUserIdAndVehicleIdAndType(Long userId, Long vehicleId, VehicleInteractionType type);
}
