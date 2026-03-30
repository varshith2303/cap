package org.hartford.swasthraksha.dto;

public class UnderwritingAiResult {
    private boolean aiFlagged;
    private String aiRemarks;
    private String systemRecommendation;

    public UnderwritingAiResult() {}

    public boolean isAiFlagged() { return aiFlagged; }
    public void setAiFlagged(boolean aiFlagged) { this.aiFlagged = aiFlagged; }

    public String getAiRemarks() { return aiRemarks; }
    public void setAiRemarks(String aiRemarks) { this.aiRemarks = aiRemarks; }

    public String getSystemRecommendation() { return systemRecommendation; }
    public void setSystemRecommendation(String systemRecommendation) { this.systemRecommendation = systemRecommendation; }
}
