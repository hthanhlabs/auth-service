package com.thanhnguyen.authservice.service;


import com.thanhnguyen.authservice.config.JwtProperties;
import com.thanhnguyen.authservice.domain.entity.RefreshToken;
import com.thanhnguyen.authservice.domain.entity.RevokedAccessToken;
import com.thanhnguyen.authservice.domain.entity.Role;
import com.thanhnguyen.authservice.domain.entity.User;
import com.thanhnguyen.authservice.domain.model.UserStatus;
import com.thanhnguyen.authservice.exception.AuthExceptions.*;
import com.thanhnguyen.authservice.repository.RefreshTokenRepository;
import com.thanhnguyen.authservice.repository.RevokedAccessTokenRepository;
import com.thanhnguyen.authservice.repository.RoleRepository;
import com.thanhnguyen.authservice.repository.UserRepository;
import com.thanhnguyen.authservice.security.GeneratedAccessToken;
import com.thanhnguyen.authservice.security.JwtService;
import com.thanhnguyen.authservice.security.TokenHasher;
import com.thanhnguyen.authservice.service.model.TokenPair;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_ROLE = "ROLE_USER";
    private static final String BEARER_PREFIX = "Bearer ";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RevokedAccessTokenRepository revokedAccessTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenHasher tokenHasher;
    private final JwtProperties jwtProperties;
    private final RevokedTokenCacheService revokedTokenCacheService;

    @Transactional
    public User register(String rawUsername, String rawEmail, String rawPassword)
    {
        // 1. Chuan hoa username va email (trim & lowercase)
        String username = rawUsername.trim();
        String usernameNormalized = normalize(username);
        String email = rawEmail.trim();
        String emailNormalized = normalize(email);

        // 2. Kiem tra trung lap username & email
        if (userRepository.existsByUsernameNormalized(usernameNormalized)) {
            throw new DuplicateAccountException("Username da ton tai");
        }

        if (userRepository.existsByEmailNormalized(emailNormalized)) {
            throw new DuplicateAccountException("Email da ton tai");
        }

        // 3. Kiem tra role hop le
        Role userRole = roleRepository.findByName(DEFAULT_ROLE)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay Role Default: " + DEFAULT_ROLE));


        // 4. hash mật khẩu bằng PasswordEncoder (BCrypt),
        // gán ROLE_USER, tạo User với status = ACTIVE và tokenVersion = 0
        User user = User.builder()
                .username(username)
                .usernameNormalized(usernameNormalized)
                .email(email)
                .emailNormalized(emailNormalized)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .status(UserStatus.ACTIVE)
                .tokenVersion(0L)
                .roles(Set.of(userRole))
                .build();

        User saved = userRepository.save(user);
        log.info("User registered userId={}", saved.getId());
        return saved;
    }

    @Transactional
    public User assignRole(UUID targetUserId, String roleName) {
        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay user: " + targetUserId));

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay Role: " + roleName));

        if (!user.getRoles().add(role)) {
            return user; // da co role nay, khong lam gi them
        }

        return userRepository.save(user);
    }

    @Transactional
    public User removeRole(UUID targetUserId, String roleName) {
        if (DEFAULT_ROLE.equals(roleName)) {
            throw new InvalidRoleOperationException("Khong the go role mac dinh " + DEFAULT_ROLE);
        }

        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay user: " + targetUserId));

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new ResourceNotFoundException("Khong tim thay Role: " + roleName));

        if (!user.getRoles().contains(role)) {
            return user;
        }

        user.getRoles().remove(role);
        return userRepository.save(user);
    }

    @Transactional
    public TokenPair login(String rawIdentifier, String rawPassword)
    {
        // 1. Chuan hoa identifier (username hoac email)
        String identiferNormalized = normalize(rawIdentifier);

        // 2. Tim user
        User user = userRepository.findByEmailOrUsernameNormalized(identiferNormalized)
                .orElseThrow(() -> new InvalidCredentialsException("Thong tin dang nhap khong chinh xac"));

        // 3. Kiem tra trang thai tai khoan 'ACTIVE'
        ensureAccountActive(user);

        // 4. Kiem tra mat khau
        if(!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new InvalidCredentialsException("Thong tin dang nhap khong chinh xac");
        }

        // 5. Cap phat Access Token va Refresh Token
        log.info("Login succeeded userId={}", user.getId());
        return issueTokenPair(user, UUID.randomUUID());

    }

    @Transactional(noRollbackFor = InvalidTokenException.class)
    public TokenPair refresh(String rawRefreshToken)
    {
        // 1. Kiem tra Blank & null
        if(rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidTokenException("Refresh token dang trong");
        }

        // 2. Hash refresh token gui len & tim kiem trong repository
        Instant now = Instant.now();
        String tokenHash = tokenHasher.sha256hex(rawRefreshToken.trim());

        RefreshToken storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Refresh Token khong hop le"));

        // 3. Kiem tra token co het han khong
        if(!storedToken.getExpiresAt().isAfter(now)) {
            throw new InvalidTokenException("Refresh token da het han");
        }

        // 4. Lay user
        User user = storedToken.getUser();

        // 5. Kiem tra co bi revoke chua, neu da revoke thi thu hoi toan bo token
        if(storedToken.isRevoked())
        {
            log.warn("Phat hien Refresh Token bi tai su dung tu userId={}, familyId={}", user.getId(), storedToken.getFamilyId());
            refreshTokenRepository.revokeAllByFamilyId(storedToken.getFamilyId(), now);
            revokeAccessTokens(user);
            throw new TokenReuseDetectedException("Phat hien Refresh Token tai su dung, da thu hoi toan bo token");
        }

        // 6. Kiem tra trang thai tai khoan
        ensureAccountActive(user);

        // 7. Xoay tua token:
        // Thu hoi token cu
        // Phat hanh token moi & familyId
        storedToken.setRevoked(true);
        storedToken.setRevokedAt(now);

        // 7.1 Tao cap token moi
        TokenPair newPair = issueTokenPair(user, storedToken.getFamilyId());

        // 7.2 Hash Refresh Token moi
        String newRefreshHash = tokenHasher.sha256hex(newPair.refreshToken());

        // 7.3. Tim ID cua token moi trong db, neu co, gan ID vao replacedById cua token cu
        refreshTokenRepository.findByTokenHash(newRefreshHash)
                .ifPresent(newTokenEntity -> storedToken.setReplacedByTokenId(newTokenEntity.getId()));

        refreshTokenRepository.save(storedToken);
        return newPair;

    }


    // 1. Nếu có truyền accessToken hợp lệ (hoặc parse được jti + exp),
    // ghi jti vào revoked_access_tokens nếu chưa tồn tại.
    //
    // 2. Nếu có refreshToken (hoặc lấy được userId từ accessToken/refreshToken):
    // thu hồi toàn bộ refresh token của user (revokeAllByUserId) và
    // tăng tokenVersion của user để thu hồi hết token đang có của user.
    @Transactional
    public void logout(String authorizationHeader, String rawRefreshToken)
    {
        Instant now = Instant.now();
        UUID userIdFromAccessToken = null;

        String bearerToken = extractBeartToken(authorizationHeader);
        if(bearerToken != null) {
            try {
                Claims claims = jwtService.parseAndValidate(bearerToken);
                String jti = claims.getId();
                Instant exp = claims.getExpiration() != null ? claims.getExpiration().toInstant() : null;
                String subjects = claims.getSubject();

                if(subjects != null)
                {
                    userIdFromAccessToken = UUID.fromString(subjects);
                }

                if (jti != null && !jti.isBlank() && exp != null && exp.isAfter(now)) {
                    if(!revokedAccessTokenRepository.existsByJtiAndExpiresAtAfter(jti, now)) {
                        RevokedAccessToken revokedAccessToken = RevokedAccessToken.builder()
                                .jti(jti)
                                .userId(userIdFromAccessToken != null ? userIdFromAccessToken : new UUID(0L, 0L))
                                .expiresAt(exp)
                                .revokedAt(now)
                                .build();
                        revokedAccessTokenRepository.save(revokedAccessToken);
                        revokedTokenCacheService.revokeJti(jti, exp);
                    }
                }
            }
            catch (JwtException | IllegalArgumentException ex)
            {
                log.debug("Khong the parse Access Token dung de dang xuat: {}", ex.getMessage());
            }
        }

        UUID targetUserId = userIdFromAccessToken;

        if(rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String refreshHash = tokenHasher.sha256hex(rawRefreshToken.trim());
            RefreshToken refreshToken = refreshTokenRepository.findByTokenHash(refreshHash)
                    .orElse(null);
            if(refreshToken != null && targetUserId == null) {
                targetUserId = refreshToken.getUser().getId();
            }
        }

        if(targetUserId != null) {
            log.info("Logout userId={}", targetUserId);
            refreshTokenRepository.revokeAllByUserId(targetUserId, now);
            userRepository.findById(targetUserId).ifPresent(this::revokeAccessTokens);
        }
    }

    private void revokeAccessTokens(User user) {
        long version = user.getTokenVersion() + 1;
        user.setTokenVersion(version);
        userRepository.save(user);
        revokedTokenCacheService.publishTokenVersion(
                user.getId(), version, Duration.ofSeconds(jwtProperties.getAccessTokenTtlSeconds()));
    }

    // Ham check header BEARER
    private String extractBeartToken(String authorizationHeader) {
        if(authorizationHeader == null || authorizationHeader.isBlank()) {
            return null;
        }

        if (authorizationHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    // Ham tao Access va Refresh token
    private TokenPair issueTokenPair(User user, UUID familyId) {
        Instant now = Instant.now();
        // 1. Generate Access Token
        GeneratedAccessToken accessToken = jwtService.generatedAccessToken(user);

        // 2. Tao Refresh Token moi va Hash SHA-256, set thoi han cho refresh token
        String rawRefreshToken = tokenHasher.generateOpaqueToken();
        String refreshTokenHash = tokenHasher.sha256hex(rawRefreshToken);
        Instant refreshExpiresAt = now.plus(jwtProperties.getRefreshTokenTtlDays(), ChronoUnit.DAYS);

        RefreshToken refreshEntity = RefreshToken.builder()
                .user(user)
                .tokenHash(refreshTokenHash)
                .familyId(familyId)
                .expiresAt(refreshExpiresAt)
                .revoked(false)
                .createdAt(now)
                .build();

        refreshTokenRepository.save(refreshEntity);

        // 3. Return cap Token
        Set<String> roles = user.getRoles().stream()
                .map(Role::getName)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());

        return new TokenPair(
                "Bearer",
                accessToken.token(),
                accessToken.expiresInSeconds(),
                accessToken.expiresAt(),
                rawRefreshToken,
                refreshExpiresAt,
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                roles
        );

    }

    // Ham kiem tra trang thai tai khoan co phai 'ACTIVE' khong
    private void ensureAccountActive(User user) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccountNotActiveException("Trang thai tai khoan: " + user.getStatus());
        }
    }

    // Ham chuan hoa lowercase
    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
