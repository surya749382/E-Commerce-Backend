package com.jspider.e_commerce.service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.jspider.e_commerce.exception.UserException;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.model.UserRole;
import com.jspider.e_commerce.repository.OrderRepository;
import com.jspider.e_commerce.repository.ProductRepository;
import com.jspider.e_commerce.repository.UserRepository;
import com.jspider.e_commerce.response.AdminDashboardResponse;
import com.jspider.e_commerce.response.AdminUserResponse;

@Service
public class AdminServiceImplementation implements AdminService {

	private static final List<String> PAID_STATUSES = List.of("PLACED", "CONFIRMED", "SHIPPED", "DELIVERED");
	private static final List<String> ALL_STATUSES = List.of("PENDING", "PLACED", "CONFIRMED", "SHIPPED", "DELIVERED",
			"CANCELLED");

	@Autowired
	private ProductRepository productRepository;
	@Autowired
	private OrderRepository orderRepository;
	@Autowired
	private UserRepository userRepository;

	@Override
	public AdminDashboardResponse getDashboard() {
		int threshold = ProductService.LOW_STOCK_THRESHOLD;
		AdminDashboardResponse res = new AdminDashboardResponse();

		res.setTotalProducts(productRepository.count());
		res.setOutOfStockProducts(productRepository.countByQuantityLessThanEqual(0));
		res.setLowStockProducts(productRepository.countByQuantityBetween(1, threshold));
		res.setLowStockThreshold(threshold);
		res.setLowStockItems(productRepository.findTop8ByQuantityLessThanEqualOrderByQuantityAscIdAsc(threshold));

		// every status shows up, even with 0 orders, so the dashboard layout is stable
		Map<String, Long> byStatus = new LinkedHashMap<>();
		ALL_STATUSES.forEach(status -> byStatus.put(status, 0L));
		long totalOrders = 0;
		for (Object[] row : orderRepository.countOrdersByStatus()) {
			String status = row[0] == null ? "PENDING" : row[0].toString();
			long count = ((Number) row[1]).longValue();
			byStatus.merge(status, count, Long::sum);
			totalOrders += count;
		}
		res.setOrdersByStatus(byStatus);
		res.setTotalOrders(totalOrders);
		res.setRevenue(orderRepository.sumRevenue(PAID_STATUSES).longValue());
		res.setRecentOrders(orderRepository.findTop5ByOrderByCreatedAtDesc());

		res.setTotalCustomers(userRepository.count());
		return res;
	}

	@Override
	public List<AdminUserResponse> getAllUsers() {
		Map<Long, Long> orderCounts = new HashMap<>();
		for (Object[] row : orderRepository.countOrdersPerUser()) {
			orderCounts.put((Long) row[0], ((Number) row[1]).longValue());
		}

		return userRepository.findAll(Sort.by("userId").descending()).stream()
				.map(user -> toResponse(user, orderCounts.getOrDefault(user.getUserId(), 0L)))
				.toList();
	}

	@Override
	public AdminUserResponse updateUserRole(Long userId, String role, String actingAdminEmail) throws UserException {
		if (!UserRole.ADMIN.equals(role) && !UserRole.CUSTOMER.equals(role)) {
			throw new UserException("Role must be " + UserRole.ADMIN + " or " + UserRole.CUSTOMER);
		}
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new UserException("User not found with id " + userId));
		if (user.getEmail() != null && user.getEmail().equalsIgnoreCase(actingAdminEmail)) {
			throw new UserException("You can't change your own role");
		}

		user.setRole(role);
		userRepository.save(user);

		long orders = orderRepository.countOrdersPerUser().stream()
				.filter(row -> userId.equals(row[0]))
				.mapToLong(row -> ((Number) row[1]).longValue())
				.sum();
		return toResponse(user, orders);
	}

	private AdminUserResponse toResponse(User user, long orderCount) {
		return new AdminUserResponse(user.getUserId(), user.getFirstName(), user.getLastName(), user.getEmail(),
				user.getMobile(), UserRole.of(user), user.getCreatedAt(), orderCount);
	}
}
