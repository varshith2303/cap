package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.dto.ClaimDecisionResult;
import org.hartford.swasthraksha.dto.DocumentIntelligenceResult;
import org.hartford.swasthraksha.dto.LLMReasoningResult;
import org.hartford.swasthraksha.dto.PatternDetectionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Layer 5: Final Decision Engine
 * Applies the fraud score thresholds and hard override rules
 * to produce the definitive claim decision.
 *
 * Score thresholds:
 *   0–30  → APPROVE
 *   31–60 → REVIEW
 *   61–100 → REJECT
 *
 * Override rules (applied regardless of score):
 *   - Document SUSPICIOUS → force REVIEW (minimum)
 *   - Amount discrepancy + date mismatch (both true) → force REVIEW
 *   - Abnormal frequency HIGH risk → force REVIEW (minimum)
 */
@Service
public class DecisionService {

    private static final Logger log = LoggerFactory.getLogger(DecisionService.class);

    public ClaimDecisionResult decide(
            String claimNumber,
            LLMReasoningResult llmResult,
            DocumentIntelligenceResult docResult,
            PatternDetectionResult patternResult) {

        int fraudScore = llmResult.getFraudScore();
        String llmDecision = llmResult.getRecommendedDecision() != null
                ? llmResult.getRecommendedDecision().toUpperCase() : "REVIEW";

        // ── Step 1: Map score to base decision ───────────────────
        String baseDecision = mapScoreToDecision(fraudScore);
        log.info("[DecisionService] claim={}: fraudScore={}, LLM recommended={}, base decision={}",
                claimNumber, fraudScore, llmDecision, baseDecision);

        // ── Step 2: Apply override rules ─────────────────────────
        String finalDecision = applyOverrides(baseDecision, docResult, patternResult);
        if (!finalDecision.equals(baseDecision)) {
            log.warn("[DecisionService] Override applied for claim={}: '{}' → '{}'",
                    claimNumber, baseDecision, finalDecision);
        }

        // ── Step 3: Build risk level ──────────────────────────────
        String riskLevel = mapScoreToRisk(fraudScore);

        // ── Step 4: Collect detected patterns ────────────────────
        List<String> detectedPatterns = new ArrayList<>(patternResult.getSignals());
        if (docResult != null) {
            if (docResult.isAmountDiscrepancy()) detectedPatterns.add("Document amount discrepancy detected.");
            if (docResult.isDateMismatch()) detectedPatterns.add("Document date mismatch detected.");
            if ("SUSPICIOUS".equalsIgnoreCase(docResult.getDocumentAuthenticity())) {
                detectedPatterns.add("Document marked as SUSPICIOUS by AI.");
            }
        }
        if (!llmResult.isLlmAvailable()) {
            detectedPatterns.add("Note: LLM reasoning unavailable — decision based on rule engine and pattern detection only.");
        }

        // ── Step 5: Assemble result ───────────────────────────────
        ClaimDecisionResult result = new ClaimDecisionResult();
        result.setClaimNumber(claimNumber);
        result.setFinalDecision(finalDecision);
        result.setFraudScore(fraudScore);
        result.setRiskLevel(riskLevel);
        result.setExplanation(llmResult.getAnalystSummary());
        result.setDetectedPatterns(detectedPatterns);
        result.setDocumentDiscrepancyFound(docResult != null &&
                (docResult.isAmountDiscrepancy() || docResult.isDateMismatch() ||
                 "SUSPICIOUS".equalsIgnoreCase(docResult.getDocumentAuthenticity())));
        result.setLlmAnalysisAvailable(llmResult.isLlmAvailable());

        log.info("[DecisionService] Final decision for claim={}: decision={}, risk={}, score={}, patterns={}",
                claimNumber, finalDecision, riskLevel, fraudScore, detectedPatterns.size());

        return result;
    }

    // ──────────────────────────────────────────────
    // Private helpers
    // ──────────────────────────────────────────────

    private String mapScoreToDecision(int score) {
        if (score <= 30)  return "APPROVE";
        if (score <= 60)  return "REVIEW";
        return "REJECT";
    }

    private String mapScoreToRisk(int score) {
        if (score <= 30)  return "LOW";
        if (score <= 60)  return "MEDIUM";
        return "HIGH";
    }

    private String applyOverrides(String baseDecision,
                                  DocumentIntelligenceResult doc,
                                  PatternDetectionResult pattern) {
        String decision = baseDecision;

        // Override 1: Suspicious document → at least REVIEW
        if (doc != null && "SUSPICIOUS".equalsIgnoreCase(doc.getDocumentAuthenticity())) {
            decision = escalate(decision, "REVIEW");
        }

        // Override 2: Both amount discrepancy AND date mismatch → at least REVIEW
        if (doc != null && doc.isAmountDiscrepancy() && doc.isDateMismatch()) {
            decision = escalate(decision, "REVIEW");
        }

        // Override 3: Abnormal frequency HIGH risk → at least REVIEW
        if (pattern != null) {
            var freq = pattern.getAbnormalFrequency();
            if (freq != null && freq.isDetected() && "HIGH".equalsIgnoreCase(freq.getRisk())) {
                decision = escalate(decision, "REVIEW");
            }
        }

        return decision;
    }

    /** Ensures decision is never downgraded — only escalated. */
    private String escalate(String current, String minimum) {
        int currentOrder  = decisionOrder(current);
        int minimumOrder  = decisionOrder(minimum);
        return currentOrder >= minimumOrder ? current : minimum;
    }

    private int decisionOrder(String decision) {
        return switch (decision) {
            case "APPROVE" -> 0;
            case "REVIEW"  -> 1;
            case "REJECT"  -> 2;
            default        -> 0;
        };
    }
}
