package org.hartford.swasthraksha.dto;

/**
 * Result from the Document Intelligence layer (Gemini Vision document analysis).
 * Carries discrepancy signals extracted by comparing uploaded documents
 * with the manually submitted claim data.
 */
public class DocumentIntelligenceResult {

    private boolean amountDiscrepancy;
    private boolean dateMismatch;
    /** Values: "AUTHENTIC", "SUSPICIOUS", "UNVERIFIABLE" */
    private String documentAuthenticity;
    private String extractedDiagnosis;
    private Double extractedAmount;
    private String notes;

    public DocumentIntelligenceResult() {}

    public static DocumentIntelligenceResult unavailable() {
        DocumentIntelligenceResult r = new DocumentIntelligenceResult();
        r.setDocumentAuthenticity("UNVERIFIABLE");
        r.setNotes("Document analysis unavailable — LLM service unreachable.");
        return r;
    }

    public boolean isAmountDiscrepancy() { return amountDiscrepancy; }
    public void setAmountDiscrepancy(boolean amountDiscrepancy) { this.amountDiscrepancy = amountDiscrepancy; }

    public boolean isDateMismatch() { return dateMismatch; }
    public void setDateMismatch(boolean dateMismatch) { this.dateMismatch = dateMismatch; }

    public String getDocumentAuthenticity() { return documentAuthenticity; }
    public void setDocumentAuthenticity(String documentAuthenticity) { this.documentAuthenticity = documentAuthenticity; }

    public String getExtractedDiagnosis() { return extractedDiagnosis; }
    public void setExtractedDiagnosis(String extractedDiagnosis) { this.extractedDiagnosis = extractedDiagnosis; }

    public Double getExtractedAmount() { return extractedAmount; }
    public void setExtractedAmount(Double extractedAmount) { this.extractedAmount = extractedAmount; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
