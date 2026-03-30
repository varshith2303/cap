package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.exception.GeminiApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GeminiApiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiApiService.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.api.url}")
    private String apiUrl;

    public GeminiApiService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public String callGemini(String prompt) {
        log.info("Calling Gemini with prompt length: {}", prompt.length());
        try {
            String uri = UriComponentsBuilder.fromHttpUrl(apiUrl)
                    .queryParam("key", apiKey)
                    .toUriString();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("contents", List.of(
                    Map.of("parts", List.of(
                            Map.of("text", prompt)
                    ))
            ));

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);
            String response = restTemplate.postForObject(uri, request, String.class);

            JsonNode rootNode = objectMapper.readTree(response);
            String extractedText = rootNode.path("candidates").path(0)
                    .path("content").path("parts").path(0).path("text").asText();
            
            log.info("Gemini response snippet: {}", 
                extractedText.length() > 50 ? extractedText.substring(0, 50) + "..." : extractedText);
            return extractedText;

        } catch (Exception e) {
            log.error("Error calling Gemini API: {}", e.getMessage());
            throw new GeminiApiException("Failed to call Gemini API", e);
        }
    }

    public String callGeminiWithFile(String prompt, byte[] fileBytes, String mimeType) {
        log.info("Calling Gemini with file, prompt length: {}, mimeType: {}", prompt.length(), mimeType);
        try {
            String uri = UriComponentsBuilder.fromHttpUrl(apiUrl)
                    .queryParam("key", apiKey)
                    .toUriString();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            String base64EncodedFile = Base64.getEncoder().encodeToString(fileBytes);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("contents", List.of(
                    Map.of("parts", List.of(
                            Map.of("text", prompt),
                            Map.of("inline_data", Map.of(
                                    "mime_type", mimeType,
                                    "data", base64EncodedFile
                            ))
                    ))
            ));

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);
            String response = restTemplate.postForObject(uri, request, String.class);

            JsonNode rootNode = objectMapper.readTree(response);
            String extractedText = rootNode.path("candidates").path(0)
                    .path("content").path("parts").path(0).path("text").asText();

            log.info("Gemini response snippet: {}", 
                extractedText.length() > 50 ? extractedText.substring(0, 50) + "..." : extractedText);
            return extractedText;

        } catch (Exception e) {
            log.error("Error calling Gemini API with file: {}", e.getMessage());
            throw new GeminiApiException("Failed to call Gemini API with file", e);
        }
    }
}
