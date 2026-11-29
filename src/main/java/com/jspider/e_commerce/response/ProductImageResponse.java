package com.jspider.e_commerce.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.jspider.e_commerce.config.PublicUrlSerializer;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Returned by POST /api/admin/products/images. Put `url` in the product form's image field;
 * it is a full URL such as "http://localhost:8181/api/products/images/12".
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ProductImageResponse {

	private Long id;

	@JsonSerialize(using = PublicUrlSerializer.class)
	private String url;

	private int width;
	private int height;
}
