package com.jspider.e_commerce.service;

import java.awt.image.BufferedImage;

import com.jspider.e_commerce.exception.InvalidImageException;

/**
 * Prepares an uploaded product image for the store: a real JPEG or PNG, turned upright, scaled down
 * to fit within 1600 x 1600 (never enlarged, shape kept, nothing cropped) and saved as a fresh JPEG.
 * The store's cards crop to their own shape, so the admin's framing is kept as uploaded.
 */
public final class ProductImageProcessor {

	public static final String CONTENT_TYPE = "image/jpeg";
	public static final int MAX_SIDE = 1600;
	public static final int MIN_SIDE = 200;
	private static final float JPEG_QUALITY = 0.85f;

	/** The processed image and its size in pixels. */
	public record ProcessedImage(byte[] data, int width, int height) {
	}

	private ProductImageProcessor() {
	}

	/** @throws InvalidImageException with a message for the admin when the upload can't be used */
	public static ProcessedImage fromUpload(byte[] upload) {
		ImageTools.checkUpload(upload, "image");
		BufferedImage image = ImageTools.decodeUpright(upload, "image",
				img -> Math.max(img.getWidth(), img.getHeight()) / 2 >= MAX_SIDE);

		int w = image.getWidth();
		int h = image.getHeight();
		if (Math.min(w, h) < MIN_SIDE) {
			throw new InvalidImageException(
					"This image is too small. Please use one at least " + MIN_SIDE + " x " + MIN_SIDE + " pixels.");
		}
		if (Math.max(w, h) > MAX_SIDE) {
			double factor = (double) MAX_SIDE / Math.max(w, h);
			w = Math.max(1, (int) Math.round(w * factor));
			h = Math.max(1, (int) Math.round(h * factor));
			image = ImageTools.scale(image, w, h);
		}
		return new ProcessedImage(ImageTools.encodeJpeg(image, JPEG_QUALITY), w, h);
	}
}
