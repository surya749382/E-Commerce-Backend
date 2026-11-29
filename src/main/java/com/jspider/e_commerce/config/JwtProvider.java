package com.jspider.e_commerce.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.model.UserRole;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Creates and checks access tokens: short-lived JWTs sent as "Authorization: Bearer &lt;token&gt;".
 * Refresh tokens are not JWTs; see RefreshTokenService.
 */
@Service
public class JwtProvider {

	/** Marks a JWT as an access token. Tokens without it (issued before refresh tokens existed) are rejected. */
	public static final String TOKEN_TYPE_CLAIM = "type";
	public static final String ACCESS_TOKEN_TYPE = "access";

	private final SecretKey key;
	private final Duration accessTokenExpiration;

	public JwtProvider(JwtProperties properties) {
		this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
		this.accessTokenExpiration = properties.accessTokenExpiration();
	}

	/**
	 * A new access token for this user. The role is read from the user record each time, so a
	 * role change (e.g. promotion to admin) shows up on the next refresh without signing in again.
	 */
	public String generateAccessToken(User user) {
		Instant now = Instant.now();
		return Jwts.builder()
				.setSubject(user.getEmail())
				.setIssuedAt(Date.from(now))
				.setExpiration(Date.from(now.plus(accessTokenExpiration)))
				.claim(TOKEN_TYPE_CLAIM, ACCESS_TOKEN_TYPE)
				.claim("email", user.getEmail())
				// e.g. "ROLE_ADMIN" — JwtValidator turns this back into authorities on each request
				.claim("authorities", UserRole.of(user))
				.signWith(key)
				.compact();
	}

	/**
	 * Checks the signature, the expiry and the token type, and returns the claims.
	 *
	 * @throws io.jsonwebtoken.ExpiredJwtException if the token has expired (the client should refresh)
	 * @throws JwtException                        if the token is malformed, tampered with, or not an access token
	 */
	public Claims parseAccessToken(String token) {
		Claims claims = Jwts.parserBuilder()
				.setSigningKey(key)
				.build()
				.parseClaimsJws(token)
				.getBody();

		if (!ACCESS_TOKEN_TYPE.equals(claims.get(TOKEN_TYPE_CLAIM))) {
			throw new JwtException("Not an access token");
		}
		return claims;
	}

	/** The email inside an access token. Accepts the raw token or the whole "Bearer ..." header value. */
	public String getEmailFromToken(String jwt) {
		return String.valueOf(parseAccessToken(stripBearer(jwt)).get("email"));
	}

	/** Seconds an access token stays valid, sent to the client as accessTokenExpiresIn. */
	public long getAccessTokenExpiresInSeconds() {
		return accessTokenExpiration.toSeconds();
	}

	public static String stripBearer(String header) {
		if (header == null) {
			return null;
		}
		String value = header.trim();
		return value.regionMatches(true, 0, JwtConstant.BEARER_PREFIX, 0, JwtConstant.BEARER_PREFIX.length())
				? value.substring(JwtConstant.BEARER_PREFIX.length()).trim()
				: value;
	}
}
