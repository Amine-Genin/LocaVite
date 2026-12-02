package ma.locavite.payment.repository;

import ma.locavite.payment.domain.Payment;
import ma.locavite.payment.domain.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    List<Payment> findByReservationId(Long reservationId);

    List<Payment> findByReservationIdAndStatut(Long reservationId, PaymentStatus statut);

    Page<Payment> findByUserId(Long userId, Pageable pageable);

    Optional<Payment> findByCode(String code);

    Optional<Payment> findByReference(String reference);

    Optional<Payment> findByTransactionId(String transactionId);

    boolean existsByCode(String code);

    @Query("SELECT COALESCE(SUM(p.montant), 0) FROM Payment p WHERE p.reservationId = :reservationId AND p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS")
    BigDecimal sumSuccessAmountByReservationId(@Param("reservationId") Long reservationId);

    @Query("SELECT COALESCE(SUM(p.montant), 0) FROM Payment p WHERE p.userId = :userId AND p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS")
    BigDecimal sumSuccessAmountByUserId(@Param("userId") Long userId);

    List<Payment> findByReservationIdIn(List<Long> reservationIds);

    @Query("""
        SELECT COALESCE(SUM(p.montant), 0)
        FROM Payment p
        WHERE p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS
          AND COALESCE(p.paidAt, p.createdAt) >= :start
          AND COALESCE(p.paidAt, p.createdAt) <= :end
    """)
    BigDecimal sumSuccessfulRevenueBetween(@Param("start") Instant start, @Param("end") Instant end);

    @Query("""
        SELECT p
        FROM Payment p
        WHERE p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS
          AND COALESCE(p.paidAt, p.createdAt) >= :start
          AND COALESCE(p.paidAt, p.createdAt) <= :end
        ORDER BY COALESCE(p.paidAt, p.createdAt) ASC
    """)
    List<Payment> findSuccessfulPaymentsBetween(@Param("start") Instant start, @Param("end") Instant end);

    @Query("""
        SELECT r.vehicleId, COALESCE(SUM(p.montant), 0), COUNT(DISTINCT r.id)
        FROM Payment p
        JOIN Reservation r ON p.reservationId = r.id
        WHERE p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS
          AND COALESCE(p.paidAt, p.createdAt) >= :start
          AND COALESCE(p.paidAt, p.createdAt) <= :end
        GROUP BY r.vehicleId
        ORDER BY SUM(p.montant) DESC
    """)
    List<Object[]> aggregateRevenueByVehicleBetween(@Param("start") Instant start, @Param("end") Instant end);

    @Query("""
        SELECT v.category.id, v.category.name, COALESCE(SUM(p.montant), 0), COUNT(DISTINCT r.id)
        FROM Payment p
        JOIN Reservation r ON p.reservationId = r.id
        JOIN Vehicle v ON r.vehicleId = v.id
        WHERE p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS
          AND COALESCE(p.paidAt, p.createdAt) >= :start
          AND COALESCE(p.paidAt, p.createdAt) <= :end
        GROUP BY v.category.id, v.category.name
        ORDER BY SUM(p.montant) DESC
    """)
    List<Object[]> aggregateRevenueByCategoryBetween(@Param("start") Instant start, @Param("end") Instant end);

    @Query("""
        SELECT r.vehicleId, COALESCE(SUM(p.montant), 0)
        FROM Payment p
        JOIN Reservation r ON p.reservationId = r.id
        WHERE p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS
        GROUP BY r.vehicleId
    """)
    List<Object[]> aggregateSuccessfulRevenueByVehicleAll();

    @Query("""
        SELECT p.userId, COUNT(DISTINCT p.reservationId), COALESCE(SUM(p.montant), 0)
        FROM Payment p
        WHERE p.statut = ma.locavite.payment.domain.PaymentStatus.SUCCESS
        GROUP BY p.userId
        ORDER BY SUM(p.montant) DESC
    """)
    List<Object[]> aggregateTopSpendingCustomers(Pageable pageable);
}
