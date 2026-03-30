package org.hartford.swasthraksha.controller;

import org.hartford.swasthraksha.dto.DashboardPendingResponse;
import org.hartford.swasthraksha.dto.DashboardSummaryResponse;
import org.hartford.swasthraksha.dto.DashboardTrendResponse;
import org.hartford.swasthraksha.service.AdminDashboardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller exposing admin-only dashboard analytics endpoints.
 * All routes are prefixed with /api/admin/dashboard.
 */
@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    @Autowired
    private AdminDashboardService adminDashboardService;

    /**
     * GET /api/admin/dashboard/summary
     * Returns total premiums collected, total claim payouts disbursed, and net balance.
     */
    @GetMapping("/summary")
    public ResponseEntity<DashboardSummaryResponse> getFinancialSummary() {
        return ResponseEntity.ok(adminDashboardService.getFinancialSummary());
    }

    /**
     * GET /api/admin/dashboard/trends
     * Returns a 6-entry list of monthly premium and payout totals for the last 6 months.
     */
    @GetMapping("/trends")
    public ResponseEntity<List<DashboardTrendResponse>> getTrends() {
        return ResponseEntity.ok(adminDashboardService.getTrendAnalysis());
    }

    /**
     * GET /api/admin/dashboard/pending
     * Returns the total pending payout amount and the count of pending claim payout records.
     */
    @GetMapping("/pending")
    public ResponseEntity<DashboardPendingResponse> getPendingPayouts() {
        return ResponseEntity.ok(adminDashboardService.getPendingPayouts());
    }
}
