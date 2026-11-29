package com.jspider.e_commerce.request;

import java.util.HashSet;
import java.util.Set;

import com.jspider.e_commerce.model.Size;

import lombok.Getter;
import lombok.Setter;

/**
 * Body of PUT /api/admin/products/{id}/stock.
 * If sizes are given, the product's total quantity becomes the sum of the size quantities.
 */
@Getter
@Setter
public class StockUpdateRequest {

	private Integer quantity;

	private Set<Size> sizes = new HashSet<>();
}
