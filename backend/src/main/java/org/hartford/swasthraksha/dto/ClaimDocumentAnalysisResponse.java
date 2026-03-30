package org.hartford.swasthraksha.dto;

public class ClaimDocumentAnalysisResponse {

    private boolean documentValid;
    private String confidence;      // "High", "Medium", "Low"
    private String summary;         // Overall verdict summary
    private String mismatchDetails; // What mismatches were found, if any

    public boolean isDocumentValid() {
        return documentValid;
    }

    public void setDocumentValid(boolean documentValid) {
        this.documentValid = documentValid;
    }

    public String getConfidence() {
        return confidence;
    }

    public void setConfidence(String confidence) {
        this.confidence = confidence;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getMismatchDetails() {
        return mismatchDetails;
    }

    public void setMismatchDetails(String mismatchDetails) {
        this.mismatchDetails = mismatchDetails;
    }
}
