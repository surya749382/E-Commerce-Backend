package com.jspider.e_commerce.config;

/**
 * The "error" field of a 401 response, so clients can tell what to do next.
 * <ul>
 * <li>TOKEN_EXPIRED / TOKEN_INVALID / AUTHENTICATION_REQUIRED (any /api call): call /auth/refresh, then retry once.</li>
 * <li>Any code from /auth/refresh: the session is over; clear the tokens and show the login screen.</li>
 * </ul>
 */
public enum AuthErrorCode {

	/** No access token was sent to an endpoint that needs one. */
	AUTHENTICATION_REQUIRED("Please sign in to continue"),

	/** The access token has expired. Refresh it and retry. */
	TOKEN_EXPIRED("Access token has expired"),

	/** The access token is malformed, tampered with, or from before refresh tokens were added. */
	TOKEN_INVALID("Access token is invalid"),

	/** Email or password is wrong. */
	BAD_CREDENTIALS("Invalid email or password"),

	/** The refresh token is missing or unknown. */
	REFRESH_TOKEN_INVALID("Invalid refresh token. Please sign in again."),

	/** An already-used refresh token was sent again; the whole session was revoked as a precaution. */
	REFRESH_TOKEN_REUSED("This session was ended for security reasons. Please sign in again."),

	/** The user logged out of this session. */
	SESSION_REVOKED("You have been logged out. Please sign in again."),

	/** No refresh within the idle timeout (default 10 minutes), or the session hit its maximum lifetime. */
	SESSION_EXPIRED("Your session has expired. Please sign in again.");

	private final String defaultMessage;

	AuthErrorCode(String defaultMessage) {
		this.defaultMessage = defaultMessage;
	}

	public String getDefaultMessage() {
		return defaultMessage;
	}
}
