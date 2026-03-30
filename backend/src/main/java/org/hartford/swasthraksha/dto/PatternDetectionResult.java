package org.hartford.swasthraksha.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated result from the Pattern Detection layer.
 * Combines all fraud pattern signals into a single object passed to the LLM Reasoning layer.
 */
public class PatternDetectionResult {

    private boolean diagnosisCostMismatch;
    private long claimsAtSameHospital;
    private boolean hospitalLockIn;
    private AbnormalFrequencySignal abnormalFrequency;
    /** Human-readable list of triggered signal descriptions for the LLM prompt. */
    private List<String> signals = new ArrayList<>();

    public PatternDetectionResult() {
        this.abnormalFrequency = AbnormalFrequencySignal.notDetected();
    }

    public boolean isDiagnosisCostMismatch() { return diagnosisCostMismatch; }
    public void setDiagnosisCostMismatch(boolean diagnosisCostMismatch) {
        this.diagnosisCostMismatch = diagnosisCostMismatch;
        if (diagnosisCostMismatch) signals.add("Diagnosis-cost mismatch: claim amount is inconsistent with typical costs for the stated diagnosis.");
    }

    public long getClaimsAtSameHospital() { return claimsAtSameHospital; }
    public void setClaimsAtSameHospital(long claimsAtSameHospital) { this.claimsAtSameHospital = claimsAtSameHospital; }

    public boolean isHospitalLockIn() { return hospitalLockIn; }
    public void setHospitalLockIn(boolean hospitalLockIn) {
        this.hospitalLockIn = hospitalLockIn;
        if (hospitalLockIn) signals.add("Hospital lock-in: user has filed " + claimsAtSameHospital + " claims from the same hospital.");
    }

    public AbnormalFrequencySignal getAbnormalFrequency() { return abnormalFrequency; }
    public void setAbnormalFrequency(AbnormalFrequencySignal abnormalFrequency) {
        this.abnormalFrequency = abnormalFrequency;
        if (abnormalFrequency != null && abnormalFrequency.isDetected()) {
            signals.add("Abnormal claim frequency: " + abnormalFrequency.getClaimsCount() +
                    " claims with " + abnormalFrequency.getDistinctConditions() +
                    " distinct unrelated conditions in 6 months (risk: " + abnormalFrequency.getRisk() + ").");
        }
    }

    public List<String> getSignals() { return signals; }
    public void setSignals(List<String> signals) { this.signals = signals; }

    public boolean hasAnySignal() {
        return diagnosisCostMismatch || hospitalLockIn ||
               (abnormalFrequency != null && abnormalFrequency.isDetected());
    }
}
