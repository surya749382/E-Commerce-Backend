package com.jspider.e_commerce.response;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Returned by /auth/signup, /auth/signin and /auth/refresh.
 *
 * <pre>
 * {
 *   "accessToken": "eyJ...",          send as "Authorization: Bearer ..." on /api calls
 *   "refreshToken": "q3Jk...",        send to /auth/refresh for a new pair, and to /auth/logout
 *   "tokenType": "Bearer",
 *   "accessTokenExpiresIn": 300,      seconds
 *   "refreshTokenExpiresIn": 600,     seconds until the session ends if it isn't refreshed (idle timeout)
 *   "jwt": "eyJ...",                  same as accessToken, kept for older clients
 *   "message": "Login Success"
 * }
 * </pre>
 */
@Getter
@Setter
@NoArgsConstructor
public class AuthResponse {

	/** Same value as accessToken. Older frontend builds read this field. */
	private String jwt;
	private String accessToken;
	private String refreshToken;
	private String tokenType = "Bearer";
	private long accessTokenExpiresIn;
	private long refreshTokenExpiresIn;
	private String message;

	public AuthResponse(String accessToken, long accessTokenExpiresIn, String refreshToken,
			long refreshTokenExpiresIn, String message) {
		this.jwt = accessToken;
		this.accessToken = accessToken;
		this.accessTokenExpiresIn = accessTokenExpiresIn;
		this.refreshToken = refreshToken;
		this.refreshTokenExpiresIn = refreshTokenExpiresIn;
		this.message = message;
	}
}
