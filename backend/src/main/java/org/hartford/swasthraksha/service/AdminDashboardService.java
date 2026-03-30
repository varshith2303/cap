package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.dto.DashboardPendingResponse;
import org.hartford.swasthraksha.dto.DashboardSummaryResponse;
import org.hartford.swasthraksha.dto.DashboardTrendResponse;
import org.hartford.swasthraksha.model.Payment;
import org.hartford.swasthraksha.model.PaymentStatus;
import org.hartford.swasthraksha.model.PaymentType;
import org.hartford.swasthraksha.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class AdminDashboardService {

    @Autowired
    private PaymentRepository paymentRepository;

    // ── 1. Financial Summary ────────────────────────────────────────────────

    /**
     * Computes total premiums collected, total claim payouts disbursed, and net balance.
     * Only SUCCESS payments are considered for both figures.
     */
    @Transactional(readOnly = true)
    public DashboardSummaryResponse getFinancialSummary() {
        Double totalPremium = nullSafe(
                paymentRepository.sumAmountByPaymentTypeAndStatus(PaymentType.PREMIUM_PAYMENT, PaymentStatus.SUCCESS));
        Double totalPayout = nullSafe(
                paymentRepository.sumAmountByPaymentTypeAndStatus(PaymentType.CLAIM_PAYOUT, PaymentStatus.SUCCESS));
        Double netAmount = totalPremium - totalPayout;
        return new DashboardSummaryResponse(totalPremium, totalPayout, netAmount);
    }

    // ── 2. 6-Month Trend Analysis ───────────────────────────────────────────

    /**
     * Returns monthly aggregated premium and payout figures for the last 6 calendar months.
     * The result list is ordered chronologically from the oldest to the current month.
     * Each entry uses "MMM ''yy" format as the month label (e.g. "Jan '26").
     */
    @Transactional(readOnly = true)
    public List<DashboardTrendResponse> getTrendAnalysis() {
        LocalDateTime sixMonthsAgo = LocalDateTime.now().minusMonths(6).withDayOfMonth(1)
                .withHour(0).withMinute(0).withSecond(0).withNano(0);

        List<Payment> payments = paymentRepository.findAllSince(sixMonthsAgo);

        // Build an ordered map keyed by "MMM 'yy" for the past 6 months so that
        // months with zero activity are still represented in the response.
        LinkedHashMap<String, DashboardTrendResponse> trendMap = buildEmptyTrendMap();

        DateTimeFormatter labelFormatter = DateTimeFormatter.ofPattern("MMM ''yy");

        for (Payment payment : payments) {
            if (payment.getPaymentDate() == null || payment.getAmount() == null) continue;

            String label = payment.getPaymentDate().format(labelFormatter);

            // Only include months that fall within our 6-month window
            if (!trendMap.containsKey(label)) continue;

            DashboardTrendResponse entry = trendMap.get(label);

            if (payment.getPaymentType() == PaymentType.PREMIUM_PAYMENT
                    && payment.getStatus() == PaymentStatus.SUCCESS) {
                entry.setPremium(entry.getPremium() + payment.getAmount());
            } else if (payment.getPaymentType() == PaymentType.CLAIM_PAYOUT
                    && payment.getStatus() == PaymentStatus.SUCCESS) {
                entry.setPayout(entry.getPayout() + payment.getAmount());
            }
        }

        return new ArrayList<>(trendMap.values());
    }

    /**
     * Builds an ordered map with one zero-valued entry for each of the last 6 months,
     * starting from (current month − 5) up to and including the current month.
     */
    private LinkedHashMap<String, DashboardTrendResponse> buildEmptyTrendMap() {
        LinkedHashMap<String, DashboardTrendResponse> map = new LinkedHashMap<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM ''yy");
        LocalDateTime cursor = LocalDateTime.now().minusMonths(5)
                .withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0);

        for (int i = 0; i < 6; i++) {
            String label = cursor.format(formatter);
            map.put(label, new DashboardTrendResponse(label, 0.0, 0.0));
            cursor = cursor.plusMonths(1);
        }
        return map;
    }

    // ── 3. Pending Payout Insights ──────────────────────────────────────────

    /**
     * Returns total pending payout amount and the count of pending claim payout records.
     */
    @Transactional(readOnly = true)
    public DashboardPendingResponse getPendingPayouts() {
        Double pendingAmount = nullSafe(
                paymentRepository.sumAmountByPaymentTypeAndStatus(PaymentType.CLAIM_PAYOUT, PaymentStatus.PENDING));
        Long pendingCount = paymentRepository.countByPaymentTypeAndStatus(PaymentType.CLAIM_PAYOUT, PaymentStatus.PENDING);
        return new DashboardPendingResponse(pendingAmount, pendingCount == null ? 0L : pendingCount);
    }

    // ── Utility ─────────────────────────────────────────────────────────────

    /** Ensures a potentially-null aggregate result is treated as zero. */
    private Double nullSafe(Double value) {
        return value == null ? 0.0 : value;
    }
}
