package ma.locavite.vehicle.repository;

import ma.locavite.vehicle.domain.Vehicle;
import ma.locavite.vehicle.domain.VehicleStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long>, JpaSpecificationExecutor<Vehicle> {

    @Override
    @EntityGraph(attributePaths = {"brand", "category"})
    Page<Vehicle> findAll(@Nullable Specification<Vehicle> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"brand", "category"})
    Optional<Vehicle> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vehicle v WHERE v.id = :id")
    Optional<Vehicle> findByIdWithLock(@Param("id") Long id);

    boolean existsByMatriculeIgnoreCase(String matricule);

    List<Vehicle> findByAgenceId(Long agenceId);

    List<Vehicle> findByStatut(VehicleStatus statut);

    @Query("SELECT v.id FROM Vehicle v WHERE v.agenceId = :agenceId")
    List<Long> findIdsByAgenceId(@Param("agenceId") Long agenceId);

    List<Vehicle> findByStatutNot(VehicleStatus statut);
}
