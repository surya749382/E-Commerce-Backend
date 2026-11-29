package com.jspider.e_commerce.config;

import java.util.Collections;
import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class AppConfig {

	/**
	 * The stores allowed to call this API (React on 3000, Angular on 4000, the deployed site).
	 * PaymentController also uses this list to send shoppers back to the store they paid from.
	 */
	public static final List<String> FRONTEND_ORIGINS = List.of(
			"http://localhost:3000",
			"http://localhost:4000",
			"https://fyndit-topaz.vercel.app/");

	/**
	 * Stateless token security: every /api call carries an access token (JwtValidator checks it),
	 * and a missing or expired one gets a JSON 401 (RestAuthenticationEntryPoint).
	 *
	 * HTTP Basic and form login are turned off: they would let a client call the API with a
	 * password on every request, skipping the short-lived tokens and the 10-minute idle logout.
	 */
	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProvider jwtProvider,
			RestAuthenticationEntryPoint authenticationEntryPoint) throws Exception {
		http
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers("/auth/**").permitAll()
						.requestMatchers(HttpMethod.GET, "/api/products/**").permitAll()
						.requestMatchers("/api/admin/**").hasRole("ADMIN")
						.requestMatchers("/api/**").authenticated()
						.anyRequest().permitAll())
				.addFilterBefore(new JwtValidator(jwtProvider), UsernamePasswordAuthenticationFilter.class)
				.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(authenticationEntryPoint))
				.csrf(csrf -> csrf.disable())
				.cors(cors -> cors.configurationSource(corsConfigurationSource()))
				.httpBasic(basic -> basic.disable())
				.formLogin(form -> form.disable());
		return http.build();
	}

	private CorsConfigurationSource corsConfigurationSource() {
		return request -> {
			CorsConfiguration cfg = new CorsConfiguration();
			cfg.setAllowedOrigins(FRONTEND_ORIGINS);
			cfg.setAllowedMethods(Collections.singletonList("*"));
			cfg.setAllowCredentials(true);
			cfg.setAllowedHeaders(Collections.singletonList("*"));
			cfg.setExposedHeaders(Collections.singletonList("Authorization"));
			cfg.setMaxAge(3600L);
			return cfg;
		};
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

}
