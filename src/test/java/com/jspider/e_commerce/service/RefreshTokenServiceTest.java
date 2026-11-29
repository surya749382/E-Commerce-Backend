package com.jspider.e_commerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.jspider.e_commerce.config.AuthErrorCode;
import com.jspider.e_commerce.config.JwtProperties;
import com.jspider.e_commerce.exception.TokenRefreshException;
import com.jspider.e_commerce.model.RefreshToken;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.repository.RefreshTokenRepository;
import com.jspider.e_commerce.service.RefreshTokenService.IssuedRefreshToken;

/** RefreshTokenService against an in-memory stand-in for the refresh_tokens table. */
class RefreshTokenServiceTest {

	private final List<RefreshToken> table = new ArrayList<>();
	private RefreshTokenService service;
	private User user;

	@BeforeEach
	void setUp() {
		RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
		when(repository.save(any(RefreshToken.class))).thenAnswer(call -> {
			RefreshToken row = call.getArgument(0);
			table.add(row);
			return row;
		});
		when(repository.findByTokenHash(any())).thenAnswer(call -> table.stream()
				.filter(row -> Objects.equals(row.getTokenHash(), call.getArgument(0))).findFirst());
		when(repository.findFirstByPreviousTokenHash(any())).thenAnswer(call -> table.stream()
				.filter(row -> Objects.equals(row.getPreviousTokenHash(), call.getArgument(0))).findFirst());

		service = new RefreshTokenService(repository,
				new JwtProperties("unused-secret-unused-secret-unused-123", Duration.ofMinutes(5),
						Duration.ofMinutes(10), Duration.ofHours(24)));

		user = new User();
		user.setEmail("shopper@example.com");
	}

	private RefreshToken onlyRow() {
		assertEquals(1, table.size());
		return table.get(0);
	}

	private static AuthErrorCode codeOf(Runnable call) {
		return assertThrows(TokenRefreshException.class, call::run).getCode();
	}

	@Test
	void signInStoresOnlyTheHashAndExpiresAfterTenIdleMinutes() {
		IssuedRefreshToken issued = service.createSession(user);

		RefreshToken row = onlyRow();
		assertNotEquals(issued.token(), row.getTokenHash());
		assertEquals(RefreshTokenService.hash(issued.token()), row.getTokenHash());
		assertEquals(Duration.ofMinutes(10), Duration.between(row.getLastUsedAt(), row.getExpiresAt()));
		assertEquals(Duration.ofHours(24), Duration.between(row.getCreatedAt(), row.getSessionExpiresAt()));
	}

	@Test
	void refreshRotatesTheTokenAndExtendsTheIdleWindow() {
		IssuedRefreshToken first = service.createSession(user);
		RefreshToken row = onlyRow();
		row.setExpiresAt(Instant.now().plusSeconds(30)); // pretend most of the 10 minutes have passed

		IssuedRefreshToken second = service.rotate(first.token());

		assertNotEquals(first.token(), second.token());
		assertEquals(RefreshTokenService.hash(second.token()), row.getTokenHash());
		assertEquals(RefreshTokenService.hash(first.token()), row.getPreviousTokenHash());
		assertTrue(row.getExpiresAt().isAfter(Instant.now().plus(Duration.ofMinutes(9))));
		assertEquals(user, second.user());
	}

	@Test
	void idleSessionCannotBeRefreshed() {
		IssuedRefreshToken issued = service.createSession(user);
		onlyRow().setExpiresAt(Instant.now().minusSeconds(1)); // 10 minutes without a refresh

		assertEquals(AuthErrorCode.SESSION_EXPIRED, codeOf(() -> service.rotate(issued.token())));
	}

	@Test
	void sessionPastItsMaximumLifetimeCannotBeRefreshed() {
		IssuedRefreshToken issued = service.createSession(user);
		onlyRow().setSessionExpiresAt(Instant.now().minusSeconds(1));

		assertEquals(AuthErrorCode.SESSION_EXPIRED, codeOf(() -> service.rotate(issued.token())));
	}

	@Test
	void idleExpiryNeverPassesTheMaximumLifetime() {
		IssuedRefreshToken issued = service.createSession(user);
		RefreshToken row = onlyRow();
		Instant cap = Instant.now().plus(Duration.ofMinutes(3));
		row.setSessionExpiresAt(cap);

		service.rotate(issued.token());

		assertEquals(cap, row.getExpiresAt());
	}

	@Test
	void reusingARotatedTokenRevokesTheSession() {
		IssuedRefreshToken first = service.createSession(user);
		IssuedRefreshToken second = service.rotate(first.token());

		assertEquals(AuthErrorCode.REFRESH_TOKEN_REUSED, codeOf(() -> service.rotate(first.token())));
		assertTrue(onlyRow().isRevoked());
		// the token issued to whoever refreshed first is now dead too
		assertEquals(AuthErrorCode.SESSION_REVOKED, codeOf(() -> service.rotate(second.token())));
	}

	@Test
	void logoutRevokesTheSession() {
		IssuedRefreshToken issued = service.createSession(user);

		service.revoke(issued.token());

		assertTrue(onlyRow().isRevoked());
		assertEquals(AuthErrorCode.SESSION_REVOKED, codeOf(() -> service.rotate(issued.token())));
	}

	@Test
	void unknownOrMissingTokensAreRejected() {
		assertEquals(AuthErrorCode.REFRESH_TOKEN_INVALID, codeOf(() -> service.rotate("not-a-real-token")));
		assertEquals(AuthErrorCode.REFRESH_TOKEN_INVALID, codeOf(() -> service.rotate(null)));
		assertEquals(AuthErrorCode.REFRESH_TOKEN_INVALID, codeOf(() -> service.rotate("  ")));
	}

	@Test
	void logoutWithUnknownTokenIsIgnored() {
		service.createSession(user);
		service.revoke("not-a-real-token");
		service.revoke(null);
		assertFalse(onlyRow().isRevoked());
	}

	@Test
	void eachSignInIsItsOwnSession() {
		IssuedRefreshToken laptop = service.createSession(user);
		IssuedRefreshToken phone = service.createSession(user);

		service.revoke(laptop.token());

		assertEquals(2, table.size());
		assertEquals(Optional.of(user), Optional.of(service.rotate(phone.token()).user()));
	}
}
