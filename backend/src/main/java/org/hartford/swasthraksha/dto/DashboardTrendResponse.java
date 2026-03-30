package org.hartford.swasthraksha.dto;

public class DashboardTrendResponse {

    private String month;
    private Double premium;
    private Double payout;

    public DashboardTrendResponse() {}

    public DashboardTrendResponse(String month, Double premium, Double payout) {
        this.month = month;
        this.premium = premium;
        this.payout = payout;
    }

    public String getMonth() { return month; }
    public void setMonth(String month) { this.month = month; }

    public Double getPremium() { return premium; }
    public void setPremium(Double premium) { this.premium = premium; }

    public Double getPayout() { return payout; }
    public void setPayout(Double payout) { this.payout = payout; }
}
