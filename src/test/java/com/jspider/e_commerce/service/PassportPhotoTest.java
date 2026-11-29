package com.jspider.e_commerce.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.jspider.e_commerce.exception.InvalidImageException;

class PassportPhotoTest {

	/** Left half red, right half blue. */
	private static BufferedImage halves(int width, int height, int type) {
		BufferedImage image = new BufferedImage(width, height, type);
		Graphics2D g = image.createGraphics();
		g.setColor(Color.RED);
		g.fillRect(0, 0, width / 2, height);
		g.setColor(Color.BLUE);
		g.fillRect(width / 2, 0, width - width / 2, height);
		g.dispose();
		return image;
	}

	private static byte[] encode(BufferedImage image, String format) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(ImageIO.write(image, format, out), "no writer for " + format);
		return out.toByteArray();
	}

	private static BufferedImage decode(byte[] bytes) throws IOException {
		return ImageIO.read(new ByteArrayInputStream(bytes));
	}

	/** Inserts an EXIF APP1 segment with the given orientation right after the JPEG's SOI marker. */
	private static byte[] withExifOrientation(byte[] jpeg, int orientation, boolean littleEndian) {
		byte[] tiff = littleEndian
				? new byte[] { 'I', 'I', 0x2A, 0, 8, 0, 0, 0, 1, 0, 0x12, 0x01, 3, 0, 1, 0, 0, 0, (byte) orientation, 0, 0, 0, 0, 0, 0, 0 }
				: new byte[] { 'M', 'M', 0, 0x2A, 0, 0, 0, 8, 0, 1, 0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0 };
		byte[] exifHeader = { 'E', 'x', 'i', 'f', 0, 0 };
		int length = 2 + exifHeader.length + tiff.length;

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(jpeg, 0, 2); // SOI
		out.write(0xFF);
		out.write(0xE1);
		out.write(length >> 8);
		out.write(length & 0xFF);
		out.write(exifHeader, 0, exifHeader.length);
		out.write(tiff, 0, tiff.length);
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	private static boolean isRed(int rgb) {
		Color c = new Color(rgb);
		return c.getRed() > 180 && c.getBlue() < 80;
	}

	private static boolean isBlue(int rgb) {
		Color c = new Color(rgb);
		return c.getBlue() > 180 && c.getRed() < 80;
	}

	@Test
	void landscapeJpegBecomesA350x450PassportJpeg() throws Exception {
		byte[] result = PassportPhoto.fromUpload(encode(halves(1200, 800, BufferedImage.TYPE_INT_RGB), "jpg"));

		BufferedImage photo = decode(result);
		assertEquals(350, photo.getWidth());
		assertEquals(450, photo.getHeight());
		assertEquals(0xFF, result[0] & 0xFF);
		assertEquals(0xD8, result[1] & 0xFF);
		// the middle of a landscape picture is kept: red on the left, blue on the right
		assertTrue(isRed(photo.getRGB(20, 225)));
		assertTrue(isBlue(photo.getRGB(330, 225)));
	}

	@Test
	void largeCameraPhotoIsScaledDown() throws Exception {
		BufferedImage photo = decode(PassportPhoto.fromUpload(encode(halves(4000, 3000, BufferedImage.TYPE_INT_RGB), "jpg")));
		assertEquals(350, photo.getWidth());
		assertEquals(450, photo.getHeight());
	}

	@Test
	void transparentPngGetsAWhiteBackground() throws Exception {
		BufferedImage png = new BufferedImage(700, 900, BufferedImage.TYPE_INT_ARGB); // fully transparent
		BufferedImage photo = decode(PassportPhoto.fromUpload(encode(png, "png")));

		assertEquals(350, photo.getWidth());
		Color corner = new Color(photo.getRGB(5, 5));
		assertTrue(corner.getRed() > 240 && corner.getGreen() > 240 && corner.getBlue() > 240);
	}

	@Test
	void exifOrientationIsRead() throws Exception {
		byte[] jpeg = encode(halves(40, 30, BufferedImage.TYPE_INT_RGB), "jpg");
		assertEquals(1, ImageTools.exifOrientation(jpeg));
		for (int orientation = 1; orientation <= 8; orientation++) {
			assertEquals(orientation, ImageTools.exifOrientation(withExifOrientation(jpeg, orientation, false)));
			assertEquals(orientation, ImageTools.exifOrientation(withExifOrientation(jpeg, orientation, true)));
		}
	}

	@Test
	void sidewaysPhonePhotoIsTurnedUpright() throws Exception {
		// stored landscape with "rotate 90 degrees clockwise to view" (orientation 6), like most phone portraits
		byte[] upload = withExifOrientation(encode(halves(800, 600, BufferedImage.TYPE_INT_RGB), "jpg"), 6, false);

		BufferedImage photo = decode(PassportPhoto.fromUpload(upload));

		// after turning clockwise, the stored left (red) half is on top and the right (blue) half at the bottom
		assertTrue(isRed(photo.getRGB(175, 20)), "top should be red");
		assertTrue(isBlue(photo.getRGB(175, 430)), "bottom should be blue");
	}

	@Test
	void everyOrientationProducesTheExpectedPixels() {
		// 2 x 1 image: A B
		BufferedImage image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
		int a = 0x111111;
		int b = 0x222222;
		image.setRGB(0, 0, a);
		image.setRGB(1, 0, b);

		assertArrayEquals(new int[] { b, a }, pixels(ImageTools.applyExifOrientation(image, 2)));
		assertArrayEquals(new int[] { b, a }, pixels(ImageTools.applyExifOrientation(image, 3)));
		assertArrayEquals(new int[] { a, b }, pixels(ImageTools.applyExifOrientation(image, 4)));
		assertArrayEquals(new int[] { a, b }, pixels(ImageTools.applyExifOrientation(image, 5))); // column: A over B
		assertArrayEquals(new int[] { a, b }, pixels(ImageTools.applyExifOrientation(image, 6))); // clockwise: A on top
		assertArrayEquals(new int[] { b, a }, pixels(ImageTools.applyExifOrientation(image, 7)));
		assertArrayEquals(new int[] { b, a }, pixels(ImageTools.applyExifOrientation(image, 8))); // counter-clockwise: B on top
		assertEquals(1, ImageTools.applyExifOrientation(image, 6).getWidth());
		assertEquals(2, ImageTools.applyExifOrientation(image, 6).getHeight());
	}

	private static int[] pixels(BufferedImage image) {
		int[] rgb = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		for (int i = 0; i < rgb.length; i++) {
			rgb[i] &= 0xFFFFFF;
		}
		return rgb;
	}

	@Test
	void rejectsFilesThatAreNotJpegOrPng() throws Exception {
		InvalidImageException notImage = assertThrows(InvalidImageException.class,
				() -> PassportPhoto.fromUpload("<html>not a photo</html>".getBytes(StandardCharsets.UTF_8)));
		assertEquals("Please upload a JPEG or PNG photo", notImage.getMessage());

		byte[] gif = encode(halves(700, 900, BufferedImage.TYPE_INT_RGB), "gif");
		assertEquals("Please upload a JPEG or PNG photo",
				assertThrows(InvalidImageException.class, () -> PassportPhoto.fromUpload(gif)).getMessage());
	}

	@Test
	void rejectsTruncatedJpeg() throws Exception {
		byte[] jpeg = encode(halves(700, 900, BufferedImage.TYPE_INT_RGB), "jpg");
		byte[] truncated = java.util.Arrays.copyOf(jpeg, 200);
		assertThrows(InvalidImageException.class, () -> PassportPhoto.fromUpload(truncated));
	}

	@Test
	void rejectsTinyEmptyAndHugeUploads() throws Exception {
		byte[] tiny = encode(halves(150, 150, BufferedImage.TYPE_INT_RGB), "png");
		assertTrue(assertThrows(InvalidImageException.class, () -> PassportPhoto.fromUpload(tiny)).getMessage().contains("too small"));
		assertThrows(InvalidImageException.class, () -> PassportPhoto.fromUpload(new byte[0]));
		assertTrue(assertThrows(InvalidImageException.class,
				() -> PassportPhoto.fromUpload(new byte[(int) PassportPhoto.MAX_UPLOAD_BYTES + 1])).getMessage().contains("5 MB"));
	}
}
