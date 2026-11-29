package com.jspider.e_commerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.jspider.e_commerce.config.JwtProvider;
import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.repository.UserRepository;
import com.jspider.e_commerce.request.UpdateProfileRequest;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UpdateProfileTest {

	@Mock
	private UserRepository userRepository;
	@Mock
	private JwtProvider jwtProvider;
	@InjectMocks
	private UserServiceImplementation userService;

	private User user;

	@BeforeEach
	void setUp() {
		when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
		user = new User();
		user.setEmail("shopper@example.com");
		user.setFirstName("Old");
	}

	private static UpdateProfileRequest request(String first, String last, String mobile) {
		UpdateProfileRequest request = new UpdateProfileRequest();
		request.setFirstName(first);
		request.setLastName(last);
		request.setMobile(mobile);
		return request;
	}

	@Test
	void updatesNamesAndCleansUpTheMobileNumber() throws Exception {
		User saved = userService.updateProfile(user, request("  Asha ", " Rao ", "+91 98765-43210"));

		assertEquals("Asha", saved.getFirstName());
		assertEquals("Rao", saved.getLastName());
		assertEquals("+919876543210", saved.getMobile());
		assertEquals("shopper@example.com", saved.getEmail());
	}

	@Test
	void emptyMobileClearsIt() throws Exception {
		user.setMobile("9876543210");
		assertNull(userService.updateProfile(user, request("Asha", "", "  ")).getMobile());
	}

	@Test
	void rejectsInvalidInput() {
		assertEquals("First name is required",
				assertThrows(UserException.class, () -> userService.updateProfile(user, request(" ", "Rao", null))).getMessage());
		assertThrows(UserException.class, () -> userService.updateProfile(user, request("Asha", "Rao", "12345")));
		assertThrows(UserException.class, () -> userService.updateProfile(user, request("Asha", "Rao", "98765abcde")));
		assertThrows(UserException.class, () -> userService.updateProfile(user, request("A".repeat(51), "Rao", null)));
		assertThrows(UserException.class, () -> userService.updateProfile(user, null));
		assertEquals("Old", user.getFirstName()); // nothing was changed
	}
}
