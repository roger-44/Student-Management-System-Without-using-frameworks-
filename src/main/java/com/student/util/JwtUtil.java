package com.student.util;

import com.student.model.User;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

public final class JwtUtil {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final long DEFAULT_TTL_SECONDS = 86_400L;
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();
    private static final byte[] SIGNING_KEY = resolveSigningKey();

    private JwtUtil() {}

    public static String generateToken(User user) {
        long now = Instant.now().getEpochSecond();
        long exp = now + resolveTtlSeconds();

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", String.valueOf(user.getId()));
        payload.put("email", user.getEmail());
        payload.put("name", user.getName());
        payload.put("provider", user.getAuthProvider());
        payload.put("iat", now);
        payload.put("exp", exp);

        String encodedHeader = URL_ENCODER.encodeToString(JsonUtil.toJson(header).getBytes(StandardCharsets.UTF_8));
        String encodedPayload = URL_ENCODER.encodeToString(JsonUtil.toJson(payload).getBytes(StandardCharsets.UTF_8));
        String signingInput = encodedHeader + "." + encodedPayload;
        String signature = URL_ENCODER.encodeToString(sign(signingInput));
        return signingInput + "." + signature;
    }

    public static Claims verifyToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Missing authentication token.");
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid token format.");
        }

        String signingInput = parts[0] + "." + parts[1];
        byte[] expectedSig = sign(signingInput);
        byte[] actualSig;
        try {
            actualSig = URL_DECODER.decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid token signature encoding.");
        }
        if (!MessageDigest.isEqual(expectedSig, actualSig)) {
            throw new IllegalArgumentException("Invalid token signature.");
        }

        Map<String, Object> header = JsonUtil.parseObject(new String(URL_DECODER.decode(parts[0]), StandardCharsets.UTF_8));
        if (!"HS256".equals(header.get("alg"))) {
            throw new IllegalArgumentException("Unsupported token algorithm.");
        }

        Map<String, Object> payload = JsonUtil.parseObject(new String(URL_DECODER.decode(parts[1]), StandardCharsets.UTF_8));
        Object expObj = payload.get("exp");
        if (!(expObj instanceof Number expNum)) {
            throw new IllegalArgumentException("Token missing expiration.");
        }
        if (Instant.now().getEpochSecond() >= expNum.longValue()) {
            throw new IllegalArgumentException("Token has expired.");
        }

        String subStr = JsonUtil.getString(payload, "sub");
        if (subStr == null) {
            throw new IllegalArgumentException("Token missing subject.");
        }
        int userId;
        try {
            userId = Integer.parseInt(subStr);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid token subject.");
        }

        return new Claims(
                userId,
                JsonUtil.getString(payload, "email"),
                JsonUtil.getString(payload, "name"),
                JsonUtil.getString(payload, "provider")
        );
    }

    private static byte[] sign(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(SIGNING_KEY, HMAC_ALG));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("JWT signing failed", e);
        }
    }

    private static byte[] resolveSigningKey() {
        String envSecret = System.getenv("JWT_SECRET");
        try {
            if (envSecret != null && !envSecret.isBlank()) {
                return MessageDigest.getInstance("SHA-256")
                        .digest(envSecret.trim().getBytes(StandardCharsets.UTF_8));
            }
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
        byte[] randomKey = new byte[32];
        new SecureRandom().nextBytes(randomKey);
        return randomKey;
    }

    private static long resolveTtlSeconds() {
        String envTtl = System.getenv("JWT_EXPIRATION_SECONDS");
        if (envTtl != null && !envTtl.isBlank()) {
            try {
                long parsed = Long.parseLong(envTtl.trim());
                if (parsed > 0) return parsed;
            } catch (NumberFormatException ignored) {
            }
        }
        return DEFAULT_TTL_SECONDS;
    }

    public record Claims(int userId, String email, String name, String provider) {}
}
