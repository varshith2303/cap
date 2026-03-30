package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.dto.*;
import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.repository.ClaimRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Layer 6: Orchestrator Service
 * Coordinates the full AI claim processing pipeline:
 * Document Service -> Pattern Service -> LLM Reasoner -> Decision Engine.
 * Saves the final AI analysis to the Claim entity.
 */
@Service
public class ClaimProcessingService {

    private static final Logger log = LoggerFactory.getLogger(ClaimProcessingService.class);

    @Autowired private ClaimRepository claimRepository;
    @Autowired private ClaimAnalysisService legacyAnalysisService; // Contains Vertex AI rules + Gemini Document Vision
    @Autowired private PatternService patternService;
    @Autowired private LLMService llmService;
    @Autowired private DecisionService decisionService;

    // Optional: Rule engine could be integrated here, but focusing on the requested Layers 2-5

    public ClaimDecisionResult processClaim(Long claimId) {
        log.info("[Pipeline] Starting full AI claim analysis for claimId={}", claimId);

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new IllegalArgumentException("Claim not found: " + claimId));

        // ── Layer 2: Document Intelligence (Gemini Vision) ────────
        // Reuse the existing robust Document Vision implementation from ClaimAnalysisService
        DocumentIntelligenceResult docResult = null;
        try {
            log.info("[Pipeline] Layer 2: Running Document Intelligence...");
            ClaimDocumentAnalysisResponse rawDocResponse = legacyAnalysisService.analyzeClaimDocuments(claimId);
            docResult = mapDocumentResponse(rawDocResponse);
        } catch (Exception e) {
            log.error("[Pipeline] Document Intelligence failed for claimId={}: {}", claimId, e.getMessage());
            docResult = DocumentIntelligenceResult.unavailable();
        }

        // ── Layer 3: Pattern Detection (DB + Heuristics + LLM) ────
        PatternDetectionResult patternResult = null;
        try {
            log.info("[Pipeline] Layer 3: Running Pattern Detection...");
            patternResult = patternService.detect(claim);
        } catch (Exception e) {
            log.error("[Pipeline] Pattern Detection failed for claimId={}: {}", claimId, e.getMessage());
            // Fallback: empty patterns
            patternResult = new PatternDetectionResult();
        }

        // ── Layer 4: LLM Reasoning (Gemini Structured JSON) ───────
        log.info("[Pipeline] Layer 4: Running LLM Reasoning...");
        LLMReasoningResult llmResult = llmService.reason(claim, docResult, patternResult);

        // ── Layer 5: Decision Engine (Rules + Overrides) ──────────
        log.info("[Pipeline] Layer 5: Running Final Decision Engine...");
        ClaimDecisionResult finalDecision = decisionService.decide(
                claim.getClaimNumber(), llmResult, docResult, patternResult);

        // ── Update DB ─────────────────────────────────────────────
        saveAnalysisToClaim(claim, finalDecision, llmResult.getAnalystSummary());

        log.info("[Pipeline] Pipeline execution complete for claimId={}. Decision: {}, Score: {}",
                claimId, finalDecision.getFinalDecision(), finalDecision.getFraudScore());

        return finalDecision;
    }

    private DocumentIntelligenceResult mapDocumentResponse(ClaimDocumentAnalysisResponse raw) {
        DocumentIntelligenceResult r = new DocumentIntelligenceResult();
        
        // Map abstract summary fields into our strict DTO structure where possible
        r.setDocumentAuthenticity(raw.isDocumentValid() ? "AUTHENTIC" : "SUSPICIOUS");
        
        // Very basic parsing since raw details are a block of text
        String mismatch = raw.getMismatchDetails() != null ? raw.getMismatchDetails().toLowerCase() : "";
        r.setAmountDiscrepancy(mismatch.contains("amount"));
        r.setDateMismatch(mismatch.contains("date") || mismatch.contains("admission") || mismatch.contains("discharge"));
        
        r.setNotes(raw.getSummary() + " | " + raw.getMismatchDetails());
        return r;
    }

    private void saveAnalysisToClaim(Claim claim, ClaimDecisionResult decision, String analystSummary) {
        claim.setFraudScore(decision.getFraudScore());
        claim.setRiskLevel(decision.getRiskLevel());
        claim.setAnalystSummary(analystSummary);
        
        String patternsJson = "[" + String.join(", ", decision.getDetectedPatterns().stream()
                .map(p -> "\"" + p.replace("\"", "\\\"") + "\"")
                .toList()) + "]";
        claim.setDetectedPatterns(patternsJson);

        claimRepository.save(claim);
        log.info("[Pipeline] Saved AI analysis to Claim database record.");
    }
}
