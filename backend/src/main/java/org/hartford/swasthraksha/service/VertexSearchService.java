package org.hartford.swasthraksha.service;

import com.google.cloud.discoveryengine.v1.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class VertexSearchService {

    private static final Logger log = LoggerFactory.getLogger(VertexSearchService.class);

    @Value("${vertex.project.id:dummy-project-id}")
    private String projectId;

    @Value("${vertex.location:global}")
    private String location;

    @Value("${vertex.datastore.id:dummy-datastore-id}")
    private String datastoreId;

    @Autowired
    private SearchServiceClient searchServiceClient;

    /**
     * Runs 3 targeted searches against the knowledge base:
     * 1. Policy definition by code/name
     * 2. Fraud detection rules
     * 3. Relevant claim example
     * Combines results so Gemini always gets policy + rules + example context.
     */
    public String search(String policyType, String claimReason) {

        String effectivePolicyType = (policyType != null && !policyType.isBlank())
                ? policyType : "health insurance";
        String effectiveClaimReason = (claimReason != null && !claimReason.isBlank())
                ? claimReason : "general claim";

        // ✅ 3 targeted queries — each aimed at a specific KB file/chunk type
        String[] queries = {
                // Targets 1_policy_definitions.txt — pulls ACTIVE status, coverage limits
                String.format("POLICY_CODE %s STATUS ACTIVE maximum coverage claim eligible", effectivePolicyType),

                // Targets 2_fraud_detection_rules.txt — pulls fraud rules
                "EARLY_HIGH_VALUE_CLAIM EXCEEDS_COVERAGE INACTIVE_POLICY_USAGE fraud risk HIGH MEDIUM",

                // Targets 4_claim_examples.txt — pulls a relevant example scenario
                String.format("EXAMPLE claim %s APPROVED REJECTED MANUAL_REVIEW fraud risk", effectiveClaimReason)
        };

        StringBuilder combinedText = new StringBuilder();

        for (String query : queries) {
            log.info("[VertexSearch] Running query: {}", query);
            String result = runSingleSearch(query);
            if (result != null && !result.isBlank()) {
                combinedText.append(result).append("\n---\n");
            }
        }

        if (combinedText.length() == 0) {
            log.warn("[VertexSearch] All 3 queries returned no content. " +
                    "Check data store indexing status in GCP console.");
            return "Insufficient policy data";
        }

        log.info("[VertexSearch] Combined extracted content (first 400 chars): {}",
                combinedText.length() > 400
                        ? combinedText.substring(0, 400) + "..."
                        : combinedText);

        return combinedText.toString();
    }

    /**
     * Generic policy search used by conversational recommendation flow.
     */
    public String searchPolicies(String query) {
        String effectiveQuery = (query != null && !query.isBlank())
                ? query
                : "health insurance policy recommendations";

        log.info("[VertexSearch] Running policy recommendation query: {}", effectiveQuery);
        String result = runSingleSearch(effectiveQuery);

        if (result == null || result.isBlank()) {
            log.warn("[VertexSearch] No context returned for policy recommendation query.");
            return "";
        }
        return result;
    }

    /**
     * Executes a single Vertex AI Search query and returns extracted text.
     */
    private String runSingleSearch(String query) {
        try {
            ServingConfigName servingConfigName = ServingConfigName.ofProjectLocationDataStoreServingConfigName(
                    projectId, location, datastoreId, "default_search");

            SearchRequest.ContentSearchSpec contentSearchSpec = SearchRequest.ContentSearchSpec.newBuilder()
                    .setExtractiveContentSpec(
                            SearchRequest.ContentSearchSpec.ExtractiveContentSpec.newBuilder()
                                    .setMaxExtractiveAnswerCount(2)
                                    .setMaxExtractiveSegmentCount(2)
                                    .build()
                    )
                    .setSnippetSpec(
                            SearchRequest.ContentSearchSpec.SnippetSpec.newBuilder()
                                    .setReturnSnippet(true)
                                    .build()
                    )
                    .build();

            SearchRequest request = SearchRequest.newBuilder()
                    .setServingConfig(servingConfigName.toString())
                    .setQuery(query)
                    .setPageSize(3)
                    .setContentSearchSpec(contentSearchSpec)
                    .build();

            SearchServiceClient.SearchPagedResponse response = searchServiceClient.search(request);

            StringBuilder extractedText = new StringBuilder();

            for (SearchResponse.SearchResult result : response.iterateAll()) {
                try {
                    com.google.protobuf.Struct derivedData = result.getDocument().getDerivedStructData();

                    // 1. extractive_answers — highest quality
                    com.google.protobuf.Value answers = derivedData.getFieldsMap().get("extractive_answers");
                    if (answers != null && answers.hasListValue()) {
                        for (com.google.protobuf.Value ans : answers.getListValue().getValuesList()) {
                            String content = ans.getStructValue().getFieldsMap()
                                    .getOrDefault("content", com.google.protobuf.Value.getDefaultInstance())
                                    .getStringValue();
                            if (content != null && !content.isBlank()) {
                                extractedText.append(content).append("\n");
                            }
                        }
                        if (extractedText.length() > 0) continue;
                    }

                    // 2. extractive_segments
                    com.google.protobuf.Value segments = derivedData.getFieldsMap().get("extractive_segments");
                    if (segments != null && segments.hasListValue()) {
                        for (com.google.protobuf.Value seg : segments.getListValue().getValuesList()) {
                            String content = seg.getStructValue().getFieldsMap()
                                    .getOrDefault("content", com.google.protobuf.Value.getDefaultInstance())
                                    .getStringValue();
                            if (content != null && !content.isBlank()) {
                                extractedText.append(content).append("\n");
                            }
                        }
                        if (extractedText.length() > 0) continue;
                    }

                    // 3. extractive_snippets
                    com.google.protobuf.Value snippets = derivedData.getFieldsMap().get("extractive_snippets");
                    if (snippets != null && snippets.hasListValue()) {
                        for (com.google.protobuf.Value snip : snippets.getListValue().getValuesList()) {
                            String content = snip.getStructValue().getFieldsMap()
                                    .getOrDefault("content", com.google.protobuf.Value.getDefaultInstance())
                                    .getStringValue();
                            if (content != null && !content.isBlank()) {
                                extractedText.append(content).append("\n");
                            }
                        }
                        if (extractedText.length() > 0) continue;
                    }

                    // 4. Debug: log what Vertex IS returning so we can diagnose further
                    log.warn("[VertexSearch] No extractive content in result. Available keys: {}",
                            derivedData.getFieldsMap().keySet());

                } catch (Exception ex) {
                    log.warn("[VertexSearch] Failed to parse result for query '{}': {}", query, ex.getMessage());
                }
            }

            return extractedText.toString();

        } catch (Exception e) {
            log.error("[VertexSearch] Search failed for query '{}': {}", query, e.getMessage());
            return null;
        }
    }
}