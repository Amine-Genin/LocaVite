package ma.locavite.vehicle.repository;

import ma.locavite.vehicle.domain.Maintenance;
import ma.locavite.vehicle.domain.MaintenanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface MaintenanceRepository extends JpaRepository<Maintenance, Long>, JpaSpecificationExecutor<Maintenance> {
    List<Maintenance> findByVehicleIdOrderByDateDebutDesc(Long vehicleId);

    @Query("""
        SELECT m FROM Maintenance m
        WHERE m.vehicleId = :vehicleId
          AND m.statut IN (:statuses)
          AND m.dateDebut <= :dateFin
          AND (m.dateFin IS NULL OR m.dateFin >= :dateDebut)
    """)
    List<Maintenance> findOverlapping(@Param("vehicleId") Long vehicleId,
                                      @Param("dateDebut") LocalDate dateDebut,
                                      @Param("dateFin") LocalDate dateFin,
                                      @Param("statuses") Collection<MaintenanceStatus> statuses);

    List<Maintenance> findByStatut(MaintenanceStatus statut);
}
