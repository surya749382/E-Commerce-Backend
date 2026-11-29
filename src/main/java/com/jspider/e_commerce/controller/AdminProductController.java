package com.jspider.e_commerce.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jspider.e_commerce.exception.ProductException;
import com.jspider.e_commerce.model.Product;
import com.jspider.e_commerce.request.CreateProductRequest;
import com.jspider.e_commerce.request.StockUpdateRequest;
import com.jspider.e_commerce.response.ApiResponse;
import com.jspider.e_commerce.service.ProductService;

// Every route here requires ROLE_ADMIN (see AppConfig)
@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {

	@Autowired
	private ProductService productService;

	// GET /api/admin/products?q=shirt&stock=all|in|low|out&pageNumber=0&pageSize=20
	@GetMapping
	public ResponseEntity<Page<Product>> listProducts(
			@RequestParam(name = "q", required = false) String query,
			@RequestParam(required = false) String stock,
			@RequestParam(defaultValue = "0") Integer pageNumber,
			@RequestParam(defaultValue = "20") Integer pageSize) {
		return new ResponseEntity<>(productService.adminListProducts(query, stock, pageNumber, pageSize), HttpStatus.OK);
	}

	@GetMapping("/{productId}")
	public ResponseEntity<Product> getProduct(@PathVariable Long productId) throws ProductException {
		return new ResponseEntity<>(productService.findProductById(productId), HttpStatus.OK);
	}

	@PostMapping("/")
	public ResponseEntity<Product> createProduct(@RequestBody CreateProductRequest req) throws ProductException {
		Product product = productService.createProduct(req);
		return new ResponseEntity<Product>(product, HttpStatus.CREATED);
	}

	@DeleteMapping("/{productId}/delete")
	public ResponseEntity<ApiResponse> deleteProduct(@PathVariable Long productId) throws ProductException{
		productService.deleteProduct(productId);
		ApiResponse res = new ApiResponse();
		res.setMessage("Product deleted successfully");
		res.setStatus(true);
		return new ResponseEntity<ApiResponse>(res, HttpStatus.OK);

	}

	@GetMapping("/all")
	public ResponseEntity<List<Product>> findAllProduct(){
		List<Product> products= productService.getAllProducts();
		return new ResponseEntity<List<Product>>(products, HttpStatus.OK);

	}

	// Full edit: same body as create (title, prices, sizes, categories, ...)
	@PutMapping("/{productId}/update")
	public ResponseEntity<Product> updateProduct(@RequestBody CreateProductRequest req, @PathVariable Long productId ) throws ProductException{
		Product product = productService.UpdateProduct(productId, req);
		return new ResponseEntity<Product>(product, HttpStatus.OK);

	}

	// Stock only: {"quantity": 25} or {"sizes": [{"name": "M", "quantity": 10}, ...]}
	@PutMapping("/{productId}/stock")
	public ResponseEntity<Product> updateStock(@RequestBody StockUpdateRequest req, @PathVariable Long productId) throws ProductException {
		return new ResponseEntity<>(productService.updateStock(productId, req), HttpStatus.OK);
	}

	@GetMapping("/recent")
	public ResponseEntity<List<Product>> recentlyAddedProduct(){

		List<Product> products = productService.recentlyAddedProduct();

		return new ResponseEntity<List<Product>>(products,HttpStatus.OK);
	}


	@PostMapping("/creates")
	public ResponseEntity<ApiResponse> createMultipleProduct(@RequestBody CreateProductRequest[] reqs) throws ProductException{

		for(CreateProductRequest product:reqs) {
			productService.createProduct(product);
		}

		ApiResponse res=new ApiResponse("products created successfully",true);
		return new ResponseEntity<ApiResponse>(res,HttpStatus.ACCEPTED);
	}
}
