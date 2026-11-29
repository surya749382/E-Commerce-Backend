package com.jspider.e_commerce.config;

public class JwtConstant {

	/**
	 * Development signing key, used when app.jwt.secret is not set (see {@link JwtProperties}).
	 * Set app.jwt.secret in application.properties for any real deployment.
	 */
	public static final String SECRET_KEY = "dfghjklkjhdfghjhgdfghjkjhgfdfghjhgfxcvbnmgfghjklkjhghjklkjhg";

	public static final String JWT_HEADER = "Authorization";

	public static final String BEARER_PREFIX = "Bearer ";

	/** Request attribute JwtValidator sets when a token was sent but rejected; read by RestAuthenticationEntryPoint. */
	public static final String AUTH_ERROR_ATTRIBUTE = "auth.error";

}
