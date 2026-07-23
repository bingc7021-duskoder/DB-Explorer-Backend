package com.example.backend.controller;

import com.example.backend.config.AppProperties;
import com.example.backend.service.RedisCacheService;
import com.example.backend.service.SchemaMetadataService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class DataController {

    private final SchemaMetadataService schemaMetadataService;
    private final RedisCacheService redisCacheService;
    private final AppProperties appProperties;

    public DataController(SchemaMetadataService schemaMetadataService,
                          RedisCacheService redisCacheService,
                          AppProperties appProperties) {
        this.schemaMetadataService = schemaMetadataService;
        this.redisCacheService = redisCacheService;
        this.appProperties = appProperties;
    }

    /**
     * Gets the JSON schema metadata cached in Redis or in-memory.
     */
    @GetMapping(value = {"/cache/data", "/schema/metadata"}, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> getCachedData() {
        String redisKey = appProperties.getCache().getRedisKey();
        String cachedJson = schemaMetadataService.getCachedSchemaMetadata();

        if (cachedJson != null) {
            return ResponseEntity.ok(cachedJson);
        } else {
            Map<String, String> response = new HashMap<>();
            response.put("status", "CACHE_MISS");
            response.put("message", "No cached schema metadata found in Redis for key: " + redisKey);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
        }
    }

    /**
     * Triggers execution of PostgreSQL stored function and updates Redis cache manually.
     */
    @PostMapping(value = "/cache/refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> refreshCache() {
        String functionName = appProperties.getDb().getStoredFunctionName();
        String redisKey = appProperties.getCache().getRedisKey();
        long ttlSeconds = appProperties.getCache().getTtlSeconds();

        Map<String, Object> response = new HashMap<>();
        boolean success = schemaMetadataService.refreshSchemaMetadata();

        if (success) {
            response.put("status", "SUCCESS");
            response.put("message", "Stored function executed and Redis cache refreshed successfully");
            response.put("functionName", functionName);
            response.put("redisKey", redisKey);
            response.put("ttlSeconds", ttlSeconds);
            return ResponseEntity.ok(response);
        } else {
            response.put("status", "ERROR");
            response.put("message", "Failed to refresh schema metadata cache");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    /**
     * Service health status and configuration info.
     */
    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> getHealth() {
        String redisKey = appProperties.getCache().getRedisKey();
        boolean cacheExists = redisCacheService.exists(redisKey);

        Map<String, Object> health = new HashMap<>();
        health.put("status", "UP");
        health.put("configuredStoredFunction", appProperties.getDb().getStoredFunctionName());
        health.put("configuredRedisKey", redisKey);
        health.put("notificationChannel", appProperties.getNotification().getChannelName());
        health.put("isNotificationListenerEnabled", appProperties.getNotification().isEnabled());
        health.put("isCachedDataPresent", cacheExists);
        return ResponseEntity.ok(health);
    }
}
