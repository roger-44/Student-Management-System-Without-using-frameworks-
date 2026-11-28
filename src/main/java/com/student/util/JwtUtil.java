package com.student.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public final class JwtUtil {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final long DEFAULT_TTL_SECONDS = 86400L;
    private static final byte[] SECRET_BYTES = resolveSecretBytes();

    private JwtUtil() {}

    public static final class Claims {
        private final int userId;
        private final String username;
        private final String role;

        public Claims(int userId, String username, String role) {
            this.userId = userId;
            this.username = username;
            this.role = role;
        }

        public int getUserId()      { return userId; }
        public String getUsername() { return username; }
        public String getRole()     { return role; }
    }

    public static String generateToken(int userId, String username, String role) {
        long now = Instant.now().getEpochSecond();
        long exp = now + resolveTtlSeconds();

        String headerJson = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
        String payloadJson = "{\"sub\":\"" + JsonUtil.escapeJson(username) + "\","
                + "\"uid\":" + userId + ","
                + "\"role\":\"" + JsonUtil.escapeJson(role) + "\","
                + "\"iat\":" + now + ","
                + "\"exp\":" + exp + "}";

        String encodedHeader = base64UrlEncode(headerJson.getBytes(StandardCharsets.UTF_8));
        String encodedPayload = base64UrlEncode(payloadJson.getBytes(StandardCharsets.UTF_8));
        String signingInput = encodedHeader + "." + encodedPayload;
        String signature = base64UrlEncode(sign(signingInput));
        return signingInput + "." + signature;
    }

    public static Claims verifyToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Missing authentication token.");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid authentication token.");
        }

        String signingInput = parts[0] + "." + parts[1];
        byte[] expectedSig = sign(signingInput);
        byte[] actualSig;
        try {
            actualSig = Base64.getUrlDecoder().decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid token signature encoding.");
        }

        if (!MessageDigest.isEqual(expectedSig, actualSig)) {
            throw new IllegalArgumentException("Invalid token signature.");
        }

        String headerJson = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        Map<String, String> header = new HashMap<>();
        JsonUtil.parseFlatJsonObject(headerJson, header);
        if (!"HS256".equals(header.get("alg"))) {
            throw new IllegalArgumentException("Unsupported JWT algorithm.");
        }

        String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        Map<String, String> payload = new HashMap<>();
        JsonUtil.parseFlatJsonObject(payloadJson, payload);

        String expStr = payload.get("exp");
        String sub = payload.get("sub");
        String uidStr = payload.get("uid");
        String role = payload.getOrDefault("role", "USER");

        if (expStr == null || sub == null || uidStr == null) {
            throw new IllegalArgumentException("Malformed token claims.");
        }

        long exp;
        int uid;
        try {
            exp = Long.parseLong(expStr);
            uid = Integer.parseInt(uidStr);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Malformed token claims.");
        }

        if (Instant.now().getEpochSecond() >= exp) {
            throw new IllegalArgumentException("Authentication token has expired.");
        }

        return new Claims(uid, sub, role);
    }

    private static byte[] sign(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(SECRET_BYTES, HMAC_ALG));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("JWT signing failed", e);
        }
    }

    private static String base64UrlEncode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static byte[] resolveSecretBytes() {
        String envSecret = System.getenv("JWT_SECRET");
        if (envSecret != null && !envSecret.isBlank()) {
            return envSecret.trim().getBytes(StandardCharsets.UTF_8);
        }
        System.err.println("WARNING: JWT_SECRET is not set; using an ephemeral random signing key.");
        byte[] generated = new byte[32];
        new SecureRandom().nextBytes(generated);
        return generated;
    }

    private static long resolveTtlSeconds() {
        String raw = System.getenv("JWT_EXPIRATION_SECONDS");
        if (raw == null || raw.isBlank()) {
            return DEFAULT_TTL_SECONDS;
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? parsed : DEFAULT_TTL_SECONDS;
        } catch (NumberFormatException e) {
            return DEFAULT_TTL_SECONDS;
        }
    }
}
