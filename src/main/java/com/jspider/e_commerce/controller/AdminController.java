package com.jspider.e_commerce.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jspider.e_commerce.config.JwtProvider;
import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.request.RoleUpdateRequest;
import com.jspider.e_commerce.response.AdminDashboardResponse;
import com.jspider.e_commerce.response.AdminUserResponse;
import com.jspider.e_commerce.service.AdminService;

// Every route here requires ROLE_ADMIN (see AppConfig)
@RestController
@RequestMapping("/api/admin")
public class AdminController {

	@Autowired
	private AdminService adminService;
	@Autowired
	private JwtProvider jwtProvider;

	@GetMapping("/dashboard")
	public ResponseEntity<AdminDashboardResponse> dashboard() {
		return new ResponseEntity<>(adminService.getDashboard(), HttpStatus.OK);
	}

	@GetMapping("/users")
	public ResponseEntity<List<AdminUserResponse>> users() {
		return new ResponseEntity<>(adminService.getAllUsers(), HttpStatus.OK);
	}

	@PutMapping("/users/{userId}/role")
	public ResponseEntity<AdminUserResponse> updateRole(@PathVariable Long userId, @RequestBody RoleUpdateRequest req,
			@RequestHeader("Authorization") String jwt) throws UserException {
		String adminEmail = jwtProvider.getEmailFromToken(jwt);
		return new ResponseEntity<>(adminService.updateUserRole(userId, req.getRole(), adminEmail), HttpStatus.OK);
	}
}
