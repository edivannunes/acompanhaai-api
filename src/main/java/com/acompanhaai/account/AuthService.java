package com.acompanhaai.account;

import com.acompanhaai.config.AppProperties;
import com.acompanhaai.dto.AuthDtos.AuthResponse;
import com.acompanhaai.dto.AuthDtos.LoginRequest;
import com.acompanhaai.dto.AuthDtos.RegisterRequest;
import com.acompanhaai.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private static final String SESSION_ENDED = "Sessão encerrada. Entre de novo.";

    private final UserAccountRepository users;
    private final RefreshSessionRepository sessions;
    private final SessionRevoker revoker;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Duration refreshTtl;
    private final Duration accessTtl;
    private final SecureRandom random = new SecureRandom();

    public AuthService(
            UserAccountRepository users,
            RefreshSessionRepository sessions,
            SessionRevoker revoker,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AppProperties properties) {
        this.users = users;
        this.sessions = sessions;
        this.revoker = revoker;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.accessTtl = Duration.ofMinutes(Math.max(properties.jwt().expirationMinutes(), 5));
        this.refreshTtl = Duration.ofDays(Math.max(properties.jwt().refreshDays(), 1));
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Já existe uma conta com esse e-mail.");
        }
        UserAccount user = new UserAccount();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        users.save(user);
        return issue(user, UUID.randomUUID());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        UserAccount user = users.findByEmailIgnoreCase(request.email().trim())
                .filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "E-mail ou senha incorretos."));
        return issue(user, UUID.randomUUID());
    }

    @Transactional
    public AuthResponse refresh(String rawToken) {
        RefreshSession current = sessions.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, SESSION_ENDED));
        if (current.isRevoked() || current.getExpiresAt().isBefore(Instant.now())) {
            revoker.revokeFamily(current.getFamilyId());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, SESSION_ENDED);
        }
        UserAccount user = users.findById(current.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, SESSION_ENDED));
        current.setRevoked(true);
        sessions.save(current);
        return issue(user, current.getFamilyId());
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        sessions.findByTokenHash(hash(rawToken)).ifPresent(session -> revoker.revokeFamily(session.getFamilyId()));
    }

    private AuthResponse issue(UserAccount user, UUID familyId) {
        String refreshToken = newRefreshToken();
        RefreshSession session = new RefreshSession();
        session.setId(UUID.randomUUID());
        session.setUserId(user.getId());
        session.setFamilyId(familyId);
        session.setTokenHash(hash(refreshToken));
        session.setExpiresAt(Instant.now().plus(refreshTtl));
        session.setRevoked(false);
        sessions.save(session);
        return new AuthResponse(
                jwtService.issue(user.getId()),
                user.getId(),
                user.getName(),
                user.getEmail(),
                refreshToken,
                accessTtl.toSeconds());
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Não foi possível proteger a sessão.", ex);
        }
    }
}
