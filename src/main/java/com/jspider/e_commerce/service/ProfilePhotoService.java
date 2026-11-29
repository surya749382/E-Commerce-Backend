package com.jspider.e_commerce.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.model.UserPhoto;
import com.jspider.e_commerce.repository.UserPhotoRepository;
import com.jspider.e_commerce.repository.UserRepository;

/** Upload, read and remove a user's passport-size profile photo. */
@Service
public class ProfilePhotoService {

	private final UserPhotoRepository userPhotoRepository;
	private final UserRepository userRepository;

	public ProfilePhotoService(UserPhotoRepository userPhotoRepository, UserRepository userRepository) {
		this.userPhotoRepository = userPhotoRepository;
		this.userRepository = userRepository;
	}

	/** Crops the upload to passport size, stores it, and returns the user with the new photoUpdatedAt. */
	@Transactional(rollbackFor = UserException.class)
	public User savePhoto(User user, MultipartFile file) throws UserException {
		if (file == null || file.isEmpty()) {
			throw new UserException("Please choose a photo to upload");
		}
		byte[] jpeg;
		try {
			jpeg = PassportPhoto.fromUpload(file.getBytes());
		} catch (IOException e) {
			throw new UserException("The photo couldn't be uploaded. Please try again.");
		}

		// millisecond precision survives the database round trip, so the value clients see stays the same
		LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
		UserPhoto photo = userPhotoRepository.findById(user.getUserId()).orElseGet(() -> new UserPhoto(user.getUserId()));
		photo.setData(jpeg);
		photo.setContentType(PassportPhoto.CONTENT_TYPE);
		photo.setUpdatedAt(now);
		userPhotoRepository.save(photo);

		user.setPhotoUpdatedAt(now);
		return userRepository.save(user);
	}

	@Transactional
	public User deletePhoto(User user) {
		if (userPhotoRepository.existsById(user.getUserId())) {
			userPhotoRepository.deleteById(user.getUserId());
		}
		user.setPhotoUpdatedAt(null);
		return userRepository.save(user);
	}

	public Optional<UserPhoto> findPhoto(User user) {
		return userPhotoRepository.findById(user.getUserId());
	}
}
