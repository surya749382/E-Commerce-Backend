package com.jspider.e_commerce.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jspider.e_commerce.config.AuthErrorCode;
import com.jspider.e_commerce.config.JwtProperties;
import com.jspider.e_commerce.exception.TokenRefreshException;
import com.jspider.e_commerce.model.RefreshToken;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.repository.RefreshTokenRepository;

/**
 * Login sessions and their refresh tokens.
 *
 * <ul>
 * <li>Sign-in creates a session and hands out its first refresh token.</li>
 * <li>Each refresh <b>rotates</b> the token (the old one stops working) and moves the idle expiry to
 * now + 10 minutes. A session that isn't refreshed for 10 minutes is over.</li>
 * <li>Sending an already-rotated token again means it was copied, so the whole session is revoked.</li>
 * <li>Logout revokes the session.</li>
 * </ul>
 */
@Service
public class RefreshTokenService {

	private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final int TOKEN_BYTES = 32; // 256 bits of randomness

	/** A refresh token to send to the client, with the user it belongs to. */
	public record IssuedRefreshToken(String token, User user, Instant expiresAt) {
	}

	private final RefreshTokenRepository refreshTokenRepository;
	private final Duration idleTimeout;
	private final Duration sessionMaxLifetime;

	public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtProperties properties) {
		this.refreshTokenRepository = refreshTokenRepository;
		this.idleTimeout = properties.refreshTokenIdleTimeout();
		this.sessionMaxLifetime = properties.sessionMaxLifetime();
	}

	/** Starts a new session for a user who just signed up or signed in. */
	@Transactional
	public IssuedRefreshToken createSession(User user) {
		Instant now = Instant.now();
		String token = newToken();

		RefreshToken session = new RefreshToken();
		session.setUser(user);
		session.setTokenHash(hash(token));
		session.setCreatedAt(now);
		session.setLastUsedAt(now);
		session.setSessionExpiresAt(now.plus(sessionMaxLifetime));
		session.setExpiresAt(idleExpiry(now, session.getSessionExpiresAt()));
		refreshTokenRepository.save(session);

		return new IssuedRefreshToken(token, user, session.getExpiresAt());
	}

	/**
	 * Exchanges a refresh token for a new one (the old one stops working).
	 *
	 * Revoking a session on reuse must survive the exception that follows, hence noRollbackFor.
	 * If two requests rotate the same session at once, the second fails at commit with
	 * ObjectOptimisticLockingFailureException (see RefreshToken#version); AuthController maps it to 401.
	 *
	 * @throws TokenRefreshException with the reason, when the token can't be used
	 */
	@Transactional(noRollbackFor = TokenRefreshException.class)
	public IssuedRefreshToken rotate(String presentedToken) {
		if (presentedToken == null || presentedToken.isBlank()) {
			throw new TokenRefreshException(AuthErrorCode.REFRESH_TOKEN_INVALID);
		}
		String presentedHash = hash(presentedToken.trim());
		Instant now = Instant.now();

		Optional<RefreshToken> current = refreshTokenRepository.findByTokenHash(presentedHash);
		if (current.isEmpty()) {
			// a token that was already exchanged: someone kept a copy of it
			refreshTokenRepository.findFirstByPreviousTokenHash(presentedHash).ifPresent(session -> {
				if (!session.isRevoked()) {
					session.setRevoked(true);
					log.warn("Refresh token reuse detected for user {} (session {}); session revoked",
							session.getUser().getEmail(), session.getId());
				}
				throw new TokenRefreshException(AuthErrorCode.REFRESH_TOKEN_REUSED);
			});
			throw new TokenRefreshException(AuthErrorCode.REFRESH_TOKEN_INVALID);
		}

		RefreshToken session = current.get();
		if (session.isRevoked()) {
			throw new TokenRefreshException(AuthErrorCode.SESSION_REVOKED);
		}
		if (!now.isBefore(session.getExpiresAt()) || !now.isBefore(session.getSessionExpiresAt())) {
			// idle for longer than the timeout (10 min by default) or past the session's maximum lifetime
			throw new TokenRefreshException(AuthErrorCode.SESSION_EXPIRED);
		}

		String token = newToken();
		session.setPreviousTokenHash(presentedHash);
		session.setTokenHash(hash(token));
		session.setLastUsedAt(now);
		session.setExpiresAt(idleExpiry(now, session.getSessionExpiresAt()));
		// saved when the transaction commits (the entity is managed)

		return new IssuedRefreshToken(token, session.getUser(), session.getExpiresAt());
	}

	/** Logout: ends the session this refresh token belongs to. Unknown tokens are ignored. */
	@Transactional
	public void revoke(String presentedToken) {
		if (presentedToken == null || presentedToken.isBlank()) {
			return;
		}
		String presentedHash = hash(presentedToken.trim());
		refreshTokenRepository.findByTokenHash(presentedHash)
				.or(() -> refreshTokenRepository.findFirstByPreviousTokenHash(presentedHash))
				.ifPresent(session -> session.setRevoked(true));
	}

	/** Hourly clean-up of sessions that can no longer be used. */
	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "${app.jwt.cleanup-interval:PT1H}")
	public void deleteUnusableSessions() {
		int deleted = refreshTokenRepository.deleteUnusable(Instant.now());
		if (deleted > 0) {
			log.info("Deleted {} expired or revoked refresh token sessions", deleted);
		}
	}

	private Instant idleExpiry(Instant now, Instant sessionExpiresAt) {
		Instant idle = now.plus(idleTimeout);
		return idle.isBefore(sessionExpiresAt) ? idle : sessionExpiresAt;
	}

	private static String newToken() {
		byte[] bytes = new byte[TOKEN_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is not available", e);
		}
	}
}
