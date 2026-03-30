package org.hartford.swasthraksha.dto;

public class DashboardSummaryResponse {

    private Double totalPremium;
    private Double totalPayout;
    private Double netAmount;

    public DashboardSummaryResponse() {}

    public DashboardSummaryResponse(Double totalPremium, Double totalPayout, Double netAmount) {
        this.totalPremium = totalPremium;
        this.totalPayout = totalPayout;
        this.netAmount = netAmount;
    }

    public Double getTotalPremium() { return totalPremium; }
    public void setTotalPremium(Double totalPremium) { this.totalPremium = totalPremium; }

    public Double getTotalPayout() { return totalPayout; }
    public void setTotalPayout(Double totalPayout) { this.totalPayout = totalPayout; }

    public Double getNetAmount() { return netAmount; }
    public void setNetAmount(Double netAmount) { this.netAmount = netAmount; }
}
