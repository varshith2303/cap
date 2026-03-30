package org.hartford.swasthraksha.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.hartford.swasthraksha.dto.ClaimAnalysisResponse;
import org.hartford.swasthraksha.dto.ClaimDocumentAnalysisResponse;
import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.model.Document;
import org.hartford.swasthraksha.repository.ClaimRepository;
import org.hartford.swasthraksha.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class ClaimAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(ClaimAnalysisService.class);

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private VertexSearchService vertexSearchService;

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DocumentRepository documentRepository;

    @Value("${file.upload-dir:uploads}")
    private String uploadDir;

    public ClaimAnalysisResponse analyze(Long claimId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new IllegalArgumentException("Claim not found: " + claimId));

        // ✅ FIX: Use DAYS instead of MONTHS — fraud rule EARLY_HIGH_VALUE_CLAIM uses 30-day window
        long policyAgeDays = 0;
        if (claim.getPolicy() != null && claim.getPolicy().getStartDate() != null) {
            policyAgeDays = ChronoUnit.DAYS.between(claim.getPolicy().getStartDate(), LocalDate.now());
        }

        // ✅ Extract policy code for direct rule matching in knowledge base
        String policyCode = null;
        String policyType = null;
        try {
            if (claim.getPolicy() != null
                    && claim.getPolicy().getApplication() != null
                    && claim.getPolicy().getApplication().getPolicy() != null) {
                policyType = claim.getPolicy().getApplication().getPolicy().getPolicyName();
                policyCode = claim.getPolicy().getApplication().getPolicy().getPolicyCode();
            }
        } catch (Exception ex) {
            log.warn("[ClaimAnalysis] Could not extract policy details from claim chain: {}", ex.getMessage());
            policyType = null;
            policyCode = "UNKNOWN";
        }

        log.info("[ClaimAnalysis] Searching Vertex AI — policyCode='{}', policyType='{}', claimReason='{}'",
                policyCode, policyType, claim.getClaimReason());

        String retrievedRules = vertexSearchService.search(policyType, claim.getClaimReason());

        if ("Insufficient policy data".equals(retrievedRules)) {
            log.warn("[ClaimAnalysis] Vertex AI returned insufficient data for claimId={}", claimId);
            ClaimAnalysisResponse fallback = new ClaimAnalysisResponse();
            fallback.setDecision("MANUAL_REVIEW");
            fallback.setReason("Insufficient policy data found in Vertex AI Search. Human review required.");
            return fallback;
        }

        // ✅ Fetch past claims by claimant (excluding current claim)
        List<Claim> claimantPastClaims = claimRepository.findByClaimant(claim.getClaimant());

        StringBuilder pastClaimsData = new StringBuilder();
        int pastClaimCount = 0;
        for (Claim pc : claimantPastClaims) {
            if (!pc.getId().equals(claim.getId())) {
                pastClaimsData.append("- Claim ID: ").append(pc.getClaimNumber())
                        .append(", Amount: ₹").append(pc.getClaimAmount())
                        .append(", Reason: ").append(pc.getClaimReason())
                        .append(", Status: ").append(pc.getStatus()).append("\n");
                pastClaimCount++;
                if (pastClaimCount >= 4) break;
            }
        }

        if (pastClaimCount == 0) {
            pastClaimsData.append("No past claims found for this claimant.");
        }

        // ✅ IMPROVED PROMPT: structured, rule-ordered, aligned with knowledge base chunk format
        String prompt = """
                You are an AI-powered Health Insurance Claim Underwriting Assistant for SwasthRaksha.

                Use ONLY the policy rules and fraud detection rules retrieved from the knowledge base below.
                Do NOT invent rules. Do NOT assume any coverage details not explicitly stated in the context.
                If data is insufficient to make a decision, return MANUAL_REVIEW with confidence=Low.

                OUTPUT: Return ONLY a valid JSON object. No markdown. No explanation. No extra text.

                OUTPUT FORMAT:
                {
                  "decision": "APPROVED or REJECTED or MANUAL_REVIEW",
                  "reason": "Clear justification referencing specific rule names from context",
                  "ruleApplied": "Exact rule name e.g. EARLY_HIGH_VALUE_CLAIM or EXCEEDS_COVERAGE or INACTIVE_POLICY_USAGE",
                  "confidence": "High or Medium or Low",
                  "fraudRisk": "High or Medium or Low"
                }

                EVALUATION ORDER — follow these steps strictly in sequence:

                STEP 1 — POLICY STATUS CHECK (HIGHEST PRIORITY):
                - Look up the policy code in the retrieved context.
                - If policy STATUS is INACTIVE → decision=REJECTED, fraudRisk=High, ruleApplied=INACTIVE_POLICY_USAGE. STOP. Do not evaluate further.

                STEP 2 — COVERAGE LIMIT CHECK:
                - If claim_amount > maximum_coverage for this policy → decision=REJECTED, fraudRisk=High, ruleApplied=EXCEEDS_COVERAGE. STOP.

                STEP 3 — EARLY HIGH-VALUE CLAIM CHECK:
                - If policy_age_days <= 30 AND claim_amount >= 200000 → fraudRisk=High, decision=MANUAL_REVIEW, ruleApplied=EARLY_HIGH_VALUE_CLAIM.

                STEP 4 — PAST CLAIMS FREQUENCY CHECK:
                - If past_claim_count >= 2 AND claim_amount is high relative to policy coverage → fraudRisk=Medium, decision=MANUAL_REVIEW, ruleApplied=MULTIPLE_HIGH_CLAIMS.
                - Also check for: repeated diagnoses, increasing amounts, previously rejected claims.

                STEP 5 — FINAL DECISION:
                - If no rules were violated → decision=APPROVED, fraudRisk=Low.
                - Always set confidence=High if rules clearly matched, Medium if borderline, Low if data was missing.

                IMPORTANT REMINDERS:
                - MANUAL_REVIEW is NOT the same as REJECTED. Use MANUAL_REVIEW only when uncertain or fraud is suspected but not confirmed.
                - Do NOT use base_percentage for claim decisions.
                - Waiting period is 0 days for all policies — do NOT reject based on waiting period.
                - Fraud detection is advisory. Always explain your reasoning in the reason field.

                CURRENT CLAIM DATA:
                - Policy Code: %s
                - Claim Amount (INR): ₹%s
                - Reason / Diagnosis: %s
                - Policy Age (days): %d
                - Past Claims Count (this claimant, excl. current): %d

                PAST CLAIMS HISTORY:
                %s

                RETRIEVED POLICY RULES FROM KNOWLEDGE BASE:
                %s
                """.formatted(
                policyCode != null ? policyCode : "UNKNOWN",
                claim.getClaimAmount(),
                claim.getClaimReason(),
                policyAgeDays,
                pastClaimCount,
                pastClaimsData.toString(),
                retrievedRules
        );

        log.info("[ClaimAnalysis] Sending prompt to Gemini for claimId={}, policyAgeDays={}, pastClaims={}",
                claimId, policyAgeDays, pastClaimCount);

        try {
            String aiResponse = geminiService.generate(prompt);
            aiResponse = stripMarkdown(aiResponse);
            log.info("[ClaimAnalysis] Gemini response for claimId={}: {}", claimId, aiResponse);
            return objectMapper.readValue(aiResponse, ClaimAnalysisResponse.class);
        } catch (Exception e) {
            log.error("[ClaimAnalysis] Gemini analysis failed for claimId={}: {}", claimId, e.getMessage());
            ClaimAnalysisResponse fallback = new ClaimAnalysisResponse();
            fallback.setDecision("MANUAL_REVIEW");
            fallback.setReason("Gemini API analysis failed. Manual review required. Error: " + e.getMessage());
            return fallback;
        }
    }

    public ClaimDocumentAnalysisResponse analyzeClaimDocuments(Long claimId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new IllegalArgumentException("Claim not found: " + claimId));

        List<Document> docs = documentRepository.findByClaim_IdOrderByUploadedDateDesc(claimId);

        if (docs.isEmpty()) {
            log.warn("[DocAnalysis] No documents found for claimId={}", claimId);
            ClaimDocumentAnalysisResponse noDoc = new ClaimDocumentAnalysisResponse();
            noDoc.setDocumentValid(false);
            noDoc.setConfidence("Low");
            noDoc.setSummary("No documents uploaded for this claim.");
            noDoc.setMismatchDetails("The claimant did not upload any supporting documents.");
            return noDoc;
        }

        // Pick the most recent document
        Document doc = docs.get(0);
        byte[] fileBytes;
        try {
            Path filePath = Paths.get(doc.getFilePath());
            fileBytes = Files.readAllBytes(filePath);
        } catch (IOException e) {
            log.error("[DocAnalysis] Failed to read document file for claimId={}: {}", claimId, e.getMessage());
            ClaimDocumentAnalysisResponse err = new ClaimDocumentAnalysisResponse();
            err.setDocumentValid(false);
            err.setConfidence("Low");
            err.setSummary("Could not read the uploaded document file.");
            err.setMismatchDetails(e.getMessage());
            return err;
        }

        String mimeType = doc.getFileType() != null ? doc.getFileType() : "application/pdf";

        // ✅ IMPROVED PROMPT: explicit tolerance rules, structured validation steps
        String prompt = """
                You are a medical insurance claim document auditor for SwasthRaksha.
                You will be given a medical document — this may be a hospital bill, discharge summary, or prescription.
                Your job is to cross-validate this document against the claim details submitted by the claimant.

                OUTPUT: Return ONLY a valid JSON object. No markdown. No explanation. No extra text.

                OUTPUT FORMAT:
                {
                  "documentValid": true or false,
                  "confidence": "High or Medium or Low",
                  "summary": "One sentence verdict on document validity",
                  "mismatchDetails": "List all discrepancies found, or 'None' if document is fully valid"
                }

                VALIDATION RULES — check each field:

                1. AMOUNT CHECK:
                   - Compare the bill/invoice total in the document against the claimed amount.
                   - Allow a tolerance of ±10%% (i.e. document amount can be within 10%% of claimed amount).
                   - If difference exceeds 10%%, mark as mismatch.

                2. HOSPITAL NAME CHECK:
                   - Compare hospital name on document vs submitted hospital name.
                   - Allow minor spelling differences (abbreviations, punctuation).
                   - Flag clear mismatches.

                3. DATE CHECK:
                   - Verify admission date and discharge date on document match submitted dates.
                   - Flag any date discrepancies.

                4. DIAGNOSIS / REASON CHECK:
                   - Verify the diagnosis or reason on the document matches the claimed reason.
                   - Medical synonyms are acceptable (e.g., "Cardiac Arrest" vs "Heart Attack").
                   - Flag clear mismatches.

                5. DOCUMENT VALIDITY:
                   - Set documentValid=true ONLY if ALL checks pass (or minor within-tolerance differences).
                   - Set documentValid=false if ANY critical field mismatches.
                   - Set confidence=Low if the document is unclear, blurry, or missing key fields.

                CLAIM DETAILS TO VALIDATE AGAINST:
                - Claimed Amount: ₹%s
                - Reason / Diagnosis: %s
                - Hospital Name: %s
                - Admission Date: %s
                - Discharge Date: %s
                """.formatted(
                claim.getClaimAmount(),
                claim.getClaimReason(),
                claim.getHospitalName(),
                claim.getAdmissionDate(),
                claim.getDischargeDate()
        );

        log.info("[DocAnalysis] Running Gemini Vision on document '{}' (type={}) for claimId={}",
                doc.getFileName(), mimeType, claimId);

        try {
            String aiResponse = geminiService.generateWithFile(prompt, fileBytes, mimeType);
            aiResponse = stripMarkdown(aiResponse);
            log.info("[DocAnalysis] Gemini Vision response for claimId={}: {}", claimId, aiResponse);
            return objectMapper.readValue(aiResponse, ClaimDocumentAnalysisResponse.class);
        } catch (Exception e) {
            log.error("[DocAnalysis] Gemini Vision failed for claimId={}: {}", claimId, e.getMessage());
            ClaimDocumentAnalysisResponse fallback = new ClaimDocumentAnalysisResponse();
            fallback.setDocumentValid(false);
            fallback.setConfidence("Low");
            fallback.setSummary("Document analysis failed. Manual review required.");
            fallback.setMismatchDetails("AI model could not process the document. Error: " + e.getMessage());
            return fallback;
        }
    }

    /**
     * Strips markdown code fences from Gemini responses.
     * Gemini sometimes wraps JSON in ```json ... ``` despite instructions.
     */
    private String stripMarkdown(String response) {
        if (response == null) return "";
        if (response.startsWith("```json")) response = response.substring(7);
        else if (response.startsWith("```")) response = response.substring(3);
        if (response.endsWith("```")) response = response.substring(0, response.length() - 3);
        return response.trim();
    }
}