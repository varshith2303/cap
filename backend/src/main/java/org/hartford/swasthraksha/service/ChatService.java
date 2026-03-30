package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.dto.ChatResponse;
import org.hartford.swasthraksha.dto.ChatSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.hartford.swasthraksha.model.Claim;
import org.hartford.swasthraksha.model.Payment;
import org.hartford.swasthraksha.model.PaymentStatus;
import org.hartford.swasthraksha.model.PaymentType;
import org.hartford.swasthraksha.repository.ClaimRepository;
import org.hartford.swasthraksha.repository.PaymentRepository;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private static final Pattern AGE_PATTERN = Pattern.compile("\\b(?:age\\s*(?:is|:)?\\s*)?(1[01][0-9]|120|[1-9][0-9]?)\\b");
    private static final Pattern BUDGET_PATTERN = Pattern.compile("(?:₹|rs\\.?|inr)?\\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+(?:\\.[0-9]+)?)\\s*(k|thousand|lakh)?", Pattern.CASE_INSENSITIVE);

    @Autowired
    private VertexSearchService vertexSearchService;

    @Autowired
    private LLMService llmService;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    private final Map<Long, ChatSession> userSessions = new ConcurrentHashMap<>();

    public ChatResponse processMessage(String message, Long userId) {
        String intent = detectIntent(message);

        // If they are in an active policy session and the message isn't an explicit command to switch to claim/payment
        if (userSessions.containsKey(userId) && (!intent.equals("CLAIM") && !intent.equals("PAYMENT"))) {
            intent = "POLICY";
        }

        if ("POLICY".equals(intent)) {
            ChatSession session = userSessions.computeIfAbsent(userId, k -> new ChatSession());
            ChatResponse res = handlePolicyConversation(session, message);

            // If the recommendation has been generated (all fields are present), clear the session
            if (session.getAge() != null &&
                (session.getDisease() != null && !session.getDisease().isBlank()) &&
                (session.getCoverageType() != null && !session.getCoverageType().isBlank()) &&
                session.getBudget() != null) {
                userSessions.remove(userId);
            }
            return res;

        } else if ("CLAIM".equals(intent)) {
            userSessions.remove(userId); // cancel ongoing policy flow
            return handleClaimQuery(userId);

        } else if ("PAYMENT".equals(intent)) {
            userSessions.remove(userId); // cancel ongoing policy flow
            return handlePaymentQuery(userId);
        }

        // Default response if unknown
        return reply("I can help you with Policy Recommendations, Claim Status, or Payment Queries. What would you like to know?");
    }

    public String detectIntent(String message) {
        if (message == null || message.isBlank()) {
            return "UNKNOWN";
        }
        String lowerMessage = message.toLowerCase(Locale.ROOT);

        // Check for PAYMENT first to prevent "payment status" from triggering CLAIM
        if (lowerMessage.contains("payment") || lowerMessage.contains("premium") || lowerMessage.contains("payout") || lowerMessage.contains("paid")) {
            return "PAYMENT";
        }

        if (lowerMessage.contains("claim") || lowerMessage.contains("rejected") || lowerMessage.contains("approved") || lowerMessage.contains("status")) {
            return "CLAIM";
        }

        if (lowerMessage.contains("policy") || lowerMessage.contains("insurance") || lowerMessage.contains("plan")) {
            return "POLICY";
        }

        return "UNKNOWN";
    }

    public ChatResponse handleClaimQuery(Long userId) {
        Claim claim = claimRepository.findFirstByClaimant_IdOrderByCreatedAtDesc(userId);

        if (claim == null) {
            return reply("You do not have any claims currently on record.");
        }

        switch (claim.getStatus()) {
            case REJECTED:
                String reason = claim.getRejectionReason() != null ? claim.getRejectionReason() : "Unspecified reasons";
                return reply("Your claim was rejected because: " + reason);
            case APPROVED:
                Double amount = claim.getApprovedAmount() != null ? claim.getApprovedAmount() : 0.0;
                return reply(String.format("Your claim is approved for ₹%.2f and will be processed for payment.", amount));
            case PENDING:
            default:
                return reply("Your claim is currently under review.");
        }
    }

    public ChatResponse handlePaymentQuery(Long userId) {
        List<Payment> payments = paymentRepository.findByUser_Id(userId);

        if (payments == null || payments.isEmpty()) {
            return reply("You have not made or received any payments yet.");
        }

        double totalPremiumPaid = 0.0;
        double totalClaimPayoutReceived = 0.0;
        double pendingPayoutAmount = 0.0;

        for (Payment p : payments) {
            if (p.getPaymentType() == PaymentType.PREMIUM_PAYMENT && p.getStatus() == PaymentStatus.SUCCESS) {
                totalPremiumPaid += p.getAmount() != null ? p.getAmount() : 0.0;
            } else if (p.getPaymentType() == PaymentType.CLAIM_PAYOUT) {
                if (p.getStatus() == PaymentStatus.SUCCESS) {
                    totalClaimPayoutReceived += p.getAmount() != null ? p.getAmount() : 0.0;
                } else if (p.getStatus() == PaymentStatus.PENDING) {
                    pendingPayoutAmount += p.getAmount() != null ? p.getAmount() : 0.0;
                }
            }
        }

        if (pendingPayoutAmount > 0) {
            return reply(String.format("You have paid ₹%.2f in premiums, received ₹%.2f as claim payouts, and ₹%.2f is pending.",
                    totalPremiumPaid, totalClaimPayoutReceived, pendingPayoutAmount));
        } else {
            return reply(String.format("You have paid ₹%.2f in premiums, and received ₹%.2f as claim payouts.",
                    totalPremiumPaid, totalClaimPayoutReceived));
        }
    }

    public ChatResponse handlePolicyConversation(ChatSession session, String userMessage) {
        ChatSession safeSession = (session != null) ? session : new ChatSession();
        String normalizedMessage = normalize(userMessage);

        if (safeSession.getAge() == null) {
            extractAge(normalizedMessage).ifPresent(safeSession::setAge);
            if (safeSession.getAge() == null) {
                return reply("What is your age?");
            }
        }

        if (safeSession.getDisease() == null || safeSession.getDisease().isBlank()) {
            extractDisease(normalizedMessage).ifPresent(safeSession::setDisease);
            if (safeSession.getDisease() == null || safeSession.getDisease().isBlank()) {
                return reply("Do you have any pre-existing conditions?");
            }
        }

        if (safeSession.getCoverageType() == null || safeSession.getCoverageType().isBlank()) {
            extractCoverageType(normalizedMessage).ifPresent(safeSession::setCoverageType);
            if (safeSession.getCoverageType() == null || safeSession.getCoverageType().isBlank()) {
                return reply("Do you need individual or family coverage?");
            }
        }

        if (safeSession.getBudget() == null) {
            extractBudget(normalizedMessage).ifPresent(safeSession::setBudget);
            if (safeSession.getBudget() == null) {
                return reply("What is your budget?");
            }
        }

        return generatePolicyRecommendation(safeSession);
    }

    public ChatResponse generatePolicyRecommendation(ChatSession session) {
        if (session == null) {
            return reply("Please provide your age to recommend policies.");
        }

        String missingField = getMissingRequiredField(session);
        if (missingField != null) {
            return reply("Please provide your " + missingField + " to recommend policies.");
        }

        String userProfile = buildUserProfile(session);
        // Optimize the Vertex AI Search query to strictly match the underlying dataset fields
        String coverageTypeClean = session.getCoverageType() != null ? session.getCoverageType().toUpperCase(Locale.ROOT) : "";
        String diseaseQuery = (session.getDisease() == null || session.getDisease().equalsIgnoreCase("None")) 
                ? "no_waiting_period" : session.getDisease();
        
        String searchQuery = String.format("POLICY_TYPE: %s STATUS: ACTIVE Budget %s Disease %s", 
                coverageTypeClean,
                session.getBudget() != null ? session.getBudget().toString() : "",
                diseaseQuery);

        log.info("[ChatService] Fetching policy context with query: {}", searchQuery);
        String policyContext = vertexSearchService.searchPolicies(searchQuery);
        if (policyContext == null || policyContext.isBlank()) {
            log.warn("[ChatService] Vertex search returned empty policy context.");
            policyContext = "No policy context retrieved from search.";
        }

        String prompt = buildRecommendationPrompt(userProfile, policyContext);
        log.info("[ChatService] Sending recommendation prompt to LLM (length={})", prompt.length());

        String llmReply = llmService.generate(prompt);
        if (llmReply == null || llmReply.isBlank()) {
            log.warn("[ChatService] LLM returned an empty recommendation response.");
            llmReply = "Unable to generate policy recommendation right now. Please try again.";
        }

        return reply(llmReply);
    }

    private String getMissingRequiredField(ChatSession session) {
        if (session.getAge() == null) {
            return "age";
        }
        if (session.getCoverageType() == null || session.getCoverageType().isBlank()) {
            return "coverage type";
        }
        if (session.getBudget() == null) {
            return "budget";
        }
        return null;
    }

    private String buildUserProfile(ChatSession session) {
        String disease = (session.getDisease() == null || session.getDisease().isBlank())
                ? "None"
                : session.getDisease();

        return String.format(
                "Age: %d, Coverage: %s, Disease: %s, Budget: %.2f",
                session.getAge(),
                capitalize(session.getCoverageType()),
                disease,
                session.getBudget()
        );
    }

    private String buildRecommendationPrompt(String userProfile, String policyContext) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are an expert Health Insurance AI Assistant for Swasthraksha.\n")
                .append("CRITICAL RULE: You must ONLY use the exact policies provided in the 'Policy Context' below.\n")
                .append("DO NOT invent policy names. DO NOT use external knowledge. If the Policy Context is empty or contains no suitable policies, politely tell the user that no matching policies were found.\n\n")
                .append("User Profile:\n")
                .append(userProfile)
                .append("\n\nPolicy Context:\n")
                .append(policyContext)
                .append("\n\nTask:\n")
                .append("Based STRICTLY on the Policy Context above, recommend the best 1-2 policies that precisely match the user's coverage type and needs.\n\n")
                .append("FORMAT REQUIREMENTS:\n")
                .append("1. Keep it conversational, short, and very direct.\n")
                .append("2. DO NOT use Markdown formatting (do NOT use **bold** or *italics* asterisks) — use plain text structure and newlines.\n")
                .append("3. For each recommended policy, provide a readable summary mentioning the Policy Name, why it fits the user, and key details like maximum coverage and approximate premium.\n")
                .append("4. If a policy has waiting periods or exclusions relevant to the user's disease, mention it clearly.\n")
                .append("5. DO NOT list or explain policies that you DO NOT recommend.\n")
                .append("6. DO NOT write bloated disclaimers at the end.");
        return prompt.toString();
    }

    private Optional<Integer> extractAge(String message) {
        if (message == null || message.isBlank()) {
            return Optional.empty();
        }
        Matcher matcher = AGE_PATTERN.matcher(message);
        if (!matcher.find()) {
            return Optional.empty();
        }

        try {
            int age = Integer.parseInt(matcher.group(1));
            if (age >= 1 && age <= 120) {
                return Optional.of(age);
            }
        } catch (NumberFormatException ignored) {
            log.debug("[ChatService] Failed to parse age from message");
        }
        return Optional.empty();
    }

    private Optional<String> extractDisease(String message) {
        if (message == null || message.isBlank()) {
            return Optional.empty();
        }

        String lower = message.toLowerCase(Locale.ROOT);
        if (containsNoDiseaseIntent(lower)) {
            return Optional.of("None");
        }

        String[] knownConditions = {
                "diabetes", "hypertension", "asthma", "heart disease", "thyroid", "cancer",
                "kidney disease", "arthritis", "bp", "high blood pressure"
        };
        for (String condition : knownConditions) {
            if (lower.contains(condition)) {
                return Optional.of(normalizeDisease(condition));
            }
        }

        Pattern trailingDetailPattern = Pattern.compile("(?:i have|have|with|condition is|disease is)\\s+([a-zA-Z ]{3,40})");
        Matcher matcher = trailingDetailPattern.matcher(lower);
        if (matcher.find()) {
            return Optional.of(capitalize(matcher.group(1).trim()));
        }

        return Optional.empty();
    }

    private Optional<String> extractCoverageType(String message) {
        if (message == null || message.isBlank()) {
            return Optional.empty();
        }

        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("family") || lower.contains("floater")) {
            return Optional.of("Family");
        }
        if (lower.contains("individual") || lower.contains("self") || lower.contains("single")) {
            return Optional.of("Individual");
        }
        return Optional.empty();
    }

    private Optional<Double> extractBudget(String message) {
        if (message == null || message.isBlank()) {
            return Optional.empty();
        }

        Matcher matcher = BUDGET_PATTERN.matcher(message.toLowerCase(Locale.ROOT));
        Double bestCandidate = null;
        while (matcher.find()) {
            try {
                String rawAmount = matcher.group(1).replace(",", "");
                double amount = Double.parseDouble(rawAmount);
                String multiplierToken = matcher.group(2);
                if (multiplierToken != null) {
                    String normalizedMultiplier = multiplierToken.toLowerCase(Locale.ROOT);
                    if ("k".equals(normalizedMultiplier) || "thousand".equals(normalizedMultiplier)) {
                        amount = amount * 1_000;
                    } else if ("lakh".equals(normalizedMultiplier)) {
                        amount = amount * 100_000;
                    }
                }

                if (amount >= 1000) {
                    bestCandidate = amount;
                }
            } catch (Exception ex) {
                log.debug("[ChatService] Failed to parse budget token: {}", ex.getMessage());
            }
        }

        return Optional.ofNullable(bestCandidate);
    }

    private boolean containsNoDiseaseIntent(String lowerMessage) {
        return lowerMessage.contains("no disease")
                || lowerMessage.contains("no pre-existing")
                || lowerMessage.contains("none")
                || lowerMessage.contains("healthy")
                || lowerMessage.contains("no condition");
    }

    private String normalizeDisease(String condition) {
        if ("bp".equalsIgnoreCase(condition) || "high blood pressure".equalsIgnoreCase(condition)) {
            return "Hypertension";
        }
        return capitalize(condition);
    }

    private String normalize(String message) {
        return message == null ? "" : message.trim();
    }

    private String capitalize(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        String trimmed = value.trim();
        return Character.toUpperCase(trimmed.charAt(0)) + trimmed.substring(1);
    }

    private ChatResponse reply(String text) {
        return new ChatResponse(text);
    }
}
