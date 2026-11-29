package com.jspider.e_commerce.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.model.UserRole;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class JwtProviderTest {

	private static final String SECRET = "test-secret-test-secret-test-secret-123";

	private static JwtProperties props(Duration accessTtl) {
		return new JwtProperties(SECRET, accessTtl, Duration.ofMinutes(10), Duration.ofHours(24));
	}

	private static User user(String role) {
		User user = new User();
		user.setEmail("shopper@example.com");
		user.setRole(role);
		return user;
	}

	@Test
	void accessTokenCarriesEmailRoleAndType() {
		JwtProvider provider = new JwtProvider(props(Duration.ofMinutes(5)));

		String token = provider.generateAccessToken(user(UserRole.ADMIN));
		Claims claims = provider.parseAccessToken(token);

		assertEquals("shopper@example.com", claims.get("email"));
		assertEquals(UserRole.ADMIN, claims.get("authorities"));
		assertEquals(JwtProvider.ACCESS_TOKEN_TYPE, claims.get(JwtProvider.TOKEN_TYPE_CLAIM));
		long lifetimeSeconds = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;
		assertEquals(300, lifetimeSeconds);
		assertEquals(300, provider.getAccessTokenExpiresInSeconds());
	}

	@Test
	void usersWithoutARoleGetCustomer() {
		JwtProvider provider = new JwtProvider(props(Duration.ofMinutes(5)));
		Claims claims = provider.parseAccessToken(provider.generateAccessToken(user(null)));
		assertEquals(UserRole.CUSTOMER, claims.get("authorities"));
	}

	@Test
	void getEmailFromTokenAcceptsBearerHeader() {
		JwtProvider provider = new JwtProvider(props(Duration.ofMinutes(5)));
		String token = provider.generateAccessToken(user(UserRole.CUSTOMER));

		assertEquals("shopper@example.com", provider.getEmailFromToken("Bearer " + token));
		assertEquals("shopper@example.com", provider.getEmailFromToken(token));
	}

	@Test
	void expiredTokenIsRejectedAsExpired() {
		JwtProvider provider = new JwtProvider(props(Duration.ofSeconds(-1)));
		String token = provider.generateAccessToken(user(UserRole.CUSTOMER));

		assertThrows(ExpiredJwtException.class, () -> provider.parseAccessToken(token));
	}

	@Test
	void tokenSignedWithAnotherKeyIsRejected() {
		String token = new JwtProvider(props(Duration.ofMinutes(5))).generateAccessToken(user(UserRole.CUSTOMER));
		JwtProvider other = new JwtProvider(new JwtProperties("another-secret-another-secret-another-1",
				Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofHours(24)));

		assertThrows(JwtException.class, () -> other.parseAccessToken(token));
	}

	@Test
	void legacyTokenWithoutTypeClaimIsRejected() {
		// the shape of the 10-day tokens issued before refresh tokens were added
		String legacy = Jwts.builder()
				.setIssuedAt(new Date())
				.setExpiration(new Date(System.currentTimeMillis() + 60_000))
				.claim("email", "shopper@example.com")
				.claim("authorities", UserRole.CUSTOMER)
				.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
				.compact();

		JwtProvider provider = new JwtProvider(props(Duration.ofMinutes(5)));
		assertThrows(JwtException.class, () -> provider.parseAccessToken(legacy));
	}
}
