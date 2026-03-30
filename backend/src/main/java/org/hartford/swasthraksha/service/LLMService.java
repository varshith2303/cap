package org.hartford.swasthraksha.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.hartford.swasthraksha.dto.DocumentIntelligenceResult;
import org.hartford.swasthraksha.dto.PatternDetectionResult;
import org.hartford.swasthraksha.dto.LLMReasoningResult;
import org.hartford.swasthraksha.model.Claim;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Layer 4: LLM Reasoning Layer
 * Assembles all signals (claim data + document intelligence + pattern signals)
 * into a master prompt sent to Gemini API.
 * Enforces strict JSON output for direct Java parsing.
 */
@Service
public class LLMService {

    private static final Logger log = LoggerFactory.getLogger(LLMService.class);

    @Autowired private GeminiService geminiService;
    @Autowired private ObjectMapper objectMapper;

    /**
     * Generic text generation entry point for conversational features.
     */
    public String generate(String prompt) {
        return geminiService.generate(prompt);
    }

    /**
     * Run the master LLM reasoning over all gathered inputs.
     * Falls back to a score-only result if the Gemini call fails.
     */
    public LLMReasoningResult reason(
            Claim claim,
            DocumentIntelligenceResult docResult,
            PatternDetectionResult patternResult) {

        String prompt = buildMasterPrompt(claim, docResult, patternResult);
        log.info("[LLMService] Sending master reasoning prompt for claim={} (prompt length={})",
                claim.getClaimNumber(), prompt.length());

        try {
            String response = geminiService.generate(prompt);
            response = stripMarkdown(response);
            log.info("[LLMService] Gemini reasoning response for claim={}: {}", claim.getClaimNumber(), response);

            LLMReasoningResult result = objectMapper.readValue(response, LLMReasoningResult.class);
            result.setLlmAvailable(true);
            return result;

        } catch (Exception e) {
            log.error("[LLMService] Gemini reasoning failed for claim={}: {}", claim.getClaimNumber(), e.getMessage());
            // Compute a pattern-based fallback score
            int fallbackScore = computeFallbackScore(docResult, patternResult);
            return LLMReasoningResult.fallback(fallbackScore);
        }
    }

    // ──────────────────────────────────────────────
    // Prompt Construction
    // ──────────────────────────────────────────────

    private String buildMasterPrompt(Claim claim,
                                     DocumentIntelligenceResult doc,
                                     PatternDetectionResult pattern) {

        String docSection = buildDocSection(doc);
        String patternSection = buildPatternSection(pattern);
        String policyContext = buildPolicyContext(claim);

        return """
                You are a senior fraud analyst for SwasthRaksha Health Insurance.
                You have been given the following claim data along with automated signals from pattern detection and document intelligence systems.

                Your task is to:
                1. Assign a fraud score between 0 and 100 (0 = no fraud risk, 100 = definite fraud).
                2. Suggest one of these decisions: APPROVE (score 0-30), REVIEW (score 31-60), REJECT (score 61-100).
                3. List any inconsistencies you detect across all inputs.
                4. Write a concise analyst_summary (2-4 sentences) combining all signals that explains the decision clearly.
                   - Mention claim amount, frequency, hospital usage, or document issues where relevant.
                   - Suggest next steps (e.g., "Request additional MRI report", "Escalate to fraud team").

                OUTPUT: Return ONLY a valid JSON object. No markdown, no explanation outside JSON.

                OUTPUT FORMAT (STRICT):
                {
                  "fraud_score": <integer 0-100>,
                  "recommended_decision": "<APPROVE|REVIEW|REJECT>",
                  "inconsistencies": ["<string>", ...],
                  "analyst_summary": "<2-4 sentence plain-language explanation and next steps>"
                }

                ── CLAIM DATA ────────────────────────────────────────
                Claim Number      : %s
                Claim Amount      : ₹%s
                Diagnosis / Reason: %s
                Hospital          : %s
                Admission Date    : %s
                Discharge Date    : %s

                ── POLICY CONTEXT ───────────────────────────────────
                %s

                ── DOCUMENT INTELLIGENCE SIGNALS ───────────────────
                %s

                ── FRAUD PATTERN SIGNALS ────────────────────────────
                %s
                ────────────────────────────────────────────────────
                """.formatted(
                claim.getClaimNumber(),
                claim.getClaimAmount(),
                claim.getClaimReason(),
                claim.getHospitalName(),
                claim.getAdmissionDate(),
                claim.getDischargeDate(),
                policyContext,
                docSection,
                patternSection
        );
    }

    private String buildDocSection(DocumentIntelligenceResult doc) {
        if (doc == null) return "  Document analysis not available.";
        return String.format(
                """
                  Amount Discrepancy    : %s
                  Date Mismatch         : %s
                  Document Authenticity : %s
                  Extracted Diagnosis   : %s
                  Extracted Amount      : %s
                  Notes                 : %s""",
                doc.isAmountDiscrepancy() ? "YES ⚠" : "No",
                doc.isDateMismatch() ? "YES ⚠" : "No",
                doc.getDocumentAuthenticity() != null ? doc.getDocumentAuthenticity() : "UNVERIFIABLE",
                doc.getExtractedDiagnosis() != null ? doc.getExtractedDiagnosis() : "Not extracted",
                doc.getExtractedAmount() != null ? "₹" + doc.getExtractedAmount() : "Not extracted",
                doc.getNotes() != null ? doc.getNotes() : "None"
        );
    }

    private String buildPatternSection(PatternDetectionResult pattern) {
        if (pattern == null) return "  No pattern signals available.";

        StringBuilder sb = new StringBuilder();
        sb.append("  Diagnosis-Cost Mismatch : ").append(pattern.isDiagnosisCostMismatch() ? "YES ⚠" : "No").append("\n");
        sb.append("  Hospital Lock-in        : ").append(pattern.isHospitalLockIn()
                ? "YES ⚠ (" + pattern.getClaimsAtSameHospital() + " claims at same hospital)" : "No").append("\n");

        var freq = pattern.getAbnormalFrequency();
        if (freq != null && freq.isDetected()) {
            sb.append("  Abnormal Claim Frequency: YES ⚠\n");
            sb.append("    - Claims in 6 months  : ").append(freq.getClaimsCount()).append("\n");
            sb.append("    - Distinct conditions : ").append(freq.getDistinctConditions()).append("\n");
            sb.append("    - Risk level          : ").append(freq.getRisk()).append("\n");
        } else {
            sb.append("  Abnormal Claim Frequency: No\n");
        }

        if (!pattern.getSignals().isEmpty()) {
            sb.append("  Signal Details:\n");
            pattern.getSignals().forEach(s -> sb.append("    • ").append(s).append("\n"));
        }

        return sb.toString();
    }

    private String buildPolicyContext(Claim claim) {
        if (claim.getPolicy() == null) return "  Policy details not available.";
        return String.format(
                """
                  Policy Number    : %s
                  Coverage Amount  : ₹%s
                  Remaining Cover  : ₹%s
                  Policy Status    : %s""",
                claim.getPolicy().getPolicyNumber(),
                claim.getPolicy().getCoverageAmount(),
                claim.getPolicy().getRemainingCoverage(),
                claim.getPolicy().getStatus()
        );
    }

    // ──────────────────────────────────────────────
    // Fallback score computation (no LLM)
    // ──────────────────────────────────────────────

    private int computeFallbackScore(DocumentIntelligenceResult doc, PatternDetectionResult pattern) {
        int score = 0;
        if (doc != null) {
            if (doc.isAmountDiscrepancy()) score += 20;
            if (doc.isDateMismatch()) score += 15;
            if ("SUSPICIOUS".equalsIgnoreCase(doc.getDocumentAuthenticity())) score += 25;
        }
        if (pattern != null) {
            if (pattern.isDiagnosisCostMismatch()) score += 15;
            if (pattern.isHospitalLockIn()) score += 10;
            var freq = pattern.getAbnormalFrequency();
            if (freq != null && freq.isDetected()) {
                score += "HIGH".equalsIgnoreCase(freq.getRisk()) ? 20 : 10;
            }
        }
        return Math.min(score, 100);
    }

    private String stripMarkdown(String response) {
        if (response == null) return "";
        if (response.startsWith("```json")) response = response.substring(7);
        else if (response.startsWith("```")) response = response.substring(3);
        if (response.endsWith("```")) response = response.substring(0, response.length() - 3);
        return response.trim();
    }
}
