package com.jspider.e_commerce.config;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jspider.e_commerce.response.AuthErrorResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Answers a protected endpoint called without a valid access token with a JSON 401, e.g.
 * {"message":"Access token has expired","status":false,"error":"TOKEN_EXPIRED"}.
 * Clients refresh the token on any 401 from /api/** and retry the request once.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final ObjectMapper objectMapper;

	public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {

		Object reason = request.getAttribute(JwtConstant.AUTH_ERROR_ATTRIBUTE);
		AuthErrorCode code = reason instanceof AuthErrorCode c ? c : AuthErrorCode.AUTHENTICATION_REQUIRED;

		response.setStatus(HttpStatus.UNAUTHORIZED.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(response.getOutputStream(), AuthErrorResponse.of(code));
	}
}
