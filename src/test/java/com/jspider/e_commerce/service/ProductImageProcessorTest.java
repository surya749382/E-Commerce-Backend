package com.jspider.e_commerce.service;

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
import com.jspider.e_commerce.service.ProductImageProcessor.ProcessedImage;

class ProductImageProcessorTest {

	/** Top half red, bottom half blue. */
	private static byte[] image(int width, int height, String format) throws IOException {
		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setColor(Color.RED);
		g.fillRect(0, 0, width, height / 2);
		g.setColor(Color.BLUE);
		g.fillRect(0, height / 2, width, height - height / 2);
		g.dispose();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, format, out);
		return out.toByteArray();
	}

	private static BufferedImage decode(ProcessedImage processed) throws IOException {
		return ImageIO.read(new ByteArrayInputStream(processed.data()));
	}

	@Test
	void bigImageIsScaledDownToFit1600KeepingItsShape() throws Exception {
		ProcessedImage result = ProductImageProcessor.fromUpload(image(3200, 2000, "jpg"));

		assertEquals(1600, result.width());
		assertEquals(1000, result.height());
		BufferedImage stored = decode(result);
		assertEquals(1600, stored.getWidth());
		assertEquals(1000, stored.getHeight());
		assertEquals(0xFF, result.data()[0] & 0xFF); // JPEG
		assertEquals(0xD8, result.data()[1] & 0xFF);
	}

	@Test
	void portraitIsScaledByItsHeight() throws Exception {
		ProcessedImage result = ProductImageProcessor.fromUpload(image(1200, 2400, "png"));
		assertEquals(800, result.width());
		assertEquals(1600, result.height());
	}

	@Test
	void smallerImagesAreNotEnlargedOrCropped() throws Exception {
		ProcessedImage result = ProductImageProcessor.fromUpload(image(800, 1000, "png"));

		assertEquals(800, result.width());
		assertEquals(1000, result.height());
		BufferedImage stored = decode(result);
		Color top = new Color(stored.getRGB(400, 10));
		Color bottom = new Color(stored.getRGB(400, 990));
		assertTrue(top.getRed() > 200 && top.getBlue() < 60, "top stays red");
		assertTrue(bottom.getBlue() > 200 && bottom.getRed() < 60, "bottom stays blue");
	}

	@Test
	void rejectsTinyImagesAndNonImages() throws Exception {
		byte[] tiny = image(150, 400, "png");
		assertTrue(assertThrows(InvalidImageException.class, () -> ProductImageProcessor.fromUpload(tiny))
				.getMessage().contains("too small"));

		byte[] text = "not an image".getBytes(StandardCharsets.UTF_8);
		assertEquals("Please upload a JPEG or PNG image",
				assertThrows(InvalidImageException.class, () -> ProductImageProcessor.fromUpload(text)).getMessage());

		assertEquals("Please choose an image to upload",
				assertThrows(InvalidImageException.class, () -> ProductImageProcessor.fromUpload(new byte[0])).getMessage());
	}
}
