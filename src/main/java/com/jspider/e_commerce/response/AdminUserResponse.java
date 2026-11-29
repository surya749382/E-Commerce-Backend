package com.jspider.e_commerce.response;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One row of the admin Customers table. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AdminUserResponse {

	private Long userId;
	private String firstName;
	private String lastName;
	private String email;
	private String mobile;
	private String role;
	private LocalDateTime createdAt;
	private long orderCount;
}
