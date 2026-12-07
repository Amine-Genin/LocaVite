package ma.locavite.reservation.repository;

import ma.locavite.reservation.domain.Reservation;
import ma.locavite.reservation.domain.ReservationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Long>, JpaSpecificationExecutor<Reservation> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);

    Optional<Reservation> findByCode(String code);

    boolean existsByCode(String code);

    Page<Reservation> findByUserId(Long userId, Pageable pageable);

    long countByUserId(Long userId);

    List<Reservation> findByStatutAndDateDebut(ReservationStatus statut, LocalDate dateDebut);

    List<Reservation> findByStatutInAndDateFin(List<ReservationStatus> statuts, LocalDate dateFin);

    List<Reservation> findByUserIdAndStatutInOrderByCreatedAtDesc(
            Long userId, Collection<ReservationStatus> statuses);

    @Query("""
        SELECT r.vehicleId, COUNT(r)
        FROM Reservation r
        WHERE r.statut IN :statuses
        GROUP BY r.vehicleId
    """)
    List<Object[]> aggregateVehicleReservationCounts(@Param("statuses") Collection<ReservationStatus> statuses);

    @Query("""
        SELECT r.vehicleId, COUNT(r)
        FROM Reservation r JOIN ma.locavite.vehicle.domain.Vehicle v ON v.id = r.vehicleId
        WHERE r.userId <> :userId
          AND r.statut IN :statuses
          AND (v.category.id IN :categoryIds OR v.brand.id IN :brandIds
               OR v.category.name IN :categoryNames OR v.brand.name IN :brandNames)
        GROUP BY r.vehicleId
    """)
    List<Object[]> aggregateCollaborativeVehicleCounts(
            @Param("userId") Long userId,
            @Param("statuses") Collection<ReservationStatus> statuses,
            @Param("categoryIds") Collection<Long> categoryIds,
            @Param("brandIds") Collection<Long> brandIds,
            @Param("categoryNames") Collection<String> categoryNames,
            @Param("brandNames") Collection<String> brandNames);

    @Query("""
        SELECT COUNT(r) FROM Reservation r
        WHERE r.vehicleId = :vehicleId
          AND r.statut IN (ma.locavite.reservation.domain.ReservationStatus.PENDING,
                           ma.locavite.reservation.domain.ReservationStatus.CONFIRMED,
                           ma.locavite.reservation.domain.ReservationStatus.ACTIVE)
          AND r.dateDebut < :dateFin
          AND r.dateFin > :dateDebut
          AND (:excludedId IS NULL OR r.id <> :excludedId)
    """)
    long countOverlapping(
            @Param("vehicleId") Long vehicleId,
            @Param("dateDebut") LocalDate dateDebut,
            @Param("dateFin") LocalDate dateFin,
            @Param("excludedId") Long excludedId
    );

    default long countOverlapping(Long vehicleId, LocalDate dateDebut, LocalDate dateFin) {
        return countOverlapping(vehicleId, dateDebut, dateFin, null);
    }

    @Query("""
        SELECT r FROM Reservation r
        WHERE r.vehicleId = :vehicleId
          AND r.statut IN (ma.locavite.reservation.domain.ReservationStatus.PENDING,
                           ma.locavite.reservation.domain.ReservationStatus.CONFIRMED,
                           ma.locavite.reservation.domain.ReservationStatus.ACTIVE)
          AND r.dateDebut < :dateFin
          AND r.dateFin > :dateDebut
          AND (:excludedId IS NULL OR r.id <> :excludedId)
    """)
    List<Reservation> findOverlapping(
            @Param("vehicleId") Long vehicleId,
            @Param("dateDebut") LocalDate dateDebut,
            @Param("dateFin") LocalDate dateFin,
            @Param("excludedId") Long excludedId
    );

    default List<Reservation> findOverlapping(Long vehicleId, LocalDate dateDebut, LocalDate dateFin) {
        return findOverlapping(vehicleId, dateDebut, dateFin, null);
    }

    @Query("""
        SELECT r FROM Reservation r
        WHERE r.vehicleId = :vehicleId
          AND r.statut IN (:statuses)
          AND r.dateDebut <= :dateFin
          AND r.dateFin >= :dateDebut
          AND (:excludedId IS NULL OR r.id <> :excludedId)
    """)
    List<Reservation> findOverlappingReservations(
            @Param("vehicleId") Long vehicleId,
            @Param("dateDebut") LocalDate dateDebut,
            @Param("dateFin") LocalDate dateFin,
            @Param("statuses") Collection<ReservationStatus> statuses,
            @Param("excludedId") Long excludedId
    );

    @Query("SELECT r.id FROM Reservation r WHERE r.vehicleId IN :vehicleIds")
    List<Long> findIdsByVehicleIdIn(@Param("vehicleIds") Collection<Long> vehicleIds);

    List<Reservation> findByVehicleIdOrderByDateDebutAsc(Long vehicleId);

    @Query("""
        SELECT r FROM Reservation r
        WHERE r.dateDebut <= :to AND r.dateFin >= :from
    """)
    List<Reservation> findReservationsOverlappingPeriod(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
        SELECT r FROM Reservation r
        WHERE r.statut IN (ma.locavite.reservation.domain.ReservationStatus.CONFIRMED,
                           ma.locavite.reservation.domain.ReservationStatus.ACTIVE,
                           ma.locavite.reservation.domain.ReservationStatus.COMPLETED)
          AND r.dateDebut <= :to
          AND r.dateFin >= :from
    """)
    List<Reservation> findOccupancyReservations(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
        SELECT r.vehicleId,
               COUNT(r),
               COALESCE(SUM(CASE WHEN r.statut <> ma.locavite.reservation.domain.ReservationStatus.CANCELLED THEN r.prixTotal ELSE 0 END), 0)
        FROM Reservation r
        GROUP BY r.vehicleId
        ORDER BY COUNT(r) DESC,
                 COALESCE(SUM(CASE WHEN r.statut <> ma.locavite.reservation.domain.ReservationStatus.CANCELLED THEN r.prixTotal ELSE 0 END), 0) DESC
    """)
    List<Object[]> aggregateTopVehicles(Pageable pageable);

    @Query("""
        SELECT r.userId,
               COUNT(r),
               COALESCE(SUM(CASE WHEN r.statut <> ma.locavite.reservation.domain.ReservationStatus.CANCELLED THEN r.prixTotal ELSE 0 END), 0)
        FROM Reservation r
        GROUP BY r.userId
        ORDER BY COALESCE(SUM(CASE WHEN r.statut <> ma.locavite.reservation.domain.ReservationStatus.CANCELLED THEN r.prixTotal ELSE 0 END), 0) DESC
    """)
    List<Object[]> aggregateCustomerReservations(Pageable pageable);

    @Query("""
        SELECT COUNT(DISTINCT r.userId)
        FROM Reservation r
        WHERE r.statut <> ma.locavite.reservation.domain.ReservationStatus.CANCELLED
    """)
    long countDistinctActiveCustomers();
}
