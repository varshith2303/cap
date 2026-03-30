package org.hartford.swasthraksha.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hartford.swasthraksha.dto.ClaimDocumentAnalysisResponse;
import org.hartford.swasthraksha.dto.DetectedPattern;
import org.hartford.swasthraksha.dto.UnifiedClaimAnalysisResponse;
import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.repository.ClaimRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class UnifiedClaimAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(UnifiedClaimAnalysisService.class);

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private FraudPatternDetectionService fraudPatternService;

    @Autowired
    private ClaimAnalysisService claimAnalysisService; // For Document Vision

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ObjectMapper objectMapper;

    public UnifiedClaimAnalysisResponse analyzeClaim(Long claimId) {
        log.info("[UnifiedAnalysis] Starting unified execution flow for claimId={}", claimId);

        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new IllegalArgumentException("Claim not found: " + claimId));
        Long userId = claim.getClaimant() != null ? claim.getClaimant().getId() : null;

        List<DetectedPattern> detectedPatterns = new ArrayList<>();

        // Step 1: Run Pattern 1 (Diagnosis-Cost Mismatch)
        log.info("[UnifiedAnalysis] Step 1: Diagnosis-Cost Mismatch");
        BigDecimal claimAmt = claim.getClaimAmount() != null ? BigDecimal.valueOf(claim.getClaimAmount()) : BigDecimal.ZERO;
        DetectedPattern p1 = fraudPatternService.detectDiagnosisCostMismatch(claimAmt, claim.getClaimReason());
        if (p1.isTriggered()) detectedPatterns.add(p1);

        // Step 2: Run Pattern 2 (Abnormal Frequency)
        log.info("[UnifiedAnalysis] Step 2: Abnormal Claim Frequency (w/ Gemini Call)");
        List<Claim> userClaims = userId != null ? claimRepository.findByClaimant_Id(userId) : List.of();
        DetectedPattern p2 = fraudPatternService.detectAbnormalFrequency(userId, userClaims);
        if (p2.isTriggered()) detectedPatterns.add(p2);
        
        int extractedUnrelatedCount = p2.getMetadataCount();

        // Step 3: Run Pattern 3 (Hospital Collusion Suspected)
        log.info("[UnifiedAnalysis] Step 3: Hospital Collusion Suspected");
        DetectedPattern p3 = fraudPatternService.detectHospitalCollusion(userId, claim.getHospitalName(), extractedUnrelatedCount);
        if (p3.isTriggered()) detectedPatterns.add(p3);

        // Step 4: Sum riskContributions -> fraudScore
        log.info("[UnifiedAnalysis] Step 4: Calculate fraudScore");
        int fraudScore = detectedPatterns.stream()
                .mapToInt(DetectedPattern::getRiskContribution)
                .sum();
        fraudScore = Math.min(fraudScore, 100);

        // Step 5: Derive riskLevel from fraudScore
        log.info("[UnifiedAnalysis] Step 5: Derive riskLevel");
        String riskLevel = calculateRiskLevel(fraudScore);

        // Step 6: Run document analysis (existing)
        log.info("[UnifiedAnalysis] Step 6: Document Analysis");
        ClaimDocumentAnalysisResponse docResponse = null;
        boolean docDiscrepancyFound = false;
        try {
            docResponse = claimAnalysisService.analyzeClaimDocuments(claimId);
            // Basic discrepancy logic based on the existing response
            if (docResponse != null && (!docResponse.isDocumentValid() || 
               (docResponse.getMismatchDetails() != null && !docResponse.getMismatchDetails().trim().isEmpty()))) {
                docDiscrepancyFound = true;
            }
        } catch (Exception e) {
            log.warn("[UnifiedAnalysis] Document analysis failed: {}", e.getMessage());
        }

        // Step 7: Build Final Prompt
        log.info("[UnifiedAnalysis] Step 7: Build final prompt");
        String finalPrompt = buildFinalGeminiPrompt(claim, fraudScore, riskLevel, detectedPatterns, docResponse);

        // Step 8: Call Gemini for explanation + recommendedAction + finalDecision
        log.info("[UnifiedAnalysis] Step 8: Call Gemini for unified synthesis");
        String finalDecision = "MANUAL_REVIEW";
        String explanation = "Manual review required. AI detected suspicious patterns.";
        String recommendedAction = "Escalate to senior claim officer for manual verification.";
        boolean llmAnalysisAvailable = false;

        try {
            String geminiResponse = geminiService.generate(finalPrompt);
            geminiResponse = stripMarkdown(geminiResponse);
            
            JsonNode geminiNode = objectMapper.readTree(geminiResponse);
            finalDecision = geminiNode.path("finalDecision").asText(finalDecision);
            explanation = geminiNode.path("explanation").asText(explanation);
            recommendedAction = geminiNode.path("recommendedAction").asText(recommendedAction);
            llmAnalysisAvailable = true;
            
        } catch (Exception e) {
            log.error("[UnifiedAnalysis] Final LLM compilation failed: {}", e.getMessage());
        }

        // Step 9: Build and return unified response
        log.info("[UnifiedAnalysis] Step 9: Returning Response");
        UnifiedClaimAnalysisResponse response = new UnifiedClaimAnalysisResponse();
        response.setClaimNumber(claim.getClaimNumber());
        response.setFinalDecision(finalDecision);
        response.setFraudScore(fraudScore);
        response.setRiskLevel(riskLevel);
        response.setExplanation(explanation);
        response.setDetectedPatterns(detectedPatterns);
        response.setDocumentDiscrepancyFound(docDiscrepancyFound);
        response.setLlmAnalysisAvailable(llmAnalysisAvailable);
        response.setRecommendedAction(recommendedAction);

        return response;
    }

    private String calculateRiskLevel(int fraudScore) {
        if (fraudScore <= 39) return "LOW";
        if (fraudScore <= 69) return "MEDIUM";
        return "HIGH";
    }

    private String buildFinalGeminiPrompt(Claim claim, int fraudScore, String riskLevel, 
                                          List<DetectedPattern> patterns, 
                                          ClaimDocumentAnalysisResponse docResponse) {
        
        StringBuilder patternText = new StringBuilder();
        if (patterns.isEmpty()) {
            patternText.append("None detected.");
        } else {
            for (DetectedPattern p : patterns) {
                patternText.append(String.format("- %s (Severity: %s): %s\n", p.getPattern(), p.getSeverity(), p.getDetail()));
            }
        }

        String docInfo = "No document analysis available.";
        if (docResponse != null) {
            docInfo = String.format("Document Valid: %b | Mismatches: %s | Summary: %s",
                    docResponse.isDocumentValid(), docResponse.getMismatchDetails(), docResponse.getSummary());
        }

        return """
                You are a senior claims assessment AI for a health insurance company.
                I have already calculated the risk metrics for this claim. Your job is to strictly synthesize these findings into an explanation and an action plan, and choose a final decision boundary.
                
                CLAIM CONTEXT:
                - Claim Number: %s
                - Reason/Diagnosis: %s
                - Amount: %s
                - Hospital: %s
                
                HARD CALCULATED RISK FACTORS (Do NOT recalculate):
                - Fraud Score: %d (Out of 100)
                - Risk Level: %s
                - Detected Fraud Patterns:
                %s
                
                DOCUMENT INTELLIGENCE RESULTS:
                %s
                
                TASK:
                Return exactly this JSON structure (NO MARKDOWN or Code Blocks):
                {
                  "finalDecision": "<APPROVED | MANUAL_REVIEW | REJECTED>",
                  "explanation": "<2-3 exact sentences summarising the specific patterns and document issues identified above. Do not be generic. Write a highly professional, dense summary in plain English.>",
                  "recommendedAction": "<A specific action plan, e.g. Request original itemized bills, verify ID, etc.>"
                }
                
                RULES:
                1. finalDecision MUST strictly be one of: APPROVED, MANUAL_REVIEW, REJECTED.
                2. If the Fraud Score is >= 40, finalDecision SHOULD be MANUAL_REVIEW or REJECTED.
                3. explanation and recommendedAction MUST NOT be null.
                """.formatted(
                claim.getClaimNumber(),
                claim.getClaimReason(),
                claim.getClaimAmount(),
                claim.getHospitalName(),
                fraudScore,
                riskLevel,
                patternText.toString(),
                docInfo
        );
    }

    private String stripMarkdown(String response) {
        if (response == null) return "";
        if (response.startsWith("```json")) response = response.substring(7);
        else if (response.startsWith("```")) response = response.substring(3);
        if (response.endsWith("```")) response = response.substring(0, response.length() - 3);
        return response.trim();
    }
}
