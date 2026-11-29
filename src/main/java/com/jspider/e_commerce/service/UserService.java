package com.jspider.e_commerce.service;

import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.request.UpdateProfileRequest;

public interface UserService {


	public User findUserById(Long userId) throws UserException;

	public User findUserProfileByJwt(String jwt) throws UserException;

	/** Changes the user's name and mobile number (not the email). */
	public User updateProfile(User user, UpdateProfileRequest request) throws UserException;


}
