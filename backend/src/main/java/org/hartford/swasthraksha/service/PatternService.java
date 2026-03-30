package org.hartford.swasthraksha.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.hartford.swasthraksha.dto.AbnormalFrequencySignal;
import org.hartford.swasthraksha.dto.PatternDetectionResult;
import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.repository.ClaimRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Layer 3: Pattern Detection
 * Detects three fraud patterns using database queries and Java logic:
 *  1) Diagnosis–Cost Mismatch (heuristic cost thresholds)
 *  2) Hospital Lock-in        (repeated same-hospital claims)
 *  3) Abnormal Claim Frequency (many unrelated diagnoses in 6 months — LLM-assisted)
 */
@Service
public class PatternService {

    private static final Logger log = LoggerFactory.getLogger(PatternService.class);

    // Diagnosis cost thresholds (INR) — approximate expected max for each condition keyword
    private static final Map<String, Double> DIAGNOSIS_COST_MAP = Map.ofEntries(
            Map.entry("appendix", 120_000.0),
            Map.entry("appendectomy", 120_000.0),
            Map.entry("fever", 30_000.0),
            Map.entry("fracture", 80_000.0),
            Map.entry("cataract", 50_000.0),
            Map.entry("bypass", 600_000.0),
            Map.entry("cardiac", 500_000.0),
            Map.entry("dengue", 40_000.0),
            Map.entry("malaria", 30_000.0),
            Map.entry("diabetes", 50_000.0),
            Map.entry("kidney", 200_000.0),
            Map.entry("dialysis", 150_000.0),
            Map.entry("cancer", 800_000.0),
            Map.entry("delivery", 80_000.0),
            Map.entry("maternity", 100_000.0)
    );

    private static final int HOSPITAL_LOCK_IN_THRESHOLD = 3;
    private static final int FREQUENCY_MIN_CLAIMS        = 3;
    private static final int FREQUENCY_DISTINCT_THRESHOLD = 3;
    private static final int FREQUENCY_WINDOW_MONTHS    = 6;

    @Autowired private ClaimRepository claimRepository;
    @Autowired private GeminiService geminiService;
    @Autowired private ObjectMapper objectMapper;

    // ──────────────────────────────────────────────
    // Public orchestration entry point
    // ──────────────────────────────────────────────

    public PatternDetectionResult detect(Claim claim) {
        log.info("[PatternService] Starting pattern detection for claim={}, user={}, hospital={}",
                claim.getClaimNumber(),
                claim.getClaimant() != null ? claim.getClaimant().getId() : "?",
                claim.getHospitalName());

        PatternDetectionResult result = new PatternDetectionResult();

        detectDiagnosisCostMismatch(claim, result);
        detectHospitalLockIn(claim, result);
        detectAbnormalFrequency(claim, result);

        log.info("[PatternService] Detection complete for claim={}: signals={}",
                claim.getClaimNumber(), result.getSignals());
        return result;
    }

    // ──────────────────────────────────────────────
    // Pattern 1: Diagnosis–Cost Mismatch
    // ──────────────────────────────────────────────

    private void detectDiagnosisCostMismatch(Claim claim, PatternDetectionResult result) {
        if (claim.getClaimReason() == null || claim.getClaimAmount() == null) return;

        String reason = claim.getClaimReason().toLowerCase();
        for (Map.Entry<String, Double> entry : DIAGNOSIS_COST_MAP.entrySet()) {
            if (reason.contains(entry.getKey())) {
                double expectedMax = entry.getValue();
                boolean mismatch = claim.getClaimAmount() > expectedMax * 1.5; // 50% over expected max → flag
                result.setDiagnosisCostMismatch(mismatch);
                if (mismatch) {
                    log.warn("[PatternService] Diagnosis-cost mismatch for claim={}: amount=₹{}, expected max=₹{} for '{}'",
                            claim.getClaimNumber(), claim.getClaimAmount(), expectedMax, entry.getKey());
                }
                return; // first matching keyword wins
            }
        }
    }

    // ──────────────────────────────────────────────
    // Pattern 2: Hospital Lock-in
    // ──────────────────────────────────────────────

    private void detectHospitalLockIn(Claim claim, PatternDetectionResult result) {
        if (claim.getClaimant() == null || claim.getHospitalName() == null) return;

        long count = claimRepository.countClaimsByHospitalAndUser(
                claim.getClaimant().getId(), claim.getHospitalName());

        result.setClaimsAtSameHospital(count);
        boolean lockIn = count >= HOSPITAL_LOCK_IN_THRESHOLD;
        result.setHospitalLockIn(lockIn);

        log.info("[PatternService] Hospital lock-in check for claim={}: count={} at '{}', flagged={}",
                claim.getClaimNumber(), count, claim.getHospitalName(), lockIn);
    }

    // ──────────────────────────────────────────────
    // Pattern 3: Abnormal Claim Frequency (LLM-assisted)
    // ──────────────────────────────────────────────

    private void detectAbnormalFrequency(Claim claim, PatternDetectionResult result) {
        if (claim.getClaimant() == null) return;

        LocalDateTime since = LocalDateTime.now().minusMonths(FREQUENCY_WINDOW_MONTHS);
        List<Claim> recentClaims = claimRepository.findClaimsByUserSince(claim.getClaimant().getId(), since);

        // Exclude the current claim itself (not yet persisted or just persisted)
        recentClaims = recentClaims.stream()
                .filter(c -> !c.getId().equals(claim.getId()))
                .collect(Collectors.toList());

        int claimCount = recentClaims.size() + 1; // include current

        log.info("[PatternService] Frequency check for claim={}: {} recent claims in last {} months",
                claim.getClaimNumber(), recentClaims.size(), FREQUENCY_WINDOW_MONTHS);

        if (claimCount < FREQUENCY_MIN_CLAIMS) {
            result.setAbnormalFrequency(AbnormalFrequencySignal.notDetected());
            return;
        }

        // Gather all diagnoses (past + current)
        List<String> allConditions = new ArrayList<>();
        for (Claim c : recentClaims) {
            if (c.getClaimReason() != null) allConditions.add(c.getClaimReason().trim());
        }
        allConditions.add(claim.getClaimReason() != null ? claim.getClaimReason().trim() : "Unknown");

        // Ask Gemini to determine which are medically distinct / unrelated
        AbnormalFrequencySignal signal = evaluateConditionDiversityWithLLM(allConditions, claimCount);
        result.setAbnormalFrequency(signal);

        log.info("[PatternService] Frequency signal for claim={}: detected={}, distinctConditions={}, risk={}",
                claim.getClaimNumber(), signal.isDetected(), signal.getDistinctConditions(), signal.getRisk());
    }

    /**
     * Uses Gemini API to determine if the list of conditions represents
     * medically unrelated/distinct diagnoses vs. follow-up or related conditions.
     */
    private AbnormalFrequencySignal evaluateConditionDiversityWithLLM(
            List<String> conditions, int totalClaimCount) {

        String conditionList = conditions.stream()
                .map(c -> "  - " + c)
                .collect(Collectors.joining("\n"));

        String prompt = """
                You are a medical claim fraud detection assistant.
                A user has filed %d claims in the last 6 months with the following diagnoses:

                %s

                Task:
                Analyze whether these conditions are medically distinct and unrelated,
                OR if they are logical follow-ups / progressions of the same underlying condition.

                Rules:
                - Do NOT flag surgery + post-op follow-up as distinct.
                - Do NOT flag related complications as distinct (e.g., diabetes + diabetic neuropathy).
                - DO flag conditions from completely different organ systems or unrelated diseases.

                Return ONLY a valid JSON object. No markdown. No explanation text.

                OUTPUT FORMAT:
                {
                  "distinct_conditions": <integer count of truly unrelated diagnoses>,
                  "conditions_assessed": [<list of condition strings, merged if related>],
                  "assessment": "<brief one-line justification>",
                  "risk": "<LOW | MEDIUM | HIGH>"
                }

                Risk guidelines:
                - HIGH: >= 3 truly distinct/unrelated conditions
                - MEDIUM: 2 distinct conditions with suspicious pattern
                - LOW: conditions appear related or only 1-2 claims
                """.formatted(totalClaimCount, conditionList);

        AbnormalFrequencySignal signal = new AbnormalFrequencySignal();
        signal.setClaimsCount(totalClaimCount);
        signal.setConditions(conditions);

        try {
            String response = geminiService.generate(prompt);
            response = stripMarkdown(response);
            log.info("[PatternService] LLM frequency diversity response: {}", response);

            var node = objectMapper.readTree(response);
            int distinct = node.path("distinct_conditions").asInt(0);
            String risk   = node.path("risk").asText("LOW");

            signal.setDistinctConditions(distinct);
            signal.setRisk(risk);
            signal.setDetected(distinct >= FREQUENCY_DISTINCT_THRESHOLD);

        } catch (Exception e) {
            log.warn("[PatternService] LLM assessment failed; falling back to count-based heuristic: {}", e.getMessage());
            // Fallback: treat unique strings as distinct
            long distinct = conditions.stream().map(String::toLowerCase).distinct().count();
            signal.setDistinctConditions((int) distinct);
            signal.setDetected(distinct >= FREQUENCY_DISTINCT_THRESHOLD);
            signal.setRisk(distinct >= FREQUENCY_DISTINCT_THRESHOLD ? "HIGH" : "LOW");
        }

        return signal;
    }

    private String stripMarkdown(String response) {
        if (response == null) return "";
        if (response.startsWith("```json")) response = response.substring(7);
        else if (response.startsWith("```")) response = response.substring(3);
        if (response.endsWith("```")) response = response.substring(0, response.length() - 3);
        return response.trim();
    }
}
