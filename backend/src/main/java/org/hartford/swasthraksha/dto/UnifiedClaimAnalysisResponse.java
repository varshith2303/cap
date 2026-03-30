package org.hartford.swasthraksha.dto;

import java.util.List;

public class UnifiedClaimAnalysisResponse {

    private String claimNumber;
    private String finalDecision; // APPROVED, MANUAL_REVIEW, REJECTED
    private int fraudScore; // 0 to 100
    private String riskLevel; // LOW, MEDIUM, HIGH
    private String explanation;
    private List<DetectedPattern> detectedPatterns;
    private boolean documentDiscrepancyFound;
    private boolean llmAnalysisAvailable;
    private String recommendedAction;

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

    public List<DetectedPattern> getDetectedPatterns() { return detectedPatterns; }
    public void setDetectedPatterns(List<DetectedPattern> detectedPatterns) { this.detectedPatterns = detectedPatterns; }

    public boolean isDocumentDiscrepancyFound() { return documentDiscrepancyFound; }
    public void setDocumentDiscrepancyFound(boolean documentDiscrepancyFound) { this.documentDiscrepancyFound = documentDiscrepancyFound; }

    public boolean isLlmAnalysisAvailable() { return llmAnalysisAvailable; }
    public void setLlmAnalysisAvailable(boolean llmAnalysisAvailable) { this.llmAnalysisAvailable = llmAnalysisAvailable; }

    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
}
