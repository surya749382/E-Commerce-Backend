package com.jspider.e_commerce.config;

import java.io.IOException;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

/**
 * Writes a path on this API ("/api/products/images/12") as a full URL
 * ("http://localhost:8181/api/products/images/12"), using the address the request came in on.
 * Full links ("https://...") are written unchanged.
 *
 * The database keeps the short path, so uploaded images keep working when the API moves to
 * another address. Behind a proxy, set server.forward-headers-strategy=framework so the public
 * address is used.
 */
public class PublicUrlSerializer extends JsonSerializer<String> {

	@Override
	public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
		gen.writeString(toPublicUrl(value));
	}

	public static String toPublicUrl(String value) {
		if (value == null || !value.startsWith("/") || RequestContextHolder.getRequestAttributes() == null) {
			return value;
		}
		return ServletUriComponentsBuilder.fromCurrentContextPath().path(value).toUriString();
	}
}
