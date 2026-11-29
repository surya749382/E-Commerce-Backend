package com.jspider.e_commerce.exception;

/**
 * An uploaded image can't be used (wrong type, damaged, too small, too large).
 * The message is written for the person uploading; GlobalExceptionHandler returns it as a 400.
 */
public class InvalidImageException extends RuntimeException {

	public InvalidImageException(String message) {
		super(message);
	}
}
