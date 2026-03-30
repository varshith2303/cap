package org.hartford.swasthraksha.dto;

import java.util.List;

public class ExtractedMedicalData {
    private Integer extractedAge;
    private Boolean extractedSmoker;
    private List<String> extractedDiseases;
    private Double extractedBmi;
    private String rawExtractionSummary;

    public ExtractedMedicalData() {}

    public Integer getExtractedAge() { return extractedAge; }
    public void setExtractedAge(Integer extractedAge) { this.extractedAge = extractedAge; }

    public Boolean getExtractedSmoker() { return extractedSmoker; }
    public void setExtractedSmoker(Boolean extractedSmoker) { this.extractedSmoker = extractedSmoker; }

    public List<String> getExtractedDiseases() { return extractedDiseases; }
    public void setExtractedDiseases(List<String> extractedDiseases) { this.extractedDiseases = extractedDiseases; }

    public Double getExtractedBmi() { return extractedBmi; }
    public void setExtractedBmi(Double extractedBmi) { this.extractedBmi = extractedBmi; }

    public String getRawExtractionSummary() { return rawExtractionSummary; }
    public void setRawExtractionSummary(String rawExtractionSummary) { this.rawExtractionSummary = rawExtractionSummary; }
}
