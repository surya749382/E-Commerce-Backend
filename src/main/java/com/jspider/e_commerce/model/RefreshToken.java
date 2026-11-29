package com.jspider.e_commerce.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One login session (one sign-in on one browser). It holds the hash of the session's current
 * refresh token; each /auth/refresh swaps in a new token and pushes the idle expiry forward.
 *
 * The raw token is only ever sent to the client. Only its SHA-256 hash is stored, so a leaked
 * database can't be used to take over sessions.
 */
@Entity
@Table(name = "refresh_tokens", indexes = {
		@Index(name = "idx_refresh_tokens_previous_hash", columnList = "previousTokenHash"),
		@Index(name = "idx_refresh_tokens_expires_at", columnList = "expiresAt") })
@Getter
@Setter
@NoArgsConstructor
public class RefreshToken {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** SHA-256 (hex) of the refresh token the client currently holds. */
	@Column(nullable = false, unique = true, length = 64)
	private String tokenHash;

	/** Hash of the token this one replaced. Seeing it again means the old token was copied: revoke the session. */
	@Column(length = 64)
	private String previousTokenHash;

	@ManyToOne(optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	private Instant createdAt;

	/** When the client last refreshed (or signed in). */
	private Instant lastUsedAt;

	/** Idle expiry: lastUsedAt + app.jwt.refresh-token-idle-timeout (10 min), never past sessionExpiresAt. */
	@Column(nullable = false)
	private Instant expiresAt;

	/** Absolute expiry: createdAt + app.jwt.session-max-lifetime (24 h). */
	@Column(nullable = false)
	private Instant sessionExpiresAt;

	/** Set on logout or when token reuse is detected. */
	private boolean revoked;

	/** Two refreshes racing on the same row: the second fails instead of silently overwriting the first. */
	@Version
	private Long version;
}
