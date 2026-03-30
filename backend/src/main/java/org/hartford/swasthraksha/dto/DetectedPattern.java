package org.hartford.swasthraksha.dto;

public class DetectedPattern {
    private String pattern;
    private String severity;
    private String detail;
    private int riskContribution;
    private boolean triggered;
    private int metadataCount;

    public DetectedPattern() {}

    public DetectedPattern(String pattern, String severity, String detail, int riskContribution, boolean triggered) {
        this.pattern = pattern;
        this.severity = severity;
        this.detail = detail;
        this.riskContribution = riskContribution;
        this.triggered = triggered;
    }

    public String getPattern() { return pattern; }
    public void setPattern(String pattern) { this.pattern = pattern; }

    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }

    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }

    public int getRiskContribution() { return riskContribution; }
    public void setRiskContribution(int riskContribution) { this.riskContribution = riskContribution; }

    public boolean isTriggered() { return triggered; }
    public void setTriggered(boolean triggered) { this.triggered = triggered; }

    public int getMetadataCount() { return metadataCount; }
    public void setMetadataCount(int metadataCount) { this.metadataCount = metadataCount; }
}
