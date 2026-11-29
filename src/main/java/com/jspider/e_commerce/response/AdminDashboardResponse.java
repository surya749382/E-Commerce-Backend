package com.jspider.e_commerce.response;

import java.util.List;
import java.util.Map;

import com.jspider.e_commerce.model.Order;
import com.jspider.e_commerce.model.Product;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminDashboardResponse {

	private long totalProducts;
	private long outOfStockProducts;
	private long lowStockProducts;
	private int lowStockThreshold;

	private long totalOrders;
	/** Sum of totalDiscountedPrice over paid orders (PLACED, CONFIRMED, SHIPPED, DELIVERED). */
	private long revenue;
	private Map<String, Long> ordersByStatus;

	private long totalCustomers;

	private List<Order> recentOrders;
	private List<Product> lowStockItems;
}
