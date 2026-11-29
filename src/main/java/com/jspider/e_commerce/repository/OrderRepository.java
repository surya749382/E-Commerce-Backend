package com.jspider.e_commerce.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.jspider.e_commerce.model.Order;

public interface OrderRepository extends JpaRepository<Order, Long> {
	@Query("SELECT o FROM Order o WHERE o.user.id = :userId AND (o.orderStatus = 'PLACED' OR o.orderStatus = 'CONFIRMED' OR o.orderStatus = 'SHIPPED' OR o.orderStatus = 'DELIVERED')")
	public List<Order> getUsersOrders(@Param("userId") Long userId);
	
	List<Order> findAllByOrderByCreatedAtDesc();

	// admin dashboard / customers
	List<Order> findTop5ByOrderByCreatedAtDesc();

	@Query("SELECT o.orderStatus, COUNT(o) FROM Order o GROUP BY o.orderStatus")
	List<Object[]> countOrdersByStatus();

	@Query("SELECT COALESCE(SUM(o.totalDiscountedPrice), 0) FROM Order o WHERE o.orderStatus IN :statuses")
	Number sumRevenue(@Param("statuses") List<String> statuses);

	@Query("SELECT o.user.userId, COUNT(o) FROM Order o GROUP BY o.user.userId")
	List<Object[]> countOrdersPerUser();

}
