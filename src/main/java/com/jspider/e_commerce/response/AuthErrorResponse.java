package com.jspider.e_commerce.response;

import com.jspider.e_commerce.config.AuthErrorCode;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body of every 401 from the API: the same {message, status} shape as ApiResponse,
 * plus a machine-readable error code (see AuthErrorCode).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AuthErrorResponse {

	private String message;
	private boolean status;
	private String error;

	public static AuthErrorResponse of(AuthErrorCode code) {
		return new AuthErrorResponse(code.getDefaultMessage(), false, code.name());
	}
}
