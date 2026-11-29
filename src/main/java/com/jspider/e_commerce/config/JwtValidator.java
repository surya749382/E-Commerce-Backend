package com.jspider.e_commerce.config;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Reads "Authorization: Bearer &lt;access token&gt;" and, when the token is valid, signs the request in.
 *
 * A missing, expired or invalid token does not end the request here: public endpoints still work,
 * and protected ones are answered with 401 by RestAuthenticationEntryPoint. The reason
 * (TOKEN_EXPIRED / TOKEN_INVALID) is passed along as a request attribute so the client knows to refresh.
 */
public class JwtValidator extends OncePerRequestFilter {

	private final JwtProvider jwtProvider;

	public JwtValidator(JwtProvider jwtProvider) {
		this.jwtProvider = jwtProvider;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		// signup/signin/refresh/logout must work even when the client still sends a stale access token
		return request.getServletPath().startsWith("/auth/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		String header = request.getHeader(JwtConstant.JWT_HEADER);
		String token = JwtProvider.stripBearer(header);

		if (token != null && !token.isEmpty()) {
			try {
				Claims claims = jwtProvider.parseAccessToken(token);

				String email = String.valueOf(claims.get("email"));
				String authorities = String.valueOf(claims.get("authorities"));
				List<GrantedAuthority> auths = AuthorityUtils.commaSeparatedStringToAuthorityList(authorities);

				Authentication authentication = new UsernamePasswordAuthenticationToken(email, null, auths);
				SecurityContextHolder.getContext().setAuthentication(authentication);

			} catch (ExpiredJwtException e) {
				SecurityContextHolder.clearContext();
				request.setAttribute(JwtConstant.AUTH_ERROR_ATTRIBUTE, AuthErrorCode.TOKEN_EXPIRED);
			} catch (JwtException | IllegalArgumentException e) {
				SecurityContextHolder.clearContext();
				request.setAttribute(JwtConstant.AUTH_ERROR_ATTRIBUTE, AuthErrorCode.TOKEN_INVALID);
			}
		}
		filterChain.doFilter(request, response);
	}
}
