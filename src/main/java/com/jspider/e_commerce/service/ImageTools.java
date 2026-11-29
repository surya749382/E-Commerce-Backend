package com.jspider.e_commerce.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.function.Predicate;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import com.jspider.e_commerce.exception.InvalidImageException;

/**
 * Image handling shared by profile photos (PassportPhoto) and product images (ProductImageProcessor):
 * safe decoding of JPEG/PNG uploads, EXIF orientation, good-quality scaling and JPEG encoding.
 */
final class ImageTools {

	/** Uploads above this are refused (matches spring.servlet.multipart.max-file-size). */
	static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
	/** Refuses absurd dimensions before decoding, so a tiny file can't claim a gigantic image. */
	private static final long MAX_SOURCE_PIXELS = 60_000_000L;

	private ImageTools() {
	}

	/** Size and emptiness checks every upload goes through first. `noun` is "photo" or "image". */
	static void checkUpload(byte[] upload, String noun) {
		if (upload == null || upload.length == 0) {
			throw new InvalidImageException("Please choose " + article(noun) + " " + noun + " to upload");
		}
		if (upload.length > MAX_UPLOAD_BYTES) {
			throw new InvalidImageException("This " + noun + " is too large. Please choose one under 5 MB.");
		}
	}

	/**
	 * Decodes a JPEG or PNG (checked by content, not file name) into an RGB image, turned upright
	 * according to its EXIF orientation. Big images are first halved while `stillTooBig` holds,
	 * which keeps the rotation cheap and gives smoother results than one big downscale later.
	 */
	static BufferedImage decodeUpright(byte[] upload, String noun, Predicate<BufferedImage> stillTooBig) {
		BufferedImage image = decode(upload, noun);
		while (stillTooBig.test(image)) {
			image = resize(image, image.getWidth() / 2, image.getHeight() / 2);
		}
		return applyExifOrientation(image, exifOrientation(upload));
	}

	private static BufferedImage decode(byte[] upload, String noun) {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
			if (!readers.hasNext()) {
				throw unsupported(noun);
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(in, true, true);
				String format = reader.getFormatName().toLowerCase(Locale.ROOT);
				if (!format.equals("jpeg") && !format.equals("png")) {
					throw unsupported(noun);
				}
				if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_SOURCE_PIXELS) {
					throw new InvalidImageException("This " + noun + "'s dimensions are too large. Please use a smaller image.");
				}
				return toRgb(reader.read(0));
			} finally {
				reader.dispose();
			}
		} catch (InvalidImageException e) {
			throw e;
		} catch (IOException | RuntimeException e) {
			// e.g. a truncated file or a CMYK JPEG, which Java's decoder doesn't support
			throw new InvalidImageException(
					"This " + noun + " couldn't be read. Please save it as a standard JPEG or PNG and try again.");
		}
	}

	private static InvalidImageException unsupported(String noun) {
		return new InvalidImageException("Please upload a JPEG or PNG " + noun);
	}

	private static String article(String noun) {
		return "aeiou".indexOf(noun.charAt(0)) >= 0 ? "an" : "a";
	}

	/** RGB without transparency (a transparent PNG background becomes white), as JPEG requires. */
	private static BufferedImage toRgb(BufferedImage source) {
		if (source.getType() == BufferedImage.TYPE_INT_RGB) {
			return source;
		}
		BufferedImage rgb = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = rgb.createGraphics();
		try {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
			g.drawImage(source, 0, 0, null);
		} finally {
			g.dispose();
		}
		return rgb;
	}

	// --- scaling ---

	/** Scales in halving steps, then once more to the exact size, which looks much better than one big jump. */
	static BufferedImage scale(BufferedImage image, int width, int height) {
		while (image.getWidth() / 2 >= width && image.getHeight() / 2 >= height) {
			image = resize(image, image.getWidth() / 2, image.getHeight() / 2);
		}
		return resize(image, width, height);
	}

	private static BufferedImage resize(BufferedImage source, int width, int height) {
		BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = out.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(source, 0, 0, width, height, null);
		} finally {
			g.dispose();
		}
		return out;
	}

	// --- EXIF orientation ---

	/**
	 * Rotates/flips the pixels the way the camera's EXIF orientation says the photo should be shown.
	 * (Browsers apply it automatically when displaying, Java's decoder doesn't.)
	 */
	static BufferedImage applyExifOrientation(BufferedImage image, int orientation) {
		if (orientation < 2 || orientation > 8) {
			return image;
		}
		int w = image.getWidth();
		int h = image.getHeight();
		boolean swap = orientation >= 5; // 5-8 turn the picture by 90 degrees
		int outW = swap ? h : w;
		int outH = swap ? w : h;
		int[] src = image.getRGB(0, 0, w, h, null, 0, w);
		int[] dst = new int[src.length];

		for (int y = 0; y < outH; y++) {
			for (int x = 0; x < outW; x++) {
				int sx;
				int sy;
				switch (orientation) {
				case 2 -> { sx = w - 1 - x; sy = y; }             // mirrored
				case 3 -> { sx = w - 1 - x; sy = h - 1 - y; }     // upside down
				case 4 -> { sx = x; sy = h - 1 - y; }             // mirrored upside down
				case 5 -> { sx = y; sy = x; }                     // transpose
				case 6 -> { sx = y; sy = h - 1 - x; }             // needs 90 degrees clockwise
				case 7 -> { sx = w - 1 - y; sy = h - 1 - x; }     // transverse
				default -> { sx = w - 1 - y; sy = x; }            // 8: needs 90 degrees counter-clockwise
				}
				dst[y * outW + x] = src[sy * w + sx];
			}
		}
		BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB);
		out.setRGB(0, 0, outW, outH, dst, 0, outW);
		return out;
	}

	/** The EXIF orientation (1-8) of a JPEG, or 1 when there is none. */
	static int exifOrientation(byte[] jpeg) {
		if (jpeg.length < 4 || (jpeg[0] & 0xFF) != 0xFF || (jpeg[1] & 0xFF) != 0xD8) {
			return 1;
		}
		int pos = 2;
		while (pos + 4 <= jpeg.length) {
			if ((jpeg[pos] & 0xFF) != 0xFF) {
				return 1;
			}
			int marker = jpeg[pos + 1] & 0xFF;
			if (marker == 0xFF) { // fill byte
				pos++;
				continue;
			}
			if (marker == 0xDA || marker == 0xD9) { // image data starts: no metadata after this
				return 1;
			}
			if (marker == 0x01 || (marker >= 0xD0 && marker <= 0xD8)) { // markers without a length
				pos += 2;
				continue;
			}
			int length = u16(jpeg, pos + 2, false);
			int start = pos + 4;
			int end = pos + 2 + length;
			if (length < 2 || end > jpeg.length) {
				return 1;
			}
			if (marker == 0xE1 && length >= 16 && jpeg[start] == 'E' && jpeg[start + 1] == 'x'
					&& jpeg[start + 2] == 'i' && jpeg[start + 3] == 'f' && jpeg[start + 4] == 0 && jpeg[start + 5] == 0) {
				return orientationFromTiff(jpeg, start + 6, end);
			}
			pos = end;
		}
		return 1;
	}

	private static int orientationFromTiff(byte[] b, int tiff, int end) {
		if (tiff + 8 > end) {
			return 1;
		}
		boolean little;
		if (b[tiff] == 'I' && b[tiff + 1] == 'I') {
			little = true;
		} else if (b[tiff] == 'M' && b[tiff + 1] == 'M') {
			little = false;
		} else {
			return 1;
		}
		long ifdOffset = u32(b, tiff + 4, little);
		if (ifdOffset < 8 || tiff + ifdOffset + 2 > end) {
			return 1;
		}
		int ifd = (int) (tiff + ifdOffset);
		int entries = u16(b, ifd, little);
		for (int i = 0; i < entries; i++) {
			int entry = ifd + 2 + i * 12;
			if (entry + 12 > end) {
				return 1;
			}
			if (u16(b, entry, little) == 0x0112) { // Orientation
				int value = u16(b, entry + 8, little);
				return value >= 1 && value <= 8 ? value : 1;
			}
		}
		return 1;
	}

	private static int u16(byte[] b, int i, boolean little) {
		int b0 = b[i] & 0xFF;
		int b1 = b[i + 1] & 0xFF;
		return little ? (b1 << 8) | b0 : (b0 << 8) | b1;
	}

	private static long u32(byte[] b, int i, boolean little) {
		long hi = u16(b, little ? i + 2 : i, little);
		long lo = u16(b, little ? i : i + 2, little);
		return (hi << 16) | lo;
	}

	// --- encoding ---

	/** A fresh JPEG: nothing from the uploaded file's metadata (GPS, camera) is carried over. */
	static byte[] encodeJpeg(BufferedImage image, float quality) {
		ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
			ImageWriteParam params = writer.getDefaultWriteParam();
			params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			params.setCompressionQuality(quality);
			writer.setOutput(ios);
			writer.write(null, new IIOImage(image, null, null), params);
		} catch (IOException e) {
			throw new InvalidImageException("The image couldn't be saved. Please try again.");
		} finally {
			writer.dispose();
		}
		return out.toByteArray();
	}
}
