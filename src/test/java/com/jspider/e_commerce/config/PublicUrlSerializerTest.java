package com.jspider.e_commerce.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jspider.e_commerce.model.Product;

class PublicUrlSerializerTest {

	@AfterEach
	void clearRequest() {
		RequestContextHolder.resetRequestAttributes();
	}

	private static void requestTo(String scheme, String host, int port) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setScheme(scheme);
		request.setServerName(host);
		request.setServerPort(port);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
	}

	@Test
	void uploadedImagePathBecomesAFullUrlOnTheAddressTheRequestUsed() {
		requestTo("http", "localhost", 8181);
		assertEquals("http://localhost:8181/api/products/images/12",
				PublicUrlSerializer.toPublicUrl("/api/products/images/12"));

		requestTo("https", "api.fyndit.in", 443);
		assertEquals("https://api.fyndit.in/api/products/images/12",
				PublicUrlSerializer.toPublicUrl("/api/products/images/12"));
	}

	@Test
	void onlineLinksAndValuesOutsideARequestAreUnchanged() {
		requestTo("http", "localhost", 8181);
		assertEquals("https://example.com/a.jpg", PublicUrlSerializer.toPublicUrl("https://example.com/a.jpg"));
		assertEquals(null, PublicUrlSerializer.toPublicUrl(null));

		RequestContextHolder.resetRequestAttributes();
		assertEquals("/api/products/images/12", PublicUrlSerializer.toPublicUrl("/api/products/images/12"));
	}

	@Test
	void productJsonCarriesTheFullUrl() throws Exception {
		requestTo("http", "localhost", 8181);
		Product product = new Product();
		product.setImageUrl("/api/products/images/12");

		String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(product);

		assertTrue(json.contains("\"imageUrl\":\"http://localhost:8181/api/products/images/12\""), json);
	}
}
