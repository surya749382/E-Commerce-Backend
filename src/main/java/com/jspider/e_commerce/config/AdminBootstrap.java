package com.jspider.e_commerce.config;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.model.UserRole;
import com.jspider.e_commerce.repository.UserRepository;

/**
 * Gives admin access to the emails listed in app.admin.emails (comma-separated).
 * Existing accounts are promoted on startup; new signups with those emails start as admin.
 * After that, admins can promote other users from the admin panel's Customers page.
 */
@Component
public class AdminBootstrap implements CommandLineRunner {

	private final UserRepository userRepository;
	private final Set<String> adminEmails;

	public AdminBootstrap(UserRepository userRepository, @Value("${app.admin.emails:}") String adminEmails) {
		this.userRepository = userRepository;
		this.adminEmails = Arrays.stream(adminEmails.split(","))
				.map(email -> email.trim().toLowerCase(Locale.ROOT))
				.filter(email -> !email.isEmpty())
				.collect(Collectors.toSet());
	}

	public boolean isAdminEmail(String email) {
		return email != null && adminEmails.contains(email.trim().toLowerCase(Locale.ROOT));
	}

	@Override
	public void run(String... args) {
		for (String email : adminEmails) {
			User user = userRepository.findByEmail(email);
			if (user != null && !UserRole.ADMIN.equals(user.getRole())) {
				user.setRole(UserRole.ADMIN);
				userRepository.save(user);
				System.out.println("Granted admin access to " + email + " (log in again to get an admin token)");
			}
		}
	}
}
