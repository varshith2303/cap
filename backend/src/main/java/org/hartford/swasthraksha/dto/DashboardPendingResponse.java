package org.hartford.swasthraksha.dto;

public class DashboardPendingResponse {

    private Double pendingAmount;
    private Long pendingClaimsCount;

    public DashboardPendingResponse() {}

    public DashboardPendingResponse(Double pendingAmount, Long pendingClaimsCount) {
        this.pendingAmount = pendingAmount;
        this.pendingClaimsCount = pendingClaimsCount;
    }

    public Double getPendingAmount() { return pendingAmount; }
    public void setPendingAmount(Double pendingAmount) { this.pendingAmount = pendingAmount; }

    public Long getPendingClaimsCount() { return pendingClaimsCount; }
    public void setPendingClaimsCount(Long pendingClaimsCount) { this.pendingClaimsCount = pendingClaimsCount; }
}
