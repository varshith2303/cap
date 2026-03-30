package org.hartford.swasthraksha.dto;

import java.util.List;

/**
 * Structured result from the LLM Reasoning Layer (Gemini).
 * The Gemini API is instructed to produce strict JSON matching this structure.
 */
public class LLMReasoningResult {

    private int fraudScore;
    /** Values: "APPROVE", "REVIEW", "REJECT" */
    private String recommendedDecision;
    private List<String> inconsistencies;
    private String analystSummary;
    private boolean llmAvailable = true;

    public LLMReasoningResult() {}

    /** Fallback result used when the LLM API is unavailable. */
    public static LLMReasoningResult fallback(int patternBasedScore) {
        LLMReasoningResult r = new LLMReasoningResult();
        r.setFraudScore(patternBasedScore);
        r.setRecommendedDecision(patternBasedScore >= 60 ? "REJECT" : patternBasedScore >= 30 ? "REVIEW" : "APPROVE");
        r.setAnalystSummary("AI reasoning service unavailable. Decision based on rule engine and pattern detection only.");
        r.setLlmAvailable(false);
        return r;
    }

    public int getFraudScore() { return fraudScore; }
    public void setFraudScore(int fraudScore) { this.fraudScore = fraudScore; }

    public String getRecommendedDecision() { return recommendedDecision; }
    public void setRecommendedDecision(String recommendedDecision) { this.recommendedDecision = recommendedDecision; }

    public List<String> getInconsistencies() { return inconsistencies; }
    public void setInconsistencies(List<String> inconsistencies) { this.inconsistencies = inconsistencies; }

    public String getAnalystSummary() { return analystSummary; }
    public void setAnalystSummary(String analystSummary) { this.analystSummary = analystSummary; }

    public boolean isLlmAvailable() { return llmAvailable; }
    public void setLlmAvailable(boolean llmAvailable) { this.llmAvailable = llmAvailable; }
}
