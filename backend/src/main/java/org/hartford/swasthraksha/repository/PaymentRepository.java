package org.hartford.swasthraksha.repository;

import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.model.Payment;
import org.hartford.swasthraksha.model.PaymentStatus;
import org.hartford.swasthraksha.model.PaymentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // Check if a payment of a specific type already exists for a given claim
    boolean existsByClaimAndPaymentType(Claim claim, PaymentType paymentType);

    // Get all payments for a specific user
    List<Payment> findByUser_Id(Long userId);

    // Get all payments for a specific policy
    List<Payment> findByPolicy_Id(Long policyId);

    // Additional helpful queries if needed later
    List<Payment> findByPaymentType(PaymentType paymentType);

    // Get all payments for admin ledger
    List<Payment> findAllByOrderByPaymentDateDesc();

    // ── Dashboard Aggregations ──────────────────────────────────────────────

    /**
     * Returns the SUM of payment amounts for a given type and status.
     * Returns null when no matching rows exist — callers must handle null-safety.
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.paymentType = :type AND p.status = :status")
    Double sumAmountByPaymentTypeAndStatus(
            @Param("type") PaymentType type,
            @Param("status") PaymentStatus status);

    /**
     * Returns the COUNT of payments for a given type and status.
     */
    @Query("SELECT COUNT(p) FROM Payment p WHERE p.paymentType = :type AND p.status = :status")
    Long countByPaymentTypeAndStatus(
            @Param("type") PaymentType type,
            @Param("status") PaymentStatus status);

    /**
     * Fetches all payments whose paymentDate is on or after the given date.
     * Used to aggregate the 6-month trend in the service layer.
     */
    @Query("SELECT p FROM Payment p WHERE p.paymentDate >= :since ORDER BY p.paymentDate ASC")
    List<Payment> findAllSince(@Param("since") LocalDateTime since);
}
