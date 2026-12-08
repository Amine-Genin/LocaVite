package ma.locavite.recommendation.repository;

import ma.locavite.recommendation.domain.VehicleInteraction;
import ma.locavite.recommendation.domain.VehicleInteractionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VehicleInteractionRepository extends JpaRepository<VehicleInteraction, Long> {

    List<VehicleInteraction> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<VehicleInteraction> findByUserIdAndVehicleIdAndType(
            Long userId, Long vehicleId, VehicleInteractionType type);

    void deleteByUserIdAndVehicleIdAndType(Long userId, Long vehicleId, VehicleInteractionType type);

    @Query("""
            SELECT DISTINCT vi.userId
            FROM VehicleInteraction vi
            WHERE vi.type = :type
              AND (
                    (:vehicleId IS NOT NULL AND vi.vehicleId = :vehicleId)
                 OR (:brandId IS NOT NULL AND vi.brandId = :brandId)
                 OR (:categoryId IS NOT NULL AND vi.categoryId = :categoryId)
                 OR (:city IS NOT NULL AND vi.city IS NOT NULL AND LOWER(vi.city) = LOWER(:city))
              )
            """)
    List<Long> findDistinctFavoriteUserIdsMatching(
            @Param("type") VehicleInteractionType type,
            @Param("vehicleId") Long vehicleId,
            @Param("brandId") Long brandId,
            @Param("categoryId") Long categoryId,
            @Param("city") String city);
}
