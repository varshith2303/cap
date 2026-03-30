package org.hartford.swasthraksha.dto;

import java.util.List;

/**
 * Final output of the AI-powered claim decision pipeline.
 * This is returned by the API to the frontend (Claims Officer dashboard).
 */
public class ClaimDecisionResult {

    private String claimNumber;
    /** Values: "APPROVE", "REVIEW", "REJECT" */
    private String finalDecision;
    private int fraudScore;
    /** Values: "LOW", "MEDIUM", "HIGH" */
    private String riskLevel;
    private String explanation;
    private List<String> detectedPatterns;
    private boolean documentDiscrepancyFound;
    private boolean llmAnalysisAvailable;

    public ClaimDecisionResult() {}

    public String getClaimNumber() { return claimNumber; }
    public void setClaimNumber(String claimNumber) { this.claimNumber = claimNumber; }

    public String getFinalDecision() { return finalDecision; }
    public void setFinalDecision(String finalDecision) { this.finalDecision = finalDecision; }

    public int getFraudScore() { return fraudScore; }
    public void setFraudScore(int fraudScore) { this.fraudScore = fraudScore; }

    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public List<String> getDetectedPatterns() { return detectedPatterns; }
    public void setDetectedPatterns(List<String> detectedPatterns) { this.detectedPatterns = detectedPatterns; }

    public boolean isDocumentDiscrepancyFound() { return documentDiscrepancyFound; }
    public void setDocumentDiscrepancyFound(boolean documentDiscrepancyFound) { this.documentDiscrepancyFound = documentDiscrepancyFound; }

    public boolean isLlmAnalysisAvailable() { return llmAnalysisAvailable; }
    public void setLlmAnalysisAvailable(boolean llmAnalysisAvailable) { this.llmAnalysisAvailable = llmAnalysisAvailable; }
}
