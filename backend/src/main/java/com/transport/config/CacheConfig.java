package com.transport.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableCaching
public class CacheConfig {

    public static final String CACHE_ETA = "etaCache";
    public static final String CACHE_AUTOCOMPLETE = "geoapifyAutocomplete";
    public static final String CACHE_GEOCODE = "geoapifyGeocode";
    public static final String CACHE_ROUTING = "geoapifyRouting";
    public static final String CACHE_TILES = "geoapifyTiles";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(1000)
                .expireAfterWrite(Duration.ofMinutes(5)));
        manager.registerCustomCache(CACHE_ETA,
                Caffeine.newBuilder().maximumSize(2000).expireAfterWrite(Duration.ofSeconds(45)).build());
        manager.registerCustomCache(CACHE_AUTOCOMPLETE,
                Caffeine.newBuilder().maximumSize(1000).expireAfterWrite(Duration.ofMinutes(15)).build());
        manager.registerCustomCache(CACHE_GEOCODE,
                Caffeine.newBuilder().maximumSize(1000).expireAfterWrite(Duration.ofMinutes(30)).build());
        manager.registerCustomCache(CACHE_ROUTING,
                Caffeine.newBuilder().maximumSize(500).expireAfterWrite(Duration.ofMinutes(30)).build());
        manager.registerCustomCache(CACHE_TILES,
                Caffeine.newBuilder().maximumSize(2000).expireAfterWrite(Duration.ofHours(6)).build());
        return manager;
    }
}
