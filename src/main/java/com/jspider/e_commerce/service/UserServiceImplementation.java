package com.jspider.e_commerce.service;

import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.jspider.e_commerce.config.JwtProvider;
import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.repository.UserRepository;
import com.jspider.e_commerce.request.UpdateProfileRequest;

@Service
public class UserServiceImplementation implements UserService {

	private static final int MAX_NAME_LENGTH = 50;
	// 10 to 15 digits, optionally starting with +, e.g. 9876543210 or +919876543210
	private static final Pattern MOBILE = Pattern.compile("\\+?[0-9]{10,15}");

	@Autowired
	private UserRepository userRepository;
	@Autowired
	private JwtProvider jwtProvider;
	@Override
	public User findUserById(Long userId) throws UserException {
		Optional<User> user = userRepository.findById(userId);
		if(user.isPresent()) {
			return user.get();
		}

		throw new UserException("User not found with id "+ userId);
	}

	@Override
	public User findUserProfileByJwt(String jwt) throws UserException {

		String email = jwtProvider.getEmailFromToken(jwt);

		User user = userRepository.findByEmail(email);
		if(user == null) {
			throw new UserException("User not found with email "+ email);
		}
		return user;
	}

	@Override
	public User updateProfile(User user, UpdateProfileRequest request) throws UserException {
		if (request == null) {
			throw new UserException("Nothing to update");
		}
		String firstName = trim(request.getFirstName());
		String lastName = trim(request.getLastName());
		// people type spaces, dashes and brackets in phone numbers; keep only + and digits
		String mobile = request.getMobile() == null ? "" : request.getMobile().replaceAll("[\\s()\\-]", "");

		if (firstName.isEmpty()) {
			throw new UserException("First name is required");
		}
		if (firstName.length() > MAX_NAME_LENGTH || lastName.length() > MAX_NAME_LENGTH) {
			throw new UserException("Names can be at most " + MAX_NAME_LENGTH + " characters");
		}
		if (!mobile.isEmpty() && !MOBILE.matcher(mobile).matches()) {
			throw new UserException("Please enter a valid mobile number (10 to 15 digits)");
		}

		user.setFirstName(firstName);
		user.setLastName(lastName);
		user.setMobile(mobile.isEmpty() ? null : mobile);
		return userRepository.save(user);
	}

	private static String trim(String value) {
		return value == null ? "" : value.trim();
	}

}
