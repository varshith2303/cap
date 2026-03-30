package org.hartford.swasthraksha.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hartford.swasthraksha.dto.DetectedPattern;
import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.repository.ClaimRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class FraudPatternDetectionService {

    private static final Logger log = LoggerFactory.getLogger(FraudPatternDetectionService.class);

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ObjectMapper objectMapper;

    // Pattern 1 Benchmarks
    private static final Map<String, long[]> DIAGNOSIS_COST_MAP = Map.ofEntries(
            Map.entry("fracture", new long[]{30000, 150000}),
            Map.entry("fever", new long[]{3000, 25000}),
            Map.entry("appendectomy", new long[]{60000, 180000}),
            Map.entry("cardiac", new long[]{150000, 700000}),
            Map.entry("kidney stone", new long[]{50000, 200000}),
            Map.entry("typhoid", new long[]{10000, 40000}),
            Map.entry("dengue", new long[]{15000, 60000}),
            Map.entry("cataract", new long[]{20000, 80000}),
            Map.entry("bypass", new long[]{300000, 800000}),
            Map.entry("maternity", new long[]{30000, 150000})
    );

    // ─────────────────────────────────────────
    // PATTERN 1: Diagnosis-Cost Mismatch
    // ─────────────────────────────────────────
    public DetectedPattern detectDiagnosisCostMismatch(BigDecimal amount, String reason) {
        if (amount == null || reason == null || reason.isBlank()) {
            return new DetectedPattern("DIAGNOSIS_COST_MISMATCH", "LOW", "Missing amount or diagnosis reason.", 0, false);
        }

        String lowerReason = reason.toLowerCase();
        for (Map.Entry<String, long[]> entry : DIAGNOSIS_COST_MAP.entrySet()) {
            if (lowerReason.contains(entry.getKey())) {
                long minCost = entry.getValue()[0];
                long maxCost = entry.getValue()[1];
                double claimedAmt = amount.doubleValue();

                if (claimedAmt > maxCost) {
                    int risk = claimedAmt > (2 * maxCost) ? 40 : 25;
                    double percentAbove = ((claimedAmt - maxCost) / maxCost) * 100;
                    String detail = String.format("Claimed ₹%,d for %s. Expected range is ₹%,d–₹%,d. Amount is %.0f%% above maximum expected cost.",
                            amount.longValue(), lowerReason, minCost, maxCost, percentAbove);
                    return new DetectedPattern("DIAGNOSIS_COST_MISMATCH", "HIGH", detail, risk, true);
                } else {
                    return new DetectedPattern("DIAGNOSIS_COST_MISMATCH", "LOW", "Claim amount is within the expected benchmark range.", 0, false);
                }
            }
        }
        return new DetectedPattern("DIAGNOSIS_COST_MISMATCH", "LOW", "No strict benchmark found for this diagnosis. Standard review applies.", 0, false);
    }

    // ─────────────────────────────────────────
    // PATTERN 2: Hospital Collusion
    // ─────────────────────────────────────────
    public DetectedPattern detectHospitalCollusion(Long userId, String hospitalName, int unrelatedConditionCount) {
        if (userId == null || hospitalName == null || hospitalName.isBlank()) {
            return new DetectedPattern("HOSPITAL_COLLUSION_SUSPECTED", "LOW", "Missing user ID or hospital name.", 0, false);
        }

        List<Claim> userClaims = claimRepository.findByClaimant_Id(userId);
        if (userClaims == null || userClaims.isEmpty()) {
            return new DetectedPattern("HOSPITAL_COLLUSION_SUSPECTED", "LOW", "No past claims for this user.", 0, false);
        }

        List<Claim> sameHospitalClaims = userClaims.stream()
                .filter(c -> c.getHospitalName() != null && c.getHospitalName().equalsIgnoreCase(hospitalName.trim()))
                .collect(Collectors.toList());

        long sameHospitalCount = sameHospitalClaims.size();

        double avgAmount = 0.0;
        if (sameHospitalCount > 0) {
            avgAmount = sameHospitalClaims.stream()
                    .filter(c -> c.getClaimAmount() != null)
                    .mapToDouble(Claim::getClaimAmount)
                    .average()
                    .orElse(0.0);
        }

        if (sameHospitalCount > 3 && avgAmount > 75000 && unrelatedConditionCount >= 3) {
            List<String> conditions = sameHospitalClaims.stream()
                    .map(Claim::getClaimReason)
                    .filter(r -> r != null && !r.isBlank())
                    .distinct()
                    .collect(Collectors.toList());
            
            String conditionsStr = String.join(", ", conditions);

            String detail = String.format("%d out of %d lifetime claims from %s across %d unrelated conditions (%s) with average claim amount of $%,.0f. Pattern suggests possible claimant and hospital collusion.",
                    sameHospitalCount, userClaims.size(), hospitalName, unrelatedConditionCount, conditionsStr, avgAmount);
            return new DetectedPattern("HOSPITAL_COLLUSION_SUSPECTED", "HIGH", detail, 35, true);
        }

        return new DetectedPattern("HOSPITAL_COLLUSION_SUSPECTED", "LOW", "No hospital collusion pattern detected. Repeated hospital visits appear legitimate — same condition or low claim amounts.", 0, false);
    }

    // ─────────────────────────────────────────
    // PATTERN 3: Abnormal Claim Frequency
    // ─────────────────────────────────────────
    public DetectedPattern detectAbnormalFrequency(Long userId, List<Claim> recentClaims) {
        // STEP 1 — Java pre-check
        LocalDateTime sixMonthsAgo = LocalDateTime.now().minusMonths(6);
        
        List<Claim> claimsIn6Months = recentClaims.stream()
                .filter(c -> c.getCreatedAt() != null && c.getCreatedAt().isAfter(sixMonthsAgo))
                .collect(Collectors.toList());

        if (claimsIn6Months.size() < 3) {
            DetectedPattern dp = new DetectedPattern("HIGH_FREQUENCY_UNRELATED_CONDITIONS", "LOW", "Total claims in last 6 months is less than 3.", 0, false);
            dp.setMetadataCount(0);
            return dp;
        }

        List<String> conditions = claimsIn6Months.stream()
                .map(Claim::getClaimReason)
                .filter(r -> r != null && !r.isBlank())
                .distinct()
                .collect(Collectors.toList());

        // STEP 2 — Gemini API call
        String conditionList = String.join(", ", conditions);
        String prompt = """
                You are a medical expert. 
                A health insurance claimant has filed claims for these conditions 
                within 6 months: %s.
                
                Determine if these are medically related (e.g. logical progressions, 
                follow-up treatments, complications of same illness) or completely 
                unrelated independent conditions.
                
                Return ONLY valid JSON, no markdown:
                {
                  "unrelatedCount": <number of conditions that are unrelated to each other>,
                  "assessment": "RELATED" or "UNRELATED" or "MIXED",
                  "reasoning": "one sentence explanation"
                }
                """.formatted(conditionList);

        try {
            String response = geminiService.generate(prompt);
            response = stripMarkdown(response);
            
            JsonNode node = objectMapper.readTree(response);
            int unrelatedCount = node.path("unrelatedCount").asInt(0);
            String assessment = node.path("assessment").asText("").toUpperCase();
            String reasoning = node.path("reasoning").asText("No reasoning provided");

            DetectedPattern dp;
            if (unrelatedCount >= 3 && (assessment.contains("UNRELATED") || assessment.contains("MIXED"))) {
                String detail = String.format("%d claims in 6 months across %d unrelated conditions: [%s]. Assessment: %s",
                        claimsIn6Months.size(), unrelatedCount, conditionList, reasoning);
                dp = new DetectedPattern("HIGH_FREQUENCY_UNRELATED_CONDITIONS", "HIGH", detail, 35, true);
            } else {
                dp = new DetectedPattern("HIGH_FREQUENCY_UNRELATED_CONDITIONS", "LOW", "Conditions evaluated as related or insufficient unrelated count. " + reasoning, 0, false);
            }
            dp.setMetadataCount(unrelatedCount);
            return dp;

        } catch (Exception e) {
            log.error("Failed to parse Gemini frequency evaluation: {}", e.getMessage());
            DetectedPattern dp = new DetectedPattern("HIGH_FREQUENCY_UNRELATED_CONDITIONS", "LOW", "AI frequency check failed. Fallback to LOW risk.", 0, false);
            dp.setMetadataCount(0);
            return dp;
        }
    }

    private String stripMarkdown(String response) {
        if (response == null) return "";
        if (response.startsWith("```json")) response = response.substring(7);
        else if (response.startsWith("```")) response = response.substring(3);
        if (response.endsWith("```")) response = response.substring(0, response.length() - 3);
        return response.trim();
    }
}
