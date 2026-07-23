package com.example.backend.service;

import com.example.backend.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class SchemaMetadataService {

    private static final Logger logger = LoggerFactory.getLogger(SchemaMetadataService.class);

    private final StoredFunctionService storedFunctionService;
    private final RedisCacheService redisCacheService;
    private final AppProperties appProperties;

    public SchemaMetadataService(StoredFunctionService storedFunctionService,
                                 RedisCacheService redisCacheService,
                                 AppProperties appProperties) {
        this.storedFunctionService = storedFunctionService;
        this.redisCacheService = redisCacheService;
        this.appProperties = appProperties;
    }

    /**
     * Fetches the latest database schema metadata from PostgreSQL function
     * and atomically updates the entry in Redis cache.
     *
     * @return true if successful, false otherwise
     */
    public boolean refreshSchemaMetadata() {
        String functionName = appProperties.getDb().getStoredFunctionName();
        String redisKey = appProperties.getCache().getRedisKey();
        long ttlSeconds = appProperties.getCache().getTtlSeconds();

        logger.info("Fetching latest schema metadata from PostgreSQL function '{}'...", functionName);

        try {
            String jsonOutput = storedFunctionService.callStoredFunction(functionName);
            if (jsonOutput != null && !jsonOutput.isBlank()) {
                redisCacheService.put(redisKey, jsonOutput, ttlSeconds);
                logger.info("Redis updated successfully for key '{}' (TTL: {}s)", redisKey, ttlSeconds);
                return true;
            } else {
                logger.warn("Received empty schema payload from stored function '{}'", functionName);
                return false;
            }
        } catch (Exception e) {
            logger.error("Failed to refresh schema metadata in Redis: {}", e.getMessage(), e);
            return false;
        }
    }

    /**
     * Retrieves the current schema metadata from Redis cache.
     */
    public String getCachedSchemaMetadata() {
        String redisKey = appProperties.getCache().getRedisKey();
        return redisCacheService.get(redisKey);
    }
}
