package com.jspider.e_commerce.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Token settings, read from {@code app.jwt.*} in application.properties.
 * Every value has a default, so the app runs without adding anything.
 *
 * <pre>
 * app.jwt.access-token-expiration=5m     # life of the JWT sent on every API call
 * app.jwt.refresh-token-idle-timeout=10m # no refresh for this long = logged out
 * app.jwt.session-max-lifetime=24h       # hard cap on one login, however active
 * app.jwt.secret=...                     # HMAC key, at least 32 characters
 * </pre>
 *
 * See docs/AUTHENTICATION.md for how these fit together.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
		@DefaultValue(JwtConstant.SECRET_KEY) String secret,
		@DefaultValue("5m") Duration accessTokenExpiration,
		@DefaultValue("10m") Duration refreshTokenIdleTimeout,
		@DefaultValue("24h") Duration sessionMaxLifetime) {
}
