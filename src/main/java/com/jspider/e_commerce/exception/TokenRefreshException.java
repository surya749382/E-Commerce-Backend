package com.jspider.e_commerce.exception;

import com.jspider.e_commerce.config.AuthErrorCode;

/**
 * A refresh token could not be used (unknown, reused, logged out or expired).
 * GlobalExceptionHandler turns it into a 401 with the code in the "error" field.
 */
public class TokenRefreshException extends RuntimeException {

	private final AuthErrorCode code;

	public TokenRefreshException(AuthErrorCode code) {
		super(code.getDefaultMessage());
		this.code = code;
	}

	public AuthErrorCode getCode() {
		return code;
	}
}
