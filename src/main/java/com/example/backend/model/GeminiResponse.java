package com.example.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class GeminiResponse {

    @JsonProperty("type")
    private String type; // "text" or "query"

    @JsonProperty("requiresDatabase")
    private Boolean requiresDatabase;

    @JsonProperty("confidence")
    private Double confidence;

    @JsonProperty("response")
    private Object response; // Can be a String or a JSON Object (Map/Node) as per instruction.md

    @JsonProperty("sql")
    private String sql;

    // Output Format fields defined in instruction.md
    @JsonProperty("title")
    private String title;

    @JsonProperty("summary")
    private String summary;

    @JsonProperty("detailedAnswer")
    private String detailedAnswer;

    @JsonProperty("highlights")
    private List<String> highlights;

    @JsonProperty("relatedObjects")
    private Object relatedObjects;

    @JsonProperty("resultSummary")
    private Object resultSummary;

    @JsonProperty("suggestedFollowupQuestions")
    private List<String> suggestedFollowupQuestions;

    @JsonProperty("visualizationHint")
    private String visualizationHint;

    @JsonProperty("visualizationHints")
    private Object visualizationHints;

    public GeminiResponse() {
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Boolean getRequiresDatabase() {
        if (requiresDatabase != null) {
            return requiresDatabase;
        }
        return "query".equalsIgnoreCase(type);
    }

    public void setRequiresDatabase(Boolean requiresDatabase) {
        this.requiresDatabase = requiresDatabase;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public Object getResponse() {
        return response;
    }

    public void setResponse(Object response) {
        this.response = response;
    }

    public String getSql() {
        return sql;
    }

    public void setSql(String sql) {
        this.sql = sql;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getDetailedAnswer() {
        return detailedAnswer;
    }

    public void setDetailedAnswer(String detailedAnswer) {
        this.detailedAnswer = detailedAnswer;
    }

    public List<String> getHighlights() {
        return highlights;
    }

    public void setHighlights(List<String> highlights) {
        this.highlights = highlights;
    }

    public Object getRelatedObjects() {
        return relatedObjects;
    }

    public void setRelatedObjects(Object relatedObjects) {
        this.relatedObjects = relatedObjects;
    }

    public Object getResultSummary() {
        return resultSummary;
    }

    public void setResultSummary(Object resultSummary) {
        this.resultSummary = resultSummary;
    }

    public List<String> getSuggestedFollowupQuestions() {
        return suggestedFollowupQuestions;
    }

    public void setSuggestedFollowupQuestions(List<String> suggestedFollowupQuestions) {
        this.suggestedFollowupQuestions = suggestedFollowupQuestions;
    }

    public String getVisualizationHint() {
        if (visualizationHint != null && !visualizationHint.isBlank()) {
            return visualizationHint;
        }
        if (visualizationHints instanceof Map) {
            Object pref = ((Map<?, ?>) visualizationHints).get("preferredView");
            if (pref != null) return pref.toString();
        }
        return null;
    }

    public void setVisualizationHint(String visualizationHint) {
        this.visualizationHint = visualizationHint;
    }

    public Object getVisualizationHints() {
        return visualizationHints;
    }

    public void setVisualizationHints(Object visualizationHints) {
        this.visualizationHints = visualizationHints;
    }

    /**
     * Helper to retrieve the target SQL statement.
     */
    public String getEffectiveSql() {
        if (sql != null && !sql.isBlank()) {
            return sql.trim();
        }
        if ("query".equalsIgnoreCase(type) && response instanceof String) {
            String strResp = ((String) response).trim();
            if (!strResp.isBlank()) return strResp;
        }
        return null;
    }

    /**
     * Helper to get the primary text explanation from response object, detailedAnswer, or summary.
     */
    public String getEffectiveAnswer() {
        if (response instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) response;
            if (map.containsKey("answer") && map.get("answer") != null) {
                return map.get("answer").toString();
            }
        }
        if (response instanceof String) {
            String strResp = (String) response;
            if (!strResp.isBlank()) return strResp;
        }
        if (detailedAnswer != null && !detailedAnswer.isBlank()) {
            return detailedAnswer;
        }
        if (summary != null && !summary.isBlank()) {
            return summary;
        }
        return null;
    }

    /**
     * Helper to extract highlights from either root or response object.
     */
    @SuppressWarnings("unchecked")
    public List<String> getEffectiveHighlights() {
        if (highlights != null && !highlights.isEmpty()) {
            return highlights;
        }
        if (response instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) response;
            if (map.containsKey("highlights") && map.get("highlights") instanceof List) {
                return (List<String>) map.get("highlights");
            }
        }
        return null;
    }
}
