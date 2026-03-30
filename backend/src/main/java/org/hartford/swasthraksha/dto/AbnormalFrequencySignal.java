package org.hartford.swasthraksha.dto;

import java.util.List;

/**
 * Structured signal for the "Abnormal Claim Frequency" fraud pattern.
 * Returned when a user files multiple claims for medically unrelated conditions
 * in a short time window.
 */
public class AbnormalFrequencySignal {

    private String pattern = "abnormal_claim_frequency";
    private int claimsCount;
    private int distinctConditions;
    private List<String> conditions;
    /** Values: "LOW", "MEDIUM", "HIGH" */
    private String risk;
    private boolean detected;

    public AbnormalFrequencySignal() {}

    public static AbnormalFrequencySignal notDetected() {
        AbnormalFrequencySignal s = new AbnormalFrequencySignal();
        s.setDetected(false);
        s.setRisk("LOW");
        return s;
    }

    public String getPattern() { return pattern; }
    public void setPattern(String pattern) { this.pattern = pattern; }

    public int getClaimsCount() { return claimsCount; }
    public void setClaimsCount(int claimsCount) { this.claimsCount = claimsCount; }

    public int getDistinctConditions() { return distinctConditions; }
    public void setDistinctConditions(int distinctConditions) { this.distinctConditions = distinctConditions; }

    public List<String> getConditions() { return conditions; }
    public void setConditions(List<String> conditions) { this.conditions = conditions; }

    public String getRisk() { return risk; }
    public void setRisk(String risk) { this.risk = risk; }

    public boolean isDetected() { return detected; }
    public void setDetected(boolean detected) { this.detected = detected; }
}
