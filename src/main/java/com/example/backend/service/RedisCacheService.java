package com.example.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
public class RedisCacheService {

    private static final Logger logger = LoggerFactory.getLogger(RedisCacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final Map<String, String> inMemoryFallbackCache = new ConcurrentHashMap<>();

    public RedisCacheService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * Stores data in Redis cache with an optional Time-To-Live (TTL).
     * Falls back to in-memory cache if Redis is unreachable.
     *
     * @param key Redis cache key
     * @param value String data (JSON)
     * @param ttlSeconds TTL in seconds
     */
    public void put(String key, String value, long ttlSeconds) {
        // Always set in-memory cache fallback
        inMemoryFallbackCache.put(key, value);

        try {
            if (ttlSeconds > 0) {
                redisTemplate.opsForValue().set(key, value, ttlSeconds, TimeUnit.SECONDS);
                logger.info("Saved data in Redis under key '{}' with TTL = {}s", key, ttlSeconds);
            } else {
                redisTemplate.opsForValue().set(key, value);
                logger.info("Saved data in Redis under key '{}'", key);
            }
        } catch (Exception e) {
            logger.warn("Redis unavailable for put('{}'): {}. Using in-memory fallback cache.", key, e.getMessage());
        }
    }

    /**
     * Retrieves cached data from Redis or in-memory fallback.
     *
     * @param key Redis cache key
     * @return Cached string data
     */
    public String get(String key) {
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value != null) {
                logger.info("Redis cache hit for key '{}'", key);
                return value;
            }
        } catch (Exception e) {
            logger.warn("Redis unavailable for get('{}'): {}. Checking in-memory fallback cache.", key, e.getMessage());
        }

        String fallbackValue = inMemoryFallbackCache.get(key);
        if (fallbackValue != null) {
            logger.info("In-memory fallback cache hit for key '{}'", key);
        } else {
            logger.info("Cache miss for key '{}'", key);
        }
        return fallbackValue;
    }

    /**
     * Checks if a key exists in Redis or in-memory cache.
     *
     * @param key Cache key
     * @return boolean indicator
     */
    public boolean exists(String key) {
        if (inMemoryFallbackCache.containsKey(key)) {
            return true;
        }
        try {
            Boolean hasKey = redisTemplate.hasKey(key);
            return Boolean.TRUE.equals(hasKey);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Deletes a key from cache.
     */
    public boolean delete(String key) {
        inMemoryFallbackCache.remove(key);
        try {
            Boolean deleted = redisTemplate.delete(key);
            return Boolean.TRUE.equals(deleted);
        } catch (Exception e) {
            return false;
        }
    }
}
