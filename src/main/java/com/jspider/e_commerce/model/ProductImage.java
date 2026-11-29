package com.jspider.e_commerce.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A product image uploaded by an admin, served publicly at /api/products/images/{id}.
 * Products point at it through Product.imageUrl ("/api/products/images/{id}"), exactly like they
 * point at an online image through its link. Images are never changed: a new upload gets a new id,
 * which lets browsers cache them forever.
 */
@Entity
@Table(name = "product_images")
@Getter
@Setter
@NoArgsConstructor
public class ProductImage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Lob
	@Column(nullable = false, columnDefinition = "MEDIUMBLOB")
	private byte[] data;

	@Column(nullable = false, length = 32)
	private String contentType;

	private int width;
	private int height;

	private LocalDateTime createdAt;
}
