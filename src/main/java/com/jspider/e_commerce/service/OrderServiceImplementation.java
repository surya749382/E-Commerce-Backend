package com.jspider.e_commerce.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jspider.e_commerce.exception.OrderException;
import com.jspider.e_commerce.model.Address;
import com.jspider.e_commerce.model.Cart;
import com.jspider.e_commerce.model.CartItem;
import com.jspider.e_commerce.model.Order;
import com.jspider.e_commerce.model.OrderItem;
import com.jspider.e_commerce.model.Product;
import com.jspider.e_commerce.model.Size;
import com.jspider.e_commerce.model.User;
import com.jspider.e_commerce.repository.AddressRepository;
import com.jspider.e_commerce.repository.CartRepository;
import com.jspider.e_commerce.repository.OrderItemRepository;
import com.jspider.e_commerce.repository.OrderRepository;
import com.jspider.e_commerce.repository.ProductRepository;
import com.jspider.e_commerce.repository.UserRepository;

import lombok.AllArgsConstructor;

@Service
public class OrderServiceImplementation implements OrderService{
	@Autowired
	private OrderRepository orderRepository;
	@Autowired
	private CartService cartService;
	@Autowired
	private AddressRepository addressRepository;
	@Autowired
	private UserRepository userRepository;
	@Autowired
	private OrderItemService orderItemService;
	@Autowired
	private OrderItemRepository orderItemRepository;
	@Autowired
	private ProductRepository productRepository;
	
	@Override
	public Order createOrder(User user, Address shippingAddress) {
		shippingAddress.setUser(user);
		Address address= addressRepository.save(shippingAddress);
		user.getAddresses().add(address);
		userRepository.save(user);
		
		Cart cart=cartService.findUserCart(user.getUserId());
		List<OrderItem> orderItems=new ArrayList<>();
		
		for(CartItem item: cart.getCartItems()) {
			OrderItem orderItem=new OrderItem();
			
			orderItem.setPrice(item.getPrice());
			orderItem.setProduct(item.getProduct());
			orderItem.setQuantity(item.getQuantity());
			orderItem.setSize(item.getSize());
			orderItem.setUserId(item.getUserId());
			orderItem.setDiscountedPrice(item.getDiscountedPrice());
			
			
			OrderItem createdOrderItem=orderItemRepository.save(orderItem);
			
			orderItems.add(createdOrderItem);
		}
		
		
		Order createdOrder=new Order();
		createdOrder.setUser(user);
		createdOrder.setOrderItems(orderItems);
		createdOrder.setTotalPrice(cart.getTotalPrice());
		createdOrder.setTotalDiscountedPrice(cart.getTotalDiscountedPrice());
		createdOrder.setDiscount(cart.getDiscount());
		createdOrder.setTotalItem(cart.getTotalItem());
		
		createdOrder.setShippingAddress(address);
		createdOrder.setOrderDate(LocalDateTime.now());
//		createdOrder.setOrderStatus(OrderStatus.PENDING);
		createdOrder.setOrderStatus("PENDING");
//		createdOrder.getPaymentDetails().setStatus(PaymentStatus.PENDING);
		createdOrder.getPaymentDetails().setStatus("PENDING");

		createdOrder.setCreatedAt(LocalDateTime.now());
		
		Order savedOrder=orderRepository.save(createdOrder);
		
		for(OrderItem item:orderItems) {
			item.setOrder(savedOrder);
			orderItemRepository.save(item);
		}
		
		return savedOrder;
	}

	/*
	 * Stock rule: an order takes its items out of stock exactly once, the first time it
	 * becomes PLACED (paid), CONFIRMED, SHIPPED or DELIVERED. Cancelling or deleting an
	 * order that hasn't been delivered puts the items back. Order.stockDeducted records
	 * which side of that line the order is on, so repeated clicks never double-count.
	 */

	@Override
	@Transactional
	public Order placedOrder(Long orderId) throws OrderException {
		Order order=findOrderById(orderId);
		order.setOrderStatus("PLACED");
		order.getPaymentDetails().setStatus("COMPLETED");
		deductStock(order);

		return orderRepository.save(order);
	}

	@Override
	@Transactional
	public Order confirmedOrder(Long orderId) throws OrderException {
		return moveTo(orderId, "CONFIRMED");
	}

	@Override
	@Transactional
	public Order shippedOrder(Long orderId) throws OrderException {
		return moveTo(orderId, "SHIPPED");
	}

	@Override
	@Transactional
	public Order deliveredOrder(Long orderId) throws OrderException {
		Order order = moveTo(orderId, "DELIVERED");
		order.setDeliveryDate(LocalDateTime.now());
		return orderRepository.save(order);
	}

	@Override
	@Transactional
	public Order cancledOrder(Long orderId) throws OrderException {
		Order order=findOrderById(orderId);
		if ("DELIVERED".equals(order.getOrderStatus())) {
			throw new OrderException("A delivered order can't be cancelled");
		}
		order.setOrderStatus("CANCELLED");
		restoreStock(order);
		return orderRepository.save(order);
	}

	private Order moveTo(Long orderId, String status) throws OrderException {
		Order order = findOrderById(orderId);
		String current = order.getOrderStatus();
		if ("CANCELLED".equals(current) || ("DELIVERED".equals(current) && !"DELIVERED".equals(status))) {
			throw new OrderException("Order is already " + current.toLowerCase() + " and can't be marked "
					+ status.toLowerCase());
		}
		order.setOrderStatus(status);
		deductStock(order);
		return orderRepository.save(order);
	}

	private void deductStock(Order order) {
		if (Boolean.TRUE.equals(order.getStockDeducted())) {
			return;
		}
		adjustStock(order, -1);
		order.setStockDeducted(true);
	}

	private void restoreStock(Order order) {
		if (!Boolean.TRUE.equals(order.getStockDeducted())) {
			return;
		}
		adjustStock(order, +1);
		order.setStockDeducted(false);
	}

	/** direction -1 takes items out of stock, +1 puts them back. Never goes below 0. */
	private void adjustStock(Order order, int direction) {
		for (OrderItem item : order.getOrderItems()) {
			Product product = item.getProduct();
			if (product == null) {
				continue;
			}
			int change = direction * item.getQuantity();
			product.setQuantity(Math.max(0, product.getQuantity() + change));

			if (item.getSize() != null) {
				for (Size size : product.getSizes()) {
					if (item.getSize().equalsIgnoreCase(size.getName())) {
						size.setQuantity(Math.max(0, size.getQuantity() + change));
					}
				}
			}
			productRepository.save(product);
		}
	}

	@Override
	public Order findOrderById(Long orderId) throws OrderException {
		Optional<Order> opt=orderRepository.findById(orderId);
		
		if(opt.isPresent()) {
			return opt.get();
		}
		throw new OrderException("order not exist with id "+orderId);
	}

	@Override
	public List<Order> usersOrderHistory(Long userId) {
		List<Order> orders=orderRepository.getUsersOrders(userId);
		return orders;
	}

	@Override
	public List<Order> getAllOrders() {
		
		return orderRepository.findAllByOrderByCreatedAtDesc();
	}

	@Override
	@Transactional
	public void deleteOrder(Long orderId) throws OrderException {
		Order order =findOrderById(orderId);
		// an order that never reached the customer shouldn't keep its items out of stock
		if (!"DELIVERED".equals(order.getOrderStatus())) {
			restoreStock(order);
		}
		orderRepository.delete(order);
	}
}
