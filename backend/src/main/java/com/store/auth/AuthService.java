package com.store.auth;

import com.store.audit.AuditLogService;
import com.store.config.AppProperties;
import com.store.customer.*;
import com.store.exception.BadRequestException;
import com.store.exception.ConflictException;
import com.store.exception.ResourceNotFoundException;
import com.store.exception.UnauthorizedException;
import com.store.notification.NotificationService;
import com.store.security.JwtService;
import com.store.security.UserPrincipal;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final AppProperties appProperties;

    public AuthService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       EmailVerificationTokenRepository emailVerificationTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       NotificationService notificationService,
                       AuditLogService auditLogService,
                       AppProperties appProperties) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.emailVerificationTokenRepository = emailVerificationTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.appProperties = appProperties;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request, String userAgent, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An account with this email already exists");
        }

        Role customerRole = roleRepository.findByName(RoleName.CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("CUSTOMER role missing from database"));

        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(request.phone() != null ? request.phone().trim() : null);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setEmailVerified(false);
        user.setEnabled(true);
        user.getRoles().add(customerRole);

        user = userRepository.save(user);
        issueEmailVerification(user);
        auditLogService.record("USER_REGISTERED", "User", user.getId().toString(),
                Map.of("email", user.getEmail()));

        return issueTokens(user, UUID.randomUUID().toString(), userAgent, ipAddress);
    }

    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request, String userAgent, String ipAddress) {
        String email = request.email().trim().toLowerCase();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.password())
        );

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!user.isEnabled()) {
            throw new UnauthorizedException("This account has been disabled");
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        return issueTokens(user, UUID.randomUUID().toString(), userAgent, ipAddress);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshRequest request, String userAgent, String ipAddress) {
        String rawToken = request.refreshToken().trim();
        String hash = jwtService.hashToken(rawToken);

        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (stored.isRevoked()) {
            // Token reuse detected — revoke entire token family
            refreshTokenRepository.revokeFamily(stored.getFamilyId());
            throw new UnauthorizedException("Refresh token has been revoked. Please sign in again.");
        }

        if (stored.getExpiresAt().isBefore(Instant.now())) {
            stored.setRevoked(true);
            refreshTokenRepository.save(stored);
            throw new UnauthorizedException("Refresh token expired. Please sign in again.");
        }

        User user = stored.getUser();
        if (!user.isEnabled() || user.isLocked()) {
            throw new UnauthorizedException("Account is unavailable");
        }

        AuthDtos.AuthResponse response = issueTokens(user, stored.getFamilyId(), userAgent, ipAddress);
        stored.setRevoked(true);
        stored.setReplacedByHash(jwtService.hashToken(response.refreshToken()));
        refreshTokenRepository.save(stored);

        return response;
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = jwtService.hashToken(rawRefreshToken.trim());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            refreshTokenRepository.revokeFamily(token.getFamilyId());
        });
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        EmailVerificationToken token = emailVerificationTokenRepository.findByToken(rawToken.trim())
                .orElseThrow(() -> new BadRequestException("Invalid verification token"));

        if (token.getUsedAt() != null) {
            return;
        }
        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Verification token has expired");
        }

        token.setUsedAt(Instant.now());
        emailVerificationTokenRepository.save(token);

        User user = token.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);
    }

    @Transactional
    public void resendVerification(String email) {
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            if (!user.isEmailVerified()) {
                issueEmailVerification(user);
            }
        });
    }

    @Transactional
    public void forgotPassword(String email) {
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            if (!user.isEnabled()) {
                return;
            }
            PasswordResetToken resetToken = new PasswordResetToken();
            resetToken.setUser(user);
            resetToken.setToken(jwtService.generateOpaqueToken());
            resetToken.setExpiresAt(Instant.now().plus(30, ChronoUnit.MINUTES));
            passwordResetTokenRepository.save(resetToken);

            notificationService.sendPasswordResetEmail(user.getEmail(), user.getFirstName(), resetToken.getToken());
        });
    }

    @Transactional
    public void resetPassword(AuthDtos.ResetPasswordRequest request) {
        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(request.token().trim())
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

        if (resetToken.getUsedAt() != null || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Invalid or expired password reset token");
        }

        resetToken.setUsedAt(Instant.now());
        passwordResetTokenRepository.save(resetToken);

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        refreshTokenRepository.revokeAllForUser(user.getId());
        auditLogService.record("PASSWORD_RESET", "User", user.getId().toString(),
                Map.of("email", user.getEmail()));
    }

    @Transactional
    public void changePassword(Long userId, AuthDtos.ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllForUser(userId);
    }

    private void issueEmailVerification(User user) {
        EmailVerificationToken token = new EmailVerificationToken();
        token.setUser(user);
        token.setToken(jwtService.generateOpaqueToken());
        token.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        emailVerificationTokenRepository.save(token);

        notificationService.sendRegistrationAndVerificationEmail(
                user.getEmail(), user.getFirstName(), token.getToken());
    }

    private AuthDtos.AuthResponse issueTokens(User user, String familyId, String userAgent, String ipAddress) {
        UserPrincipal principal = new UserPrincipal(user);
        String accessToken = jwtService.generateAccessToken(principal);

        String rawRefreshToken = jwtService.generateOpaqueToken();
        RefreshToken refreshEntity = new RefreshToken();
        refreshEntity.setUser(user);
        refreshEntity.setTokenHash(jwtService.hashToken(rawRefreshToken));
        refreshEntity.setFamilyId(familyId);
        refreshEntity.setExpiresAt(Instant.now().plusMillis(appProperties.getJwt().getRefreshExpirationMs()));
        refreshEntity.setUserAgent(userAgent != null && userAgent.length() > 255
                ? userAgent.substring(0, 255) : userAgent);
        refreshEntity.setIpAddress(ipAddress);
        refreshTokenRepository.save(refreshEntity);

        return new AuthDtos.AuthResponse(
                accessToken,
                rawRefreshToken,
                jwtService.getAccessExpirationMs() / 1000L,
                toUserDto(user)
        );
    }

    public static AuthDtos.UserDto toUserDto(User user) {
        Set<String> roleNames = user.getRoles().stream()
                .map(r -> r.getName().name())
                .collect(Collectors.toSet());
        return new AuthDtos.UserDto(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.isEmailVerified(),
                user.isEnabled(),
                roleNames,
                user.getCreatedAt()
        );
    }
}
