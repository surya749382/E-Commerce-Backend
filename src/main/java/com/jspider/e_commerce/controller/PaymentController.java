package com.jspider.e_commerce.controller;

import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jspider.e_commerce.config.AppConfig;
import com.jspider.e_commerce.exception.OrderException;
import com.jspider.e_commerce.model.Order;
import com.jspider.e_commerce.repository.OrderRepository;
import com.jspider.e_commerce.response.ApiResponse;
import com.jspider.e_commerce.response.PaymentLinkResponse;
import com.jspider.e_commerce.service.OrderService;
import com.jspider.e_commerce.service.UserService;
import com.razorpay.Payment;
import com.razorpay.PaymentLink;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;

@RestController
@RequestMapping("/api")
public class PaymentController {

	@Value("${razorpay.api.key}") 
	private String apiKey;
	
	@Value("${razorpay.api.secret}") 
	private String apiSecret;
	
	@Autowired
	private OrderService orderService;
	@Autowired
	private UserService userService;
	@Autowired
	private OrderRepository orderRepository;
	
	// Where Razorpay sends the shopper after paying, when the request doesn't say which store it came from.
	private static final String DEFAULT_FRONTEND = "http://localhost:3000";

	/**
	 * The store that started the payment (React on :3000, Angular on :4000, or the deployed site),
	 * taken from the request's Origin header. Only origins the API already allows (CORS) are used,
	 * so the callback can't be pointed at some other site.
	 */
	private String frontendUrl(String origin) {
		if (origin != null) {
			String requested = stripTrailingSlash(origin.trim());
			for (String allowed : AppConfig.FRONTEND_ORIGINS) {
				if (stripTrailingSlash(allowed).equalsIgnoreCase(requested)) {
					return requested;
				}
			}
		}
		return DEFAULT_FRONTEND;
	}

	private static String stripTrailingSlash(String url) {
		return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
	}

	@PostMapping("/payments/{orderId}")
	public ResponseEntity<PaymentLinkResponse> createPaymentLink(@PathVariable Long orderId,
			@RequestHeader("Authorization") String jwt,
			@RequestHeader(value = "Origin", required = false) String origin) throws OrderException, RazorpayException {

		// never log the API secret: anyone who can read the logs could take payments as the store
		Order order = orderService.findOrderById(orderId);
		try {
			RazorpayClient razorpay = new RazorpayClient(apiKey, apiSecret);
			JSONObject paymentLinkRequest = new  JSONObject();
			paymentLinkRequest.put("amount", order.getTotalDiscountedPrice()*100);
			paymentLinkRequest.put("currency", "INR");
			
			
			
			JSONObject customer = new JSONObject();
			customer.put("name", order.getUser().getFirstName());
			customer.put("email", order.getUser().getEmail());
			paymentLinkRequest.put("customer", customer);
			
			JSONObject notify = new JSONObject();
			notify.put("sms", true);
			notify.put("email", true);
			paymentLinkRequest.put("notify",notify);
			
			// back to whichever store started the payment; it reads razorpay_payment_id from the URL
			paymentLinkRequest.put("callback_url", frontendUrl(origin) + "/payments/" + orderId);
			paymentLinkRequest.put("callback_method", "get");
			PaymentLink payment = razorpay.paymentLink.create(paymentLinkRequest);
			String paymentLinkId = payment.get("id");
			String paymentLinkUrl = payment.get("short_url");

			PaymentLinkResponse res = new PaymentLinkResponse();
			res.setPayment_link_id(paymentLinkId);
			res.setPayment_link_url(paymentLinkUrl);
			return new ResponseEntity<PaymentLinkResponse>(res, HttpStatus.CREATED);
			
			
			
		} catch (Exception e) {
			throw new RazorpayException(e.getMessage());
		}	 
		
	}
	
	
	@GetMapping("/payments")
	public ResponseEntity<ApiResponse> redirect(@RequestParam(name="payment_id") String paymentId, @RequestParam(name="order_id")Long orderId) throws OrderException, RazorpayException{
		
		
		Order order = orderService.findOrderById(orderId);
		RazorpayClient razorpay = new RazorpayClient(apiKey, apiSecret);
		
//		System.out.println("payment id " + paymentId);
//		System.out.println("order id " + orderId);

		
		try {
			// payment_id is the pay_... id Razorpay adds to the callback URL (razorpay_payment_id),
			// not the plink_... payment link id
			Payment payment = razorpay.payments.fetch(paymentId);
			String status = String.valueOf((Object) payment.get("status"));

			// Razorpay's status for a completed payment is "captured" (payment links capture automatically)
			if ("captured".equals(status)) {
				order.getPaymentDetails().setPaymentId(paymentId);
				orderRepository.save(order);
				// marks PLACED + payment COMPLETED and takes the items out of stock (once)
				orderService.placedOrder(orderId);
				return new ResponseEntity<>(new ApiResponse("Payment received. Your order is placed.", true),
						HttpStatus.ACCEPTED);
			}

			return new ResponseEntity<>(
					new ApiResponse("The payment hasn't gone through (status: " + status + "). Your order wasn't placed.",
							false),
					HttpStatus.ACCEPTED);

		} catch (Exception e) {
			throw new RazorpayException(e.getMessage());
		}
	}
	
}
