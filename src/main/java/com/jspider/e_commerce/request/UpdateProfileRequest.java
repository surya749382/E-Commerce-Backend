package com.jspider.e_commerce.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Body of PUT /api/users/profile. The email can't be changed here: it is the sign-in name
 * and is inside every access token.
 */
@NoArgsConstructor
@Getter
@Setter
public class UpdateProfileRequest {

	private String firstName;
	private String lastName;
	private String mobile;

}
