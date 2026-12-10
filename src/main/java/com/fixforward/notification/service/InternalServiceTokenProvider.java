package com.fixforward.notification.service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.time.Instant;
import java.util.Map;
@Component
public class InternalServiceTokenProvider {
 private final RestClient client; private final String id,secret;
 private volatile String token; private volatile Instant expiresAt=Instant.EPOCH;
 public InternalServiceTokenProvider(@Value("\${fixforward.internal.identity.token-uri}") String uri,
  @Value("\${fixforward.internal.oauth2.client-id}") String id,
  @Value("\${fixforward.internal.oauth2.client-secret}") String secret) {
  this.client=RestClient.builder().baseUrl(uri).build(); this.id=id; this.secret=secret;
 }
 public synchronized String getToken(String scope) {
  if(token!=null && Instant.now().isBefore(expiresAt.minusSeconds(30))) return token;
  if(id.isBlank()||secret.isBlank()) throw new IllegalStateException("Internal notification OAuth2 credentials are not configured");
  @SuppressWarnings("unchecked") Map<String,Object> body=client.post().contentType(MediaType.APPLICATION_FORM_URLENCODED)
   .headers(h->h.setBasicAuth(id,secret)).body("grant_type=client_credentials&scope="+scope).retrieve().body(Map.class);
  if(body==null||!(body.get("access_token") instanceof String value)) throw new IllegalStateException("Identity Service returned no access token");
  Number ttl=body.get("expires_in") instanceof Number n?n:300;
  token=value; expiresAt=Instant.now().plusSeconds(ttl.longValue()); return token;
 }
}