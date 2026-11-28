package com.student.util;

import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GoogleAuthVerifier {

    private static final URI JWKS_URI = URI.create("https://www.googleapis.com/oauth2/v3/certs");
    private static final long CACHE_TTL_SECONDS = 3600L;
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static volatile Map<String, PublicKey> cachedKeys = Map.of();
    private static volatile long cacheExpiresAt = 0L;

    private GoogleAuthVerifier() {}

    public static String getClientId() {
        String clientId = System.getenv("GOOGLE_CLIENT_ID");
        return clientId == null ? "" : clientId.trim();
    }

    public static GoogleUser verify(String idToken) {
        String clientId = getClientId();
        if (clientId.isEmpty()) {
            throw new IllegalStateException("GOOGLE_CLIENT_ID is not configured on the server.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalArgumentException("Google credential token is required.");
        }

        String[] parts = idToken.trim().split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid Google ID token format.");
        }

        Map<String, Object> header = decodeJsonPart(parts[0]);
        Map<String, Object> payload = decodeJsonPart(parts[1]);

        if (!"RS256".equals(header.get("alg"))) {
            throw new IllegalArgumentException("Unsupported Google token algorithm.");
        }
        String kid = JsonUtil.getString(header, "kid");
        if (kid == null || kid.isBlank()) {
            throw new IllegalArgumentException("Google token missing key ID.");
        }

        byte[] signatureBytes;
        try {
            signatureBytes = URL_DECODER.decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid Google token signature encoding.");
        }

        PublicKey key = resolvePublicKey(kid);
        verifyRsaSignature(parts[0] + "." + parts[1], signatureBytes, key);
        validateClaims(payload, clientId);

        String sub = JsonUtil.getString(payload, "sub");
        String email = JsonUtil.getString(payload, "email");
        String name = JsonUtil.getString(payload, "name");
        if (sub == null || email == null || email.isBlank()) {
            throw new IllegalArgumentException("Google token missing user profile details.");
        }
        if (name == null || name.isBlank()) {
            name = email.substring(0, email.indexOf('@'));
        }
        return new GoogleUser(sub, email.toLowerCase(), name.trim());
    }

    private static Map<String, Object> decodeJsonPart(String encoded) {
        try {
            byte[] decoded = URL_DECODER.decode(encoded);
            return JsonUtil.parseObject(new String(decoded, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Malformed Google ID token.");
        }
    }

    private static void verifyRsaSignature(String signingInput, byte[] signatureBytes, PublicKey publicKey) {
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(publicKey);
            sig.update(signingInput.getBytes(StandardCharsets.UTF_8));
            if (!sig.verify(signatureBytes)) {
                throw new IllegalArgumentException("Google ID token signature verification failed.");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Failed to verify Google ID token signature.", e);
        }
    }

    private static void validateClaims(Map<String, Object> payload, String expectedClientId) {
        String iss = JsonUtil.getString(payload, "iss");
        if (!"https://accounts.google.com".equals(iss) && !"accounts.google.com".equals(iss)) {
            throw new IllegalArgumentException("Invalid Google token issuer.");
        }

        String aud = JsonUtil.getString(payload, "aud");
        if (!expectedClientId.equals(aud)) {
            throw new IllegalArgumentException("Google token audience mismatch.");
        }

        Object expObj = payload.get("exp");
        if (!(expObj instanceof Number expNum) || Instant.now().getEpochSecond() >= expNum.longValue()) {
            throw new IllegalArgumentException("Google ID token has expired.");
        }

        Object verifiedObj = payload.get("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verifiedObj) || "true".equalsIgnoreCase(String.valueOf(verifiedObj));
        if (!emailVerified) {
            throw new IllegalArgumentException("Google account email is not verified.");
        }
    }

    private static PublicKey resolvePublicKey(String kid) {
        long now = Instant.now().getEpochSecond();
        Map<String, PublicKey> keys = cachedKeys;
        if (now < cacheExpiresAt && keys.containsKey(kid)) {
            return keys.get(kid);
        }
        synchronized (GoogleAuthVerifier.class) {
            now = Instant.now().getEpochSecond();
            if (now >= cacheExpiresAt || !cachedKeys.containsKey(kid)) {
                cachedKeys = fetchGoogleKeys();
                cacheExpiresAt = Instant.now().getEpochSecond() + CACHE_TTL_SECONDS;
            }
            PublicKey key = cachedKeys.get(kid);
            if (key == null) {
                throw new IllegalArgumentException("Unknown Google signing key.");
            }
            return key;
        }
    }

    private static Map<String, PublicKey> fetchGoogleKeys() {
        HttpRequest request = HttpRequest.newBuilder(JWKS_URI)
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        try {
            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Failed to fetch Google public keys: HTTP " + response.statusCode());
            }
            Map<String, Object> jwks = JsonUtil.parseObject(response.body());
            Object keysObj = jwks.get("keys");
            if (!(keysObj instanceof List<?> keyList)) {
                throw new IllegalStateException("Invalid Google JWKS response.");
            }
            Map<String, PublicKey> parsed = new HashMap<>();
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            for (Object item : keyList) {
                if (!(item instanceof Map<?, ?> keyMap)) continue;
                Object kty = keyMap.get("kty");
                Object kid = keyMap.get("kid");
                Object n = keyMap.get("n");
                Object e = keyMap.get("e");
                if (!"RSA".equals(kty) || kid == null || n == null || e == null) continue;
                BigInteger modulus = new BigInteger(1, URL_DECODER.decode(String.valueOf(n)));
                BigInteger exponent = new BigInteger(1, URL_DECODER.decode(String.valueOf(e)));
                parsed.put(String.valueOf(kid), keyFactory.generatePublic(new RSAPublicKeySpec(modulus, exponent)));
            }
            return Map.copyOf(parsed);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while fetching Google public keys.", e);
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Unable to load Google public keys.", e);
        }
    }

    public record GoogleUser(String sub, String email, String name) {}
}
