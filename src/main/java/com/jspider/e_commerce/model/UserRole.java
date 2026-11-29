package com.jspider.e_commerce.model;

/**
 * Values stored in {@link User#getRole()}. They double as Spring Security
 * authorities, so the "ROLE_" prefix is what makes hasRole("ADMIN") work.
 */
public final class UserRole {

	public static final String CUSTOMER = "ROLE_CUSTOMER";
	public static final String ADMIN = "ROLE_ADMIN";

	private UserRole() {
	}

	/** Older accounts were saved without a role; treat them as customers. */
	public static String of(User user) {
		return ADMIN.equals(user.getRole()) ? ADMIN : CUSTOMER;
	}
}
