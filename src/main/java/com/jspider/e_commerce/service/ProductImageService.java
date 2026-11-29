package com.jspider.e_commerce.service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.jspider.e_commerce.exception.InvalidImageException;
import com.jspider.e_commerce.exception.ProductException;
import com.jspider.e_commerce.model.ProductImage;
import com.jspider.e_commerce.repository.ProductImageRepository;
import com.jspider.e_commerce.repository.ProductRepository;

/**
 * Product images uploaded by admins, and the rules for Product.imageUrl.
 *
 * A product's image is either an online link ("https://...") or an uploaded image. Uploading
 * happens first (the admin form gets back the image's URL), and saving the product then stores
 * that URL like any other link. Uploads that no product ends up using are deleted after a day.
 */
@Service
public class ProductImageService {

	private static final Logger log = LoggerFactory.getLogger(ProductImageService.class);

	/** Uploaded images live here; Product.imageUrl stores this path plus the image id. */
	public static final String PATH_PREFIX = "/api/products/images/";

	/** Matches our own image URL, with or without the host: ".../api/products/images/12". */
	private static final Pattern OWN_IMAGE = Pattern.compile(
			"^(?:https?://[^/\\s]+)?" + Pattern.quote(PATH_PREFIX) + "(\\d{1,18})(?:[?#]\\S*)?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern WEB_LINK = Pattern.compile("^https?://\\S+$", Pattern.CASE_INSENSITIVE);
	/** The image_url column is VARCHAR(255). */
	private static final int MAX_URL_LENGTH = 255;

	private final ProductImageRepository productImageRepository;
	private final ProductRepository productRepository;

	public ProductImageService(ProductImageRepository productImageRepository, ProductRepository productRepository) {
		this.productImageRepository = productImageRepository;
		this.productRepository = productRepository;
	}

	/** Checks, resizes and stores an uploaded image. */
	public ProductImage save(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new InvalidImageException("Please choose an image to upload");
		}
		ProductImageProcessor.ProcessedImage processed;
		try {
			processed = ProductImageProcessor.fromUpload(file.getBytes());
		} catch (IOException e) {
			throw new InvalidImageException("The image couldn't be uploaded. Please try again.");
		}

		ProductImage image = new ProductImage();
		image.setData(processed.data());
		image.setContentType(ProductImageProcessor.CONTENT_TYPE);
		image.setWidth(processed.width());
		image.setHeight(processed.height());
		image.setCreatedAt(LocalDateTime.now());
		return productImageRepository.save(image);
	}

	public Optional<ProductImage> find(Long id) {
		return productImageRepository.findById(id);
	}

	public static String pathOf(ProductImage image) {
		return PATH_PREFIX + image.getId();
	}

	/**
	 * What to store in Product.imageUrl for the image URL sent by the admin form.
	 * <ul>
	 * <li>Our own uploaded image (with any host, e.g. "http://localhost:8181/api/products/images/12"):
	 * stored as "/api/products/images/12", after checking the image exists.</li>
	 * <li>An online image: must be an http(s) link of at most 255 characters; stored as given.</li>
	 * <li>Empty: no image (null).</li>
	 * </ul>
	 */
	public String toStoredUrl(String url) throws ProductException {
		if (url == null || url.isBlank()) {
			return null;
		}
		String value = url.trim();

		Matcher own = OWN_IMAGE.matcher(value);
		if (own.matches()) {
			long id = Long.parseLong(own.group(1));
			if (!productImageRepository.existsById(id)) {
				throw new ProductException("The uploaded image wasn't found. Please upload it again.");
			}
			return PATH_PREFIX + id;
		}
		if (!WEB_LINK.matcher(value).matches()) {
			throw new ProductException("The image must be an uploaded image or a link starting with http:// or https://");
		}
		if (value.length() > MAX_URL_LENGTH) {
			throw new ProductException("This image link is too long (over " + MAX_URL_LENGTH
					+ " characters). Upload the image instead, or use a shorter link.");
		}
		return value;
	}

	/**
	 * Every 6 hours: deletes uploads older than a day that no product uses, e.g. an image uploaded on a
	 * form that was never saved, or one replaced by a newer image.
	 */
	@Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT6H")
	public void deleteUnusedImages() {
		int deleted = 0;
		for (Long id : productImageRepository.findIdsCreatedBefore(LocalDateTime.now().minusDays(1))) {
			if (!productRepository.existsByImageUrl(PATH_PREFIX + id)) {
				productImageRepository.deleteById(id);
				deleted++;
			}
		}
		if (deleted > 0) {
			log.info("Deleted {} product image(s) that no product uses", deleted);
		}
	}
}
