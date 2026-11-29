package com.jspider.e_commerce.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.request.UpdateProfileRequest;
import com.jspider.e_commerce.service.ProfilePhotoService;
import com.jspider.e_commerce.service.UserService;


@RestController
@RequestMapping("/api/users")
public class UserController {
	@Autowired
	private UserService userService;
	@Autowired
	private ProfilePhotoService profilePhotoService;


	@GetMapping("/profile")
	public ResponseEntity<User> getUserProfileHandler(@RequestHeader("Authorization") String jwt) throws UserException{

		User user=userService.findUserProfileByJwt(jwt);
		return new ResponseEntity<User>(user,HttpStatus.OK);

	}

	/** Edit profile: {"firstName", "lastName", "mobile"}. Returns the updated user. */
	@PutMapping("/profile")
	public ResponseEntity<User> updateUserProfileHandler(@RequestHeader("Authorization") String jwt,
			@RequestBody UpdateProfileRequest request) throws UserException {

		User user = userService.findUserProfileByJwt(jwt);
		return ResponseEntity.ok(userService.updateProfile(user, request));
	}

	/**
	 * Upload a profile photo as multipart/form-data, field "photo" (JPEG or PNG, up to 5 MB).
	 * It is cropped to passport size (350 x 450). Returns the user with the new photoUpdatedAt.
	 */
	@PutMapping(value = "/profile/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<User> uploadProfilePhotoHandler(@RequestHeader("Authorization") String jwt,
			@RequestParam(value = "photo", required = false) MultipartFile photo) throws UserException {

		User user = userService.findUserProfileByJwt(jwt);
		return ResponseEntity.ok(profilePhotoService.savePhoto(user, photo));
	}

	/**
	 * The signed-in user's photo as image/jpeg, or 404 when there is none.
	 * An &lt;img&gt; tag can't send the access token, so frontends fetch this as a blob.
	 */
	@GetMapping("/profile/photo")
	public ResponseEntity<byte[]> getProfilePhotoHandler(@RequestHeader("Authorization") String jwt) throws UserException {

		User user = userService.findUserProfileByJwt(jwt);
		return profilePhotoService.findPhoto(user)
				.map(photo -> ResponseEntity.ok()
						.contentType(MediaType.parseMediaType(photo.getContentType()))
						// a personal photo: never keep it in shared or browser caches
						.cacheControl(CacheControl.noStore().cachePrivate())
						.body(photo.getData()))
				.orElseGet(() -> ResponseEntity.notFound().build());
	}

	@DeleteMapping("/profile/photo")
	public ResponseEntity<User> deleteProfilePhotoHandler(@RequestHeader("Authorization") String jwt) throws UserException {

		User user = userService.findUserProfileByJwt(jwt);
		return ResponseEntity.ok(profilePhotoService.deletePhoto(user));
	}
}
