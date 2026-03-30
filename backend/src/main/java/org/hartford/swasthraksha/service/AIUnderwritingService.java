package org.hartford.swasthraksha.service;

import org.hartford.swasthraksha.dto.ExtractedMedicalData;
import org.hartford.swasthraksha.dto.UnderwritingAiResult;
import org.hartford.swasthraksha.model.Application;
import org.hartford.swasthraksha.model.PolicyMember;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@Service
public class AIUnderwritingService {

    private static final Logger log = LoggerFactory.getLogger(AIUnderwritingService.class);

    private final GeminiApiService geminiApiService;
    private final ObjectMapper objectMapper;

    public AIUnderwritingService(GeminiApiService geminiApiService, ObjectMapper objectMapper) {
        this.geminiApiService = geminiApiService;
        this.objectMapper = objectMapper;
    }

    public ExtractedMedicalData extractMedicalData(MultipartFile file) {
        String prompt = """
                You are a medical document analyst for a health insurance company.
                Analyze the provided medical document (report, prescription, or health record)
                and extract the following structured information.
                
                Return your response ONLY as a valid JSON object with NO extra explanation,
                NO markdown, NO code blocks. Just raw JSON.
                
                Extract:
                {
                  "extractedAge": <integer or null if not found>,
                  "extractedSmoker": <true/false or null if not mentioned>,
                  "extractedDiseases": ["disease1", "disease2"] or [] if none found,
                  "extractedBmi": <double or null if not found>,
                  "rawExtractionSummary": "<one paragraph summarizing what was found in the document>"
                }
                
                Rules:
                - Only extract what is explicitly present in the document
                - Do NOT infer or assume values
                - If a field is not found, use null
                - For diseases, include: diabetes, hypertension, heart disease, asthma, cancer,
                  kidney disease, liver disease, or any chronic/pre-existing condition mentioned
                """;

        try {
            String jsonResponse = geminiApiService.callGeminiWithFile(prompt, file.getBytes(), file.getContentType());
            
            // Clean up possible markdown backticks from Gemini response
            if (jsonResponse.startsWith("```json")) {
                jsonResponse = jsonResponse.substring(7, jsonResponse.length() - 3).trim();
            } else if (jsonResponse.startsWith("```")) {
                jsonResponse = jsonResponse.substring(3, jsonResponse.length() - 3).trim();
            }
            
            return objectMapper.readValue(jsonResponse, ExtractedMedicalData.class);
        } catch (Exception e) {
            //System.out.print("Failed to extract medical data, returning graceful fallback. Error: {}", e.getMessage());
            System.out.println("Failed to extract medical data, returning graceful fallback. Error: " + e.getMessage());
            ExtractedMedicalData fallback = new ExtractedMedicalData();
            fallback.setRawExtractionSummary("Could not parse document");
            return fallback;
        }
    }

    public UnderwritingAiResult analyzeApplication(Application application, ExtractedMedicalData extracted) {
        PolicyMember primaryMember = null;
        if (application.getMembers() != null && !application.getMembers().isEmpty()) {
            primaryMember = application.getMembers().get(0);
        }

        String age = primaryMember != null && primaryMember.getAge() != null ? String.valueOf(primaryMember.getAge()) : "Unknown";
        String smoker = primaryMember != null && primaryMember.getSmoker() != null ? String.valueOf(primaryMember.getSmoker()) : "Unknown";
        String preExistingDiseases = primaryMember != null && primaryMember.getExistingDiseases() != null ? String.join(", ", primaryMember.getExistingDiseases()) : "None";
        String bmi = primaryMember != null && primaryMember.getBmi() != null ? String.valueOf(primaryMember.getBmi()) : "Unknown";

        String prompt = String.format("""
                You are an AI underwriting assistant for a health insurance company.
                Your role is to ASSIST the underwriter — NOT to make final decisions.
                
                APPLICANT SUBMITTED DATA:
                - Age: %s
                - Smoker: %s
                - Pre-existing Diseases: %s
                - BMI: %s
                
                AI-EXTRACTED DATA FROM MEDICAL DOCUMENT:
                - Extracted Age: %s
                - Extracted Smoker: %s
                - Extracted Diseases: %s
                - Extracted BMI: %s
                - Document Summary: %s
                
                TASK:
                1. Compare submitted data with extracted data
                2. Identify any mismatches or red flags
                3. Assess overall risk based on age, BMI, smoking status, and diseases
                4. Provide a recommendation for the underwriter
                
                RISK GUIDELINES (use as reference):
                - Age > 60 → elevated risk
                - BMI > 35 → elevated risk
                - Smoker = true → elevated risk
                - Serious diseases (cancer, heart disease, kidney disease) → high risk
                - Any data mismatch → flag for review
                
                Return ONLY a valid JSON object (no markdown, no explanation outside JSON):
                {
                  "aiFlagged": <true if any mismatch or high risk, false otherwise>,
                  "systemRecommendation": "<APPROVE if low risk and no mismatch, REJECT if very high risk, REVIEW otherwise>",
                  "aiRemarks": "<2-4 sentences explaining your findings, mismatches found, and reasoning for recommendation. Written for the underwriter to read.>"
                }
                """,
                age,
                smoker,
                preExistingDiseases,
                bmi,
                extracted.getExtractedAge(),
                extracted.getExtractedSmoker(),
                extracted.getExtractedDiseases(),
                extracted.getExtractedBmi(),
                extracted.getRawExtractionSummary()
        );

        try {
            String jsonResponse = geminiApiService.callGemini(prompt);
            
            // Clean up possible markdown backticks from Gemini response
            if (jsonResponse.startsWith("```json")) {
                jsonResponse = jsonResponse.substring(7, jsonResponse.length() - 3).trim();
            } else if (jsonResponse.startsWith("```")) {
                jsonResponse = jsonResponse.substring(3, jsonResponse.length() - 3).trim();
            }
            
            return objectMapper.readValue(jsonResponse, UnderwritingAiResult.class);
        } catch (Exception e) {
            log.warn("Failed to analyze application with AI. Error: {}", e.getMessage());
            UnderwritingAiResult fallback = new UnderwritingAiResult();
            fallback.setAiFlagged(true);
            fallback.setSystemRecommendation("REVIEW");
            fallback.setAiRemarks("AI analysis unavailable. Manual review required.");
            return fallback;
        }
    }
}
