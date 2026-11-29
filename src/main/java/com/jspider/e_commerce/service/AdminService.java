package com.jspider.e_commerce.service;

import java.util.List;

import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.response.AdminDashboardResponse;
import com.jspider.e_commerce.response.AdminUserResponse;

public interface AdminService {

	public AdminDashboardResponse getDashboard();

	public List<AdminUserResponse> getAllUsers();

	/** Changes another user's role. Admins can't change their own role (so they can't lock themselves out). */
	public AdminUserResponse updateUserRole(Long userId, String role, String actingAdminEmail) throws UserException;
}
