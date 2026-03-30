package org.hartford.swasthraksha.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class GeminiService {

    @Autowired
    private GeminiApiService geminiApiService;

    /**
     * Calls Gemini API with the given prompt.
     * @param prompt The prompt to send to Gemini
     * @return Extracted text response from Gemini
     */
    public String generate(String prompt) {
        return geminiApiService.callGemini(prompt);
    }

    public String generateWithFile(String prompt, byte[] fileBytes, String mimeType) {
        return geminiApiService.callGeminiWithFile(prompt, fileBytes, mimeType);
    }
}
