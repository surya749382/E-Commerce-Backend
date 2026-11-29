package com.jspider.e_commerce.service;

import java.awt.image.BufferedImage;

import com.jspider.e_commerce.exception.InvalidImageException;

/**
 * Turns an uploaded photo into a passport-size JPEG: 35 x 45 mm (7:9) at 350 x 450 pixels.
 *
 * <ol>
 * <li>Only real JPEG or PNG images are accepted (the file is decoded, not just checked by name).</li>
 * <li>Phone photos are turned upright using their EXIF orientation.</li>
 * <li>The middle of the picture is cropped to 7:9 and scaled to 350 x 450.</li>
 * <li>It is saved as a new JPEG, so EXIF data from the camera (location, device) is dropped.</li>
 * </ol>
 * The shared steps live in ImageTools (also used for product images).
 */
public final class PassportPhoto {

	public static final int WIDTH = 350;
	public static final int HEIGHT = 450;
	public static final String CONTENT_TYPE = "image/jpeg";
	public static final long MAX_UPLOAD_BYTES = ImageTools.MAX_UPLOAD_BYTES;

	/** Smallest 7:9 crop accepted; anything smaller would look blurry when scaled up. */
	private static final int MIN_CROP_WIDTH = 210;
	private static final int MIN_CROP_HEIGHT = 270;
	private static final float JPEG_QUALITY = 0.9f;

	private PassportPhoto() {
	}

	/** @throws InvalidImageException with a message for the user when the upload can't be used */
	public static byte[] fromUpload(byte[] upload) {
		ImageTools.checkUpload(upload, "photo");
		// halve big camera photos first, keeping at least 900 px on the short side
		BufferedImage image = ImageTools.decodeUpright(upload, "photo",
				img -> Math.min(img.getWidth(), img.getHeight()) / 2 >= 900);
		image = cropToPassportRatio(image);
		image = ImageTools.scale(image, WIDTH, HEIGHT);
		return ImageTools.encodeJpeg(image, JPEG_QUALITY);
	}

	static BufferedImage cropToPassportRatio(BufferedImage image) {
		int w = image.getWidth();
		int h = image.getHeight();
		int cropW;
		int cropH;
		if ((long) w * HEIGHT > (long) h * WIDTH) { // wider than 7:9
			cropH = h;
			cropW = (int) Math.round(h * (double) WIDTH / HEIGHT);
		} else {
			cropW = w;
			cropH = (int) Math.round(w * (double) HEIGHT / WIDTH);
		}
		if (cropW < MIN_CROP_WIDTH || cropH < MIN_CROP_HEIGHT) {
			throw new InvalidImageException(
					"This photo is too small. Please use one at least " + WIDTH + " x " + HEIGHT + " pixels.");
		}
		return image.getSubimage((w - cropW) / 2, (h - cropH) / 2, cropW, cropH);
	}
}
