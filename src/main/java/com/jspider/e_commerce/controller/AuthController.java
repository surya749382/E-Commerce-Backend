package com.jspider.e_commerce.controller;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jspider.e_commerce.config.AdminBootstrap;
import com.jspider.e_commerce.config.AuthErrorCode;
import com.jspider.e_commerce.config.JwtProvider;
import com.jspider.e_commerce.exception.TokenRefreshException;
import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.model.UserRole;
import com.jspider.e_commerce.repository.UserRepository;
import com.jspider.e_commerce.request.LoginRequest;
import com.jspider.e_commerce.request.RefreshTokenRequest;
import com.jspider.e_commerce.response.ApiResponse;
import com.jspider.e_commerce.response.AuthResponse;
import com.jspider.e_commerce.service.CartService;
import com.jspider.e_commerce.service.RefreshTokenService;
import com.jspider.e_commerce.service.RefreshTokenService.IssuedRefreshToken;

/**
 * Sign-up, sign-in, token refresh and logout. All public (no access token needed).
 * See docs/AUTHENTICATION.md for the full flow.
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

	private final UserRepository userRepository;
	private final JwtProvider jwtProvider;
	private final PasswordEncoder passwordEncoder;
	private final CartService cartService;
	private final AdminBootstrap adminBootstrap;
	private final RefreshTokenService refreshTokenService;

	public AuthController(UserRepository userRepository, JwtProvider jwtProvider, PasswordEncoder passwordEncoder,
			CartService cartService, AdminBootstrap adminBootstrap, RefreshTokenService refreshTokenService) {
		this.userRepository = userRepository;
		this.jwtProvider = jwtProvider;
		this.passwordEncoder = passwordEncoder;
		this.cartService = cartService;
		this.adminBootstrap = adminBootstrap;
		this.refreshTokenService = refreshTokenService;
	}

	@PostMapping("/signup")
	public ResponseEntity<AuthResponse> createUserHandler(@RequestBody User user) throws UserException {

		String email = user.getEmail();

		User isEmailExist = userRepository.findByEmail(email);
		if (isEmailExist != null) {
			throw new UserException("Email is already registered with Another account");
		}

		User createdUser = new User();
		createdUser.setEmail(email);
		createdUser.setPassword(passwordEncoder.encode(user.getPassword()));
		createdUser.setFirstName(user.getFirstName());
		createdUser.setLastName(user.getLastName());
		createdUser.setRole(adminBootstrap.isAdminEmail(email) ? UserRole.ADMIN : UserRole.CUSTOMER);
		createdUser.setCreatedAt(LocalDateTime.now());

		User savedUser = userRepository.save(createdUser);
		cartService.createCart(savedUser);

		IssuedRefreshToken refreshToken = refreshTokenService.createSession(savedUser);
		return new ResponseEntity<>(tokens(refreshToken, "Signup Success"), HttpStatus.CREATED);
	}

	@PostMapping("/signin")
	public ResponseEntity<AuthResponse> loginUserHandler(@RequestBody LoginRequest loginRequest) {

		User user = authenticate(loginRequest.getEmail(), loginRequest.getPassword());

		IssuedRefreshToken refreshToken = refreshTokenService.createSession(user);
		return new ResponseEntity<>(tokens(refreshToken, "Login Success"), HttpStatus.CREATED);
	}

	/**
	 * Swaps a refresh token for a new access token and a new refresh token.
	 * The refresh token sent in stops working. 401 when the session is over (idle for 10 minutes,
	 * logged out, reused or unknown): the client should then show the login screen.
	 */
	@PostMapping("/refresh")
	public ResponseEntity<AuthResponse> refreshTokenHandler(@RequestBody(required = false) RefreshTokenRequest request) {

		IssuedRefreshToken refreshToken;
		try {
			refreshToken = refreshTokenService.rotate(request == null ? null : request.getRefreshToken());
		} catch (OptimisticLockingFailureException e) {
			// another request rotated this session at the same moment; this token is now stale
			throw new TokenRefreshException(AuthErrorCode.REFRESH_TOKEN_INVALID);
		}
		return ResponseEntity.ok(tokens(refreshToken, "Token refreshed"));
	}

	/**
	 * Ends the session the refresh token belongs to. Always 200, so a client can call it without
	 * checking whether the session is still alive. The access token keeps working until it
	 * expires (at most app.jwt.access-token-expiration), so clients also delete it.
	 */
	@PostMapping("/logout")
	public ResponseEntity<ApiResponse> logoutHandler(@RequestBody(required = false) RefreshTokenRequest request) {
		if (request != null) {
			refreshTokenService.revoke(request.getRefreshToken());
		}
		return ResponseEntity.ok(new ApiResponse("Logged out", true));
	}

	private AuthResponse tokens(IssuedRefreshToken refreshToken, String message) {
		long refreshExpiresIn = Math.max(0, Duration.between(Instant.now(), refreshToken.expiresAt()).toSeconds());
		return new AuthResponse(
				jwtProvider.generateAccessToken(refreshToken.user()),
				jwtProvider.getAccessTokenExpiresInSeconds(),
				refreshToken.token(),
				refreshExpiresIn,
				message);
	}

	// the same message for an unknown email and a wrong password, so the form can't be used to find accounts
	private User authenticate(String email, String password) {
		User user = email == null ? null : userRepository.findByEmail(email.trim());
		if (user == null || password == null || user.getPassword() == null
				|| !passwordEncoder.matches(password, user.getPassword())) {
			throw new BadCredentialsException(AuthErrorCode.BAD_CREDENTIALS.getDefaultMessage());
		}
		return user;
	}
}
