package com.example.backend.service;

import com.example.backend.config.AppProperties;
import com.example.backend.model.GeminiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class GeminiService implements LlmService {

    private static final Logger logger = LoggerFactory.getLogger(GeminiService.class);

    private final RestTemplate restTemplate;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public GeminiService(@Qualifier("geminiRestTemplate") RestTemplate restTemplate,
                         AppProperties appProperties,
                         ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    @Override
    public GeminiResponse generateResponse(String systemInstruction, String schemaMetadata, String userQuestion) {
        return generateQuery(systemInstruction, schemaMetadata, userQuestion);
    }

    /**
     * Stage 1: Query Generation Mode.
     */
    @Override
    public GeminiResponse generateQuery(String systemInstruction, String schemaMetadata, String userQuestion) {
        String apiKey = appProperties.getGemini().getApiKey();
        String baseUrl = appProperties.getGemini().getBaseUrl();
        String model = appProperties.getGemini().getModel();

        if (apiKey == null || apiKey.isBlank()) {
            logger.error("Gemini API key is missing in configuration!");
            throw new IllegalStateException("Google Gemini API Key is not configured.");
        }

        String targetUrl = String.format("%s/%s:generateContent", baseUrl, model);

        logger.info("[STAGE 1: Query Generation] Constructing request for model '{}'...", model);

        Map<String, Object> requestBody = new HashMap<>();

        if (systemInstruction != null && !systemInstruction.isBlank()) {
            Map<String, Object> systemInstructionObj = new HashMap<>();
            systemInstructionObj.put("parts", Collections.singletonList(Collections.singletonMap("text", systemInstruction)));
            requestBody.put("system_instruction", systemInstructionObj);
        }

        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, Object> userContent = new HashMap<>();
        userContent.put("role", "user");

        List<Map<String, String>> parts = new ArrayList<>();
        parts.add(Collections.singletonMap("text", "=== DATABASE SCHEMA METADATA (FROM REDIS) ===\n" + schemaMetadata));
        parts.add(Collections.singletonMap("text", "=== USER QUESTION ===\n" + userQuestion));
        userContent.put("parts", parts);
        contents.add(userContent);
        requestBody.put("contents", contents);

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("temperature", 0.1);
        requestBody.put("generationConfig", generationConfig);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-goog-api-key", apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            logger.info("[STAGE 1: Query Generation] Sending request to Gemini API...");
            long startTime = System.currentTimeMillis();
            ResponseEntity<String> responseEntity = restTemplate.postForEntity(targetUrl, entity, String.class);
            long elapsed = System.currentTimeMillis() - startTime;
            logger.info("[STAGE 1: Query Generation] Received response from Gemini API in {}ms (Status: {})", elapsed, responseEntity.getStatusCode());

            if (responseEntity.getStatusCode() == HttpStatus.OK && responseEntity.getBody() != null) {
                return parseGeminiRawResponse(responseEntity.getBody());
            } else {
                logger.error("[STAGE 1: Query Generation] Non-OK response from Gemini API: {} - {}", responseEntity.getStatusCode(), responseEntity.getBody());
                throw new RuntimeException("Failed to call Gemini API Stage 1: HTTP " + responseEntity.getStatusCode());
            }
        } catch (Exception e) {
            logger.error("[STAGE 1: Query Generation] Error communicating with Gemini API: {}", e.getMessage(), e);
            throw new RuntimeException("Error in Gemini API Stage 1: " + e.getMessage(), e);
        }
    }

    /**
     * Stage 2: Response Generation Mode with Comprehensive Diagnostic Logging.
     */
    @Override
    public GeminiResponse generateFormattedResponse(String systemInstruction, String userQuestion, String executedSql, List<Map<String, Object>> queryResults) {
        long stage2TotalStart = System.currentTimeMillis();

        String apiKey = appProperties.getGemini().getApiKey();
        String baseUrl = appProperties.getGemini().getBaseUrl();
        String model = appProperties.getGemini().getModel();

        if (apiKey == null || apiKey.isBlank()) {
            logger.error("[STAGE 2 DEBUG] Gemini API key is missing in configuration!");
            throw new IllegalStateException("Google Gemini API Key is not configured.");
        }

        String targetUrl = String.format("%s/%s:generateContent", baseUrl, model);

        logger.info("[STAGE 2 DEBUG] Starting Stage 2 request construction for model '{}'...", model);

        long prepStart = System.currentTimeMillis();

        String staticRuntimeContext = "Current Execution Mode:\n" +
                "Response Generation\n\n" +
                "The SQL query has already been executed.\n\n" +
                "Do NOT generate SQL.\n\n" +
                "Do NOT modify SQL.\n\n" +
                "Do NOT suggest another SQL query.\n\n" +
                "Your responsibility is only to explain the supplied database result according to the response format defined in instruction.md.\n\n" +
                "=== SYSTEM INSTRUCTION ===";

        String safeInstruction = (systemInstruction != null) ? systemInstruction : "";
        String fullSystemInstruction = staticRuntimeContext + "\n" + safeInstruction;

        String safeQuestion = (userQuestion != null) ? userQuestion : "";
        String safeSql = (executedSql != null) ? executedSql : "N/A";

        int rowCount = (queryResults != null) ? queryResults.size() : 0;
        String jsonResultString;
        try {
            jsonResultString = objectMapper.writeValueAsString(queryResults != null ? queryResults : Collections.emptyList());
        } catch (Exception e) {
            logger.error("[STAGE 2 DEBUG] Error serializing query results to JSON: {}", e.getMessage());
            jsonResultString = "[]";
        }

        byte[] jsonBytes = jsonResultString.getBytes(StandardCharsets.UTF_8);
        int jsonCharCount = jsonResultString.length();
        int jsonByteCount = jsonBytes.length;
        int jsonEstimatedTokens = jsonCharCount / 4;

        int instructionLength = safeInstruction.length();
        int questionLength = safeQuestion.length();
        int sqlLength = safeSql.length();
        int runtimeContextLength = staticRuntimeContext.length();

        logger.info("[STAGE 2 DEBUG] Database Result Summary:");
        logger.info("[STAGE 2 DEBUG]   Rows Returned:            {}", rowCount);
        logger.info("[STAGE 2 DEBUG]   Serialized JSON Length:   {} characters", jsonCharCount);
        logger.info("[STAGE 2 DEBUG]   Serialized JSON Size:     {} bytes", jsonByteCount);
        logger.info("[STAGE 2 DEBUG]   Approximate Tokens:       ~{}", jsonEstimatedTokens);

        Map<String, Object> requestBody = new HashMap<>();

        Map<String, Object> systemInstructionObj = new HashMap<>();
        systemInstructionObj.put("parts", Collections.singletonList(Collections.singletonMap("text", fullSystemInstruction)));
        requestBody.put("system_instruction", systemInstructionObj);

        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, Object> userContent = new HashMap<>();
        userContent.put("role", "user");

        List<Map<String, String>> parts = new ArrayList<>();
        parts.add(Collections.singletonMap("text", "=== ORIGINAL USER QUESTION ===\n" + safeQuestion));
        parts.add(Collections.singletonMap("text", "=== EXECUTED SQL QUERY ===\n" + safeSql));
        parts.add(Collections.singletonMap("text", "=== DATABASE QUERY RESULT (" + rowCount + " rows) ===\n" + jsonResultString));
        userContent.put("parts", parts);
        contents.add(userContent);
        requestBody.put("contents", contents);

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("temperature", 0.2);
        requestBody.put("generationConfig", generationConfig);

        StringBuilder completePromptBuilder = new StringBuilder();
        completePromptBuilder.append("=== SYSTEM INSTRUCTION WITH RUNTIME CONTEXT ===\n")
                .append(fullSystemInstruction)
                .append("\n\n=== USER PROMPT PARTS ===\n")
                .append("=== ORIGINAL USER QUESTION ===\n").append(safeQuestion)
                .append("\n=== EXECUTED SQL QUERY ===\n").append(safeSql)
                .append("\n=== DATABASE QUERY RESULT (").append(rowCount).append(" rows) ===\n").append(jsonResultString);

        String completePrompt = completePromptBuilder.toString();
        int totalPromptLength = completePrompt.length();
        int estimatedPromptTokens = totalPromptLength / 4;

        logger.info("--------------------------------------------------");
        logger.info("[STAGE 2] FINAL PROMPT");
        logger.info("--------------------------------------------------");
        logger.info("{}", completePrompt);
        logger.info("--------------------------------------------------");

        long prepDuration = System.currentTimeMillis() - prepStart;
        logger.info("[STAGE 2 DEBUG] Prompt Prepared ({} ms)", prepDuration);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-goog-api-key", apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        logger.info("[STAGE 2 DEBUG] Sending HTTP Request to Gemini API...");
        long httpStart = System.currentTimeMillis();
        try {
            ResponseEntity<String> responseEntity = restTemplate.postForEntity(targetUrl, entity, String.class);
            long httpDuration = System.currentTimeMillis() - httpStart;
            logger.info("[STAGE 2 DEBUG] Response Received in {} ms (Status: {})", httpDuration, responseEntity.getStatusCode());

            if (responseEntity.getStatusCode() == HttpStatus.OK && responseEntity.getBody() != null) {
                GeminiResponse geminiResponse = parseGeminiRawResponse(responseEntity.getBody());
                return geminiResponse;
            } else {
                logger.error("[STAGE 2 DEBUG] Non-OK response from Gemini API: {} - {}", responseEntity.getStatusCode(), responseEntity.getBody());
                throw new RuntimeException("Failed to call Gemini API Stage 2: HTTP " + responseEntity.getStatusCode());
            }
        } catch (Exception e) {
            long httpDuration = System.currentTimeMillis() - httpStart;
            logger.error("[STAGE 2 DEBUG] HTTP Request Failed after {} ms: {}", httpDuration, e.getMessage(), e);
            throw new RuntimeException("Error in Gemini API Stage 2: " + e.getMessage(), e);
        }
    }

    /**
     * AI Title Generation for Chat Sessions (2-5 words).
     */
    @Override
    public String generateChatTitle(String firstUserQuestion) {
        if (firstUserQuestion == null || firstUserQuestion.isBlank()) {
            return "New Chat";
        }
        String apiKey = appProperties.getGemini().getApiKey();
        String baseUrl = appProperties.getGemini().getBaseUrl();
        String model = appProperties.getGemini().getModel();

        if (apiKey == null || apiKey.isBlank()) {
            return fallbackTitle(firstUserQuestion);
        }

        String targetUrl = String.format("%s/%s:generateContent", baseUrl, model);

        Map<String, Object> requestBody = new HashMap<>();

        Map<String, Object> systemInstructionObj = new HashMap<>();
        systemInstructionObj.put("parts", Collections.singletonList(Collections.singletonMap("text",
                "Generate a concise chat title (2 to 5 words) that best describes the user's request.\n" +
                "Rules:\n" +
                "- Maximum 5 words.\n" +
                "- No punctuation unless necessary.\n" +
                "- No quotes or markdown.\n" +
                "- Professional and easy to scan.\n" +
                "- Do not repeat the full question.\n" +
                "- Return ONLY the title text."
        )));
        requestBody.put("system_instruction", systemInstructionObj);

        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, Object> userContent = new HashMap<>();
        userContent.put("role", "user");
        userContent.put("parts", Collections.singletonList(Collections.singletonMap("text", "User Question: " + firstUserQuestion)));
        contents.add(userContent);
        requestBody.put("contents", contents);

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("temperature", 0.3);
        requestBody.put("generationConfig", generationConfig);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-goog-api-key", apiKey);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            logger.info("Generating AI chat title for question: '{}'", firstUserQuestion);
            ResponseEntity<String> responseEntity = restTemplate.postForEntity(targetUrl, entity, String.class);
            if (responseEntity.getStatusCode() == HttpStatus.OK && responseEntity.getBody() != null) {
                JsonNode rootNode = objectMapper.readTree(responseEntity.getBody());
                JsonNode candidates = rootNode.path("candidates");
                if (candidates.isArray() && candidates.size() > 0) {
                    JsonNode partsNode = candidates.get(0).path("content").path("parts");
                    if (partsNode.isArray() && partsNode.size() > 0) {
                        String rawTitle = partsNode.get(0).path("text").asText().trim();
                        String cleanTitle = rawTitle.replaceAll("^[\"']|[\"']$", "").replaceAll("\\n.*", "").trim();
                        if (!cleanTitle.isBlank() && cleanTitle.split("\\s+").length <= 8) {
                            logger.info("Generated AI chat title: '{}'", cleanTitle);
                            return cleanTitle;
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.warn("AI title generation failed, using fallback: {}", e.getMessage());
        }

        return fallbackTitle(firstUserQuestion);
    }

    private String fallbackTitle(String text) {
        if (text == null || text.isBlank()) return "New Chat";
        String clean = text.replaceAll("[^a-zA-Z0-9\\s]", " ").trim();
        String[] words = clean.split("\\s+");
        StringBuilder sb = new StringBuilder();
        int count = Math.min(words.length, 4);
        for (int i = 0; i < count; i++) {
            if (words[i].length() > 0) {
                String word = words[i].substring(0, 1).toUpperCase() + (words[i].length() > 1 ? words[i].substring(1).toLowerCase() : "");
                sb.append(word).append(i == count - 1 ? "" : " ");
            }
        }
        return sb.length() > 0 ? sb.toString() : "New Chat";
    }

    private GeminiResponse parseGeminiRawResponse(String rawResponseBody) {
        try {
            JsonNode rootNode = objectMapper.readTree(rawResponseBody);
            JsonNode candidates = rootNode.path("candidates");
            if (candidates.isArray() && candidates.size() > 0) {
                JsonNode parts = candidates.get(0).path("content").path("parts");
                if (parts.isArray() && parts.size() > 0) {
                    String jsonText = parts.get(0).path("text").asText();
                    String cleanJson = cleanMarkdownCodeBlocks(jsonText);
                    return objectMapper.readValue(cleanJson, GeminiResponse.class);
                }
            }
            throw new RuntimeException("Malformed response from Gemini API");
        } catch (Exception e) {
            logger.error("Failed to parse Gemini API JSON response: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to parse response from Gemini API: " + e.getMessage(), e);
        }
    }

    private String cleanMarkdownCodeBlocks(String text) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1 && trimmed.endsWith("```")) {
                return trimmed.substring(firstNewline + 1, trimmed.length() - 3).trim();
            }
        }
        return trimmed;
    }
}
