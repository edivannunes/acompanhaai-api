package com.acompanhaai.security;

import com.acompanhaai.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class JwtService {

    private final String secret;
    private final Duration expiration;
    private final JsonMapper jsonMapper;

    public JwtService(AppProperties properties, JsonMapper jsonMapper) {
        String configured = properties.jwt().secret();
        if (configured == null || configured.length() < 32) {
            throw new IllegalStateException("app.jwt.secret precisa ter pelo menos 32 caracteres.");
        }
        this.secret = configured;
        this.expiration = Duration.ofMinutes(Math.max(properties.jwt().expirationMinutes(), 5));
        this.jsonMapper = jsonMapper;
    }

    public String issue(UUID userId) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(expiration);
        ObjectNode payload = jsonMapper.createObjectNode();
        payload.put("sub", userId.toString());
        payload.put("typ", "access");
        payload.put("iat", issuedAt.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());
        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String body = encode(jsonMapper.writeValueAsString(payload));
        return header + "." + body + "." + sign(header + "." + body);
    }

    public Optional<AuthenticatedUser> parse(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return Optional.empty();
            }
            String expected = sign(parts[0] + "." + parts[1]);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), parts[2].getBytes(StandardCharsets.UTF_8))) {
                return Optional.empty();
            }
            JsonNode payload = jsonMapper.readTree(decode(parts[1]));
            long expiresAt = payload.path("exp").asLong(0);
            if (expiresAt < Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            if (!"access".equals(payload.path("typ").asString())) {
                return Optional.empty();
            }
            UUID userId = UUID.fromString(payload.path("sub").asString());
            return Optional.of(new AuthenticatedUser(userId, ""));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    private String sign(String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return encode(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Não foi possível assinar o token.", ex);
        }
    }

    private static String encode(String value) {
        return encode(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static String decode(String value) {
        return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
    }
}
