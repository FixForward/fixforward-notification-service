package com.fixforward.notification.service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class InternalServiceTokenProvider {
    private final RestClient client;
    private final String id;
    private final String secret;
    private final ConcurrentMap<String, CachedToken> tokens = new ConcurrentHashMap<>();

    public InternalServiceTokenProvider(
            @Value("${fixforward.internal.identity.token-uri}") String uri,
            @Value("${fixforward.internal.oauth2.client-id}") String id,
            @Value("${fixforward.internal.oauth2.client-secret}") String secret) {
        this.client = RestClient.builder().baseUrl(uri).build();
        this.id = id;
        this.secret = secret;
    }

    public String getToken(String scope) {
        if (scope == null || scope.isBlank()) {
            throw new IllegalArgumentException("OAuth2 scope must not be blank");
        }
        if (id == null || id.isBlank() || secret == null || secret.isBlank()) {
            throw new IllegalStateException("Internal notification OAuth2 credentials are not configured");
        }
        CachedToken cached = tokens.get(scope);
        if (cached != null && Instant.now().isBefore(cached.expiresAt().minusSeconds(30))) {
            return cached.value();
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("scope", scope);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = client.post()
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .headers(headers -> headers.setBasicAuth(id, secret))
                .body(form)
                .retrieve()
                .body(Map.class);
        if (body == null || !(body.get("access_token") instanceof String value) || value.isBlank()) {
            throw new IllegalStateException("Identity Service returned no access token");
        }
        long ttl = body.get("expires_in") instanceof Number number ? number.longValue() : 300L;
        CachedToken refreshed = new CachedToken(value, Instant.now().plusSeconds(Math.max(ttl, 1L)));
        tokens.put(scope, refreshed);
        return refreshed.value();
    }

    private record CachedToken(String value, Instant expiresAt) { }
}
