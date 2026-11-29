package com.jspider.e_commerce.controller;

import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.jspider.e_commerce.model.ProductImage;
import com.jspider.e_commerce.response.ProductImageResponse;
import com.jspider.e_commerce.service.ProductImageService;

/**
 * Product images uploaded from the admin panel (the other choice being an online image link).
 * See docs/PRODUCT-IMAGES.md.
 */
@RestController
public class ProductImageController {

	private final ProductImageService productImageService;

	public ProductImageController(ProductImageService productImageService) {
		this.productImageService = productImageService;
	}

	/**
	 * Admin only (everything under /api/admin needs ROLE_ADMIN). multipart/form-data with the file in
	 * field "image": JPEG or PNG up to 5 MB. Returns the image's URL to put in the product form.
	 */
	@PostMapping(value = "/api/admin/products/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<ProductImageResponse> uploadImage(
			@RequestParam(value = "image", required = false) MultipartFile image) {

		ProductImage saved = productImageService.save(image);
		return new ResponseEntity<>(new ProductImageResponse(saved.getId(), ProductImageService.pathOf(saved),
				saved.getWidth(), saved.getHeight()), HttpStatus.CREATED);
	}

	/**
	 * Public, like the rest of GET /api/products/**, so a plain &lt;img src&gt; works everywhere in the store.
	 * An image never changes after upload (a new upload gets a new id), so browsers may cache it for a year.
	 */
	@GetMapping("/api/products/images/{imageId}")
	public ResponseEntity<byte[]> getImage(@PathVariable Long imageId) {
		return productImageService.find(imageId)
				.map(image -> ResponseEntity.ok()
						.contentType(MediaType.parseMediaType(image.getContentType()))
						.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
						.body(image.getData()))
				.orElseGet(() -> ResponseEntity.notFound().build());
	}
}
