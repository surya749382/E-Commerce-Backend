package com.jspider.e_commerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.jspider.e_commerce.exception.ProductException;
import com.jspider.e_commerce.repository.ProductImageRepository;
import com.jspider.e_commerce.repository.ProductRepository;

class ProductImageServiceTest {

	private ProductImageRepository images;
	private ProductRepository products;
	private ProductImageService service;

	@BeforeEach
	void setUp() {
		images = mock(ProductImageRepository.class);
		products = mock(ProductRepository.class);
		service = new ProductImageService(images, products);
		when(images.existsById(12L)).thenReturn(true);
	}

	@Test
	void uploadedImagesAreStoredAsAPathWhateverTheHost() throws Exception {
		assertEquals("/api/products/images/12", service.toStoredUrl("http://localhost:8181/api/products/images/12"));
		assertEquals("/api/products/images/12", service.toStoredUrl("https://api.fyndit.in/api/products/images/12"));
		assertEquals("/api/products/images/12", service.toStoredUrl(" /api/products/images/12 "));
		assertEquals("/api/products/images/12", service.toStoredUrl("http://localhost:8181/api/products/images/12?v=2"));
	}

	@Test
	void onlineLinksAreStoredAsGiven() throws Exception {
		String link = "https://rukminim1.flixcart.com/image/612/612/kurta.jpeg?q=70";
		assertEquals(link, service.toStoredUrl("  " + link + " "));
		assertEquals("http://example.com/a.png", service.toStoredUrl("http://example.com/a.png"));
	}

	@Test
	void emptyMeansNoImage() throws Exception {
		assertNull(service.toStoredUrl(null));
		assertNull(service.toStoredUrl("   "));
	}

	@Test
	void rejectsMissingUploadsBadLinksAndLinksTooLongForTheColumn() {
		assertTrue(assertThrows(ProductException.class,
				() -> service.toStoredUrl("http://localhost:8181/api/products/images/99")).getMessage().contains("upload it again"));
		assertThrows(ProductException.class, () -> service.toStoredUrl("javascript:alert(1)"));
		assertThrows(ProductException.class, () -> service.toStoredUrl("ftp://example.com/a.png"));
		assertThrows(ProductException.class, () -> service.toStoredUrl("/images/a.png"));
		assertThrows(ProductException.class, () -> service.toStoredUrl("https://example.com/a b.png"));
		assertTrue(assertThrows(ProductException.class,
				() -> service.toStoredUrl("https://example.com/" + "a".repeat(250))).getMessage().contains("too long"));
	}

	@Test
	void cleanupDeletesOnlyOldUploadsThatNoProductUses() {
		when(images.findIdsCreatedBefore(any())).thenReturn(List.of(1L, 2L));
		when(products.existsByImageUrl("/api/products/images/1")).thenReturn(false);
		when(products.existsByImageUrl("/api/products/images/2")).thenReturn(true);

		service.deleteUnusedImages();

		verify(images).deleteById(1L);
		verify(images, never()).deleteById(2L);
	}

	@Test
	void cleanupWithNothingOldDeletesNothing() {
		when(images.findIdsCreatedBefore(any())).thenReturn(List.of());
		service.deleteUnusedImages();
		verify(images, never()).deleteById(anyLong());
	}
}
