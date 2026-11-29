package com.jspider.e_commerce.request;

import lombok.Getter;
import lombok.Setter;

/** Body of PUT /api/admin/users/{userId}/role — role is "ROLE_ADMIN" or "ROLE_CUSTOMER". */
@Getter
@Setter
public class RoleUpdateRequest {

	private String role;
}
