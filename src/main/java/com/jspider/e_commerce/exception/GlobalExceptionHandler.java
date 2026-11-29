package com.jspider.e_commerce.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.jspider.e_commerce.config.AuthErrorCode;
import com.jspider.e_commerce.response.ApiResponse;
import com.jspider.e_commerce.response.AuthErrorResponse;
import com.razorpay.RazorpayException;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;

/**
 * Turns the app's own exceptions into a 400 with a readable message
 * ({"message": "...", "status": false}) instead of a bare 500.
 * Authentication problems become a 401 with an extra "error" code (see AuthErrorCode).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler({ ProductException.class, OrderException.class, UserException.class, CartItemException.class,
			InvalidImageException.class })
	public ResponseEntity<ApiResponse> handleAppException(Exception e) {
		return new ResponseEntity<>(new ApiResponse(e.getMessage(), false), HttpStatus.BAD_REQUEST);
	}

	// /auth/refresh with a token that can't be used: the client should show the login screen
	@ExceptionHandler(TokenRefreshException.class)
	public ResponseEntity<AuthErrorResponse> handleTokenRefresh(TokenRefreshException e) {
		return new ResponseEntity<>(AuthErrorResponse.of(e.getCode()), HttpStatus.UNAUTHORIZED);
	}

	// /auth/signin with a wrong email or password
	@ExceptionHandler(BadCredentialsException.class)
	public ResponseEntity<AuthErrorResponse> handleBadCredentials(BadCredentialsException e) {
		return new ResponseEntity<>(AuthErrorResponse.of(AuthErrorCode.BAD_CREDENTIALS), HttpStatus.UNAUTHORIZED);
	}

	// a controller re-reading the access token (findUserProfileByJwt) just as it expired
	@ExceptionHandler(JwtException.class)
	public ResponseEntity<AuthErrorResponse> handleJwt(JwtException e) {
		AuthErrorCode code = e instanceof ExpiredJwtException ? AuthErrorCode.TOKEN_EXPIRED : AuthErrorCode.TOKEN_INVALID;
		return new ResponseEntity<>(AuthErrorResponse.of(code), HttpStatus.UNAUTHORIZED);
	}

	// a profile photo or product image over spring.servlet.multipart.max-file-size (5 MB, see ECommerceApplication)
	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiResponse> handleUploadTooLarge(MaxUploadSizeExceededException e) {
		return new ResponseEntity<>(new ApiResponse("This file is too large. Please choose one under 5 MB.", false),
				HttpStatus.PAYLOAD_TOO_LARGE);
	}

	// Razorpay rejected a call (bad keys, unknown payment id, amount under ₹1, ...): show its reason
	@ExceptionHandler(RazorpayException.class)
	public ResponseEntity<ApiResponse> handleRazorpay(RazorpayException e) {
		return new ResponseEntity<>(new ApiResponse("Payment error: " + e.getMessage(), false), HttpStatus.BAD_GATEWAY);
	}

	// e.g. deleting a product that is still referenced by an order or a cart
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ApiResponse> handleConstraintViolation(DataIntegrityViolationException e) {
		return new ResponseEntity<>(new ApiResponse(
				"This record is still used by other data (for example a product that appears in orders or carts). "
						+ "Set its stock to 0 instead of deleting it.",
				false), HttpStatus.CONFLICT);
	}
}
