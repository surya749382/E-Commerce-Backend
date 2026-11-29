package com.jspider.e_commerce.service;


import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

import com.jspider.e_commerce.exception.ProductException;
import com.jspider.e_commerce.model.Category;
import com.jspider.e_commerce.model.Product;
import com.jspider.e_commerce.model.Size;
import com.jspider.e_commerce.repository.CategoryRepository;
import com.jspider.e_commerce.repository.ProductRepository;
import com.jspider.e_commerce.request.CreateProductRequest;
import com.jspider.e_commerce.request.StockUpdateRequest;

@Service 
public class ProductServiceImplementation implements ProductService {
	@Autowired
	private ProductRepository productRepository;
//	@Autowired
	private UserService userService;
	@Autowired
	private CategoryRepository categoryRepository;
	@Autowired
	private ProductImageService productImageService;

	@Override
	@Transactional
	public Product createProduct(CreateProductRequest req) throws ProductException {
		validateProduct(req);

		Product product = new Product();
		applyProductFields(product, req);
		product.setCreatedAt(LocalDateTime.now());

		return productRepository.save(product);
	}

	@Override
	@Transactional
	public String deleteProduct(Long productId) throws ProductException {
		Product product = findProductById(productId);

		product.getSizes().clear();
		productRepository.delete(product);
		// flush now so a foreign-key failure (product used in an order/cart) is reported here
		productRepository.flush();

		return "Product deleted Successfully";
	}

	@Override
	@Transactional
	public Product UpdateProduct(Long productId, CreateProductRequest req) throws ProductException {
		validateProduct(req);

		Product product = findProductById(productId);
		applyProductFields(product, req);

		return productRepository.save(product);
	}

	@Override
	@Transactional
	public Product updateStock(Long productId, StockUpdateRequest req) throws ProductException {
		Product product = findProductById(productId);
		boolean perSize = req.getSizes() != null && !req.getSizes().isEmpty();

		if (perSize) {
			validateSizes(req.getSizes());
			replaceSizes(product, req.getSizes());
			product.setQuantity(totalOf(req.getSizes()));
		} else {
			if (!product.getSizes().isEmpty()) {
				throw new ProductException("This product tracks stock per size, so update the size quantities");
			}
			if (req.getQuantity() == null || req.getQuantity() < 0) {
				throw new ProductException("Quantity must be 0 or more");
			}
			product.setQuantity(req.getQuantity());
		}

		return productRepository.save(product);
	}

	/** Copies everything from the form onto the product, including its category. */
	private void applyProductFields(Product product, CreateProductRequest req) throws ProductException {
		product.setTitle(req.getTitle().trim());
		product.setBrand(req.getBrand());
		product.setColor(req.getColor());
		product.setDescription(req.getDescription());
		// an online link, or one of our uploaded images (stored as "/api/products/images/{id}")
		product.setImageUrl(productImageService.toStoredUrl(req.getImageUrl()));
		product.setPrice(req.getPrice());
		product.setDiscountedPrice(req.getDiscountedPrice());
		product.setDiscountPercent(
				(int) Math.round((req.getPrice() - req.getDiscountedPrice()) * 100.0 / req.getPrice()));

		Set<Size> sizes = req.getSizes() == null ? new HashSet<>() : req.getSizes();
		replaceSizes(product, sizes);
		// with sizes, total stock is always the sum of the sizes, so the two can't drift apart
		product.setQuantity(sizes.isEmpty() ? req.getQuantity() : totalOf(sizes));

		product.setCategory(resolveCategory(req.getTopLevelCategory(), req.getSecondLevelCategory(),
				req.getThirdLevelCategory()));
	}

	/** Finds the Men > Clothing > shirt style category path, creating any missing levels. */
	private Category resolveCategory(String topName, String secondName, String thirdName) {
		Category top = categoryRepository.findFirstByNameAndLevel(topName.trim(), 1);
		if (top == null) {
			top = categoryRepository.save(newCategory(topName, null, 1));
		}

		Category second = categoryRepository.findFirstByNameAndParentCategory(secondName.trim(), top);
		if (second == null) {
			second = categoryRepository.save(newCategory(secondName, top, 2));
		}

		Category third = categoryRepository.findFirstByNameAndParentCategory(thirdName.trim(), second);
		if (third == null) {
			third = categoryRepository.save(newCategory(thirdName, second, 3));
		}
		return third;
	}

	private Category newCategory(String name, Category parent, int level) {
		Category category = new Category();
		category.setName(name.trim());
		category.setParentCategory(parent);
		category.setLevel(level);
		return category;
	}

	private void replaceSizes(Product product, Set<Size> sizes) {
		product.getSizes().clear();
		for (Size s : sizes) {
			Size copy = new Size();
			copy.setName(s.getName().trim());
			copy.setQuantity(s.getQuantity());
			product.getSizes().add(copy);
		}
	}

	private int totalOf(Set<Size> sizes) {
		return sizes.stream().mapToInt(Size::getQuantity).sum();
	}

	private void validateProduct(CreateProductRequest req) throws ProductException {
		if (req.getTitle() == null || req.getTitle().isBlank()) {
			throw new ProductException("Title is required");
		}
		if (req.getPrice() <= 0) {
			throw new ProductException("Price (MRP) must be greater than 0");
		}
		if (req.getDiscountedPrice() <= 0 || req.getDiscountedPrice() > req.getPrice()) {
			throw new ProductException("Selling price must be more than 0 and not above the MRP");
		}
		if (req.getQuantity() < 0) {
			throw new ProductException("Quantity must be 0 or more");
		}
		if (isBlank(req.getTopLevelCategory()) || isBlank(req.getSecondLevelCategory())
				|| isBlank(req.getThirdLevelCategory())) {
			throw new ProductException("All three category levels are required");
		}
		if (req.getSizes() != null) {
			validateSizes(req.getSizes());
		}
	}

	private void validateSizes(Set<Size> sizes) throws ProductException {
		Set<String> seen = new HashSet<>();
		for (Size s : sizes) {
			if (s.getName() == null || s.getName().isBlank()) {
				throw new ProductException("Every size needs a name");
			}
			if (s.getQuantity() < 0) {
				throw new ProductException("Size " + s.getName() + " can't have negative stock");
			}
			if (!seen.add(s.getName().trim().toUpperCase(Locale.ROOT))) {
				throw new ProductException("Size " + s.getName() + " is listed twice");
			}
		}
	}

	private boolean isBlank(String s) {
		return s == null || s.isBlank();
	}

	@Override
	public Product getAllProductById(Long id) throws ProductException {
		// TODO Auto-generated method stub
		return null;
	}
	
	@Override
	public List<Product> getAllProducts() {
		return productRepository.findAll();
	}

	@Override
	public List<Product> findProductByCategory(String category) {
		
		return null;
	}
	
	@Override
	public Product findProductById(Long productId) throws ProductException {
//		System.out.println("******************************");
		Optional<Product> opt = productRepository.findById(productId);
//		System.out.println("++++++++++++++++++++++++++++++++++++");
		if(opt.isPresent()) {
			return opt.get();
		}
		throw new ProductException("Product not found with id " + productId);
	}

	@Override
	public Page<Product> getAllProduct(String category, List<String> colors, List<String> sizes, Integer minPrice,
			Integer maxPrice, Integer minDiscount, String sort, String stock, Integer pageNumber, Integer pageSize) {

		Pageable pageable = PageRequest.of(pageNumber, pageSize);
		
		
		
		List<Product> products = productRepository.filterProducts(category, minPrice, maxPrice, minDiscount, sort);
		
		
		if (!colors.isEmpty()) {
			products = products.stream()
			        .filter(p -> colors.stream().anyMatch(c -> c.equalsIgnoreCase(p.getColor())))
			        .collect(Collectors.toList());
		
		
		} 

		if(stock!=null) {

			if(stock.equals("in_stock")) {
				products=products.stream().filter(p->p.getQuantity()>0).collect(Collectors.toList());
			}
			else if (stock.equals("out_of_stock")) {
				products=products.stream().filter(p->p.getQuantity()<1).collect(Collectors.toList());				
			}
				
					
		}
		int startIndex = (int) pageable.getOffset();
		int endIndex = Math.min(startIndex + pageable.getPageSize(), products.size());

		List<Product> pageContent = products.subList(startIndex, endIndex);
		Page<Product> filteredProducts = new PageImpl<>(pageContent, pageable, products.size());
	    return filteredProducts; // If color list is empty, do nothing and return all products
		
		
		
	}

	@Override
	public List<Product> recentlyAddedProduct() {

		return productRepository.findTop10ByOrderByCreatedAtDesc();
	}

	private static final int MAX_SEARCH_PAGE_SIZE = 50;
	private static final int MAX_SEARCH_TERMS = 5;
	private static final char LIKE_ESCAPE = '!';

	@Override
	public Page<Product> searchProducts(String query, String sort, Integer pageNumber, Integer pageSize) {
		int page = (pageNumber == null || pageNumber < 0) ? 0 : pageNumber;
		int size = (pageSize == null || pageSize < 1) ? 12 : Math.min(pageSize, MAX_SEARCH_PAGE_SIZE);
		Pageable pageable = PageRequest.of(page, size, searchSort(sort));

		if (query == null || query.isBlank()) {
			return Page.empty(pageable);
		}

		return productRepository.findAll(searchSpecification(query), pageable);
	}

	@Override
	public Page<Product> adminListProducts(String query, String stock, Integer pageNumber, Integer pageSize) {
		int page = (pageNumber == null || pageNumber < 0) ? 0 : pageNumber;
		int size = (pageSize == null || pageSize < 1) ? 20 : Math.min(pageSize, 100);

		Specification<Product> spec = (root, cq, cb) -> cb.conjunction();
		if (query != null && !query.isBlank()) {
			spec = spec.and(searchSpecification(query));
		}

		Sort order = Sort.by("createdAt").descending();
		if ("out".equals(stock)) {
			spec = spec.and((root, cq, cb) -> cb.lessThanOrEqualTo(root.get("quantity"), 0));
		} else if ("low".equals(stock)) {
			spec = spec.and((root, cq, cb) -> cb.between(root.get("quantity"), 1, LOW_STOCK_THRESHOLD));
			order = Sort.by("quantity").ascending();
		} else if ("in".equals(stock)) {
			spec = spec.and((root, cq, cb) -> cb.greaterThan(root.get("quantity"), 0));
		}

		Pageable pageable = PageRequest.of(page, size, order.and(Sort.by("id").descending()));
		return productRepository.findAll(spec, pageable);
	}

	private Sort searchSort(String sort) {
		Sort order;
		if ("price_low".equals(sort)) {
			order = Sort.by("discountedPrice").ascending();
		} else if ("price_high".equals(sort)) {
			order = Sort.by("discountedPrice").descending();
		} else if ("discount".equals(sort)) {
			order = Sort.by("discountPercent").descending();
		} else {
			order = Sort.by("createdAt").descending();
		}
		// tie-breaker so pages don't shuffle items between requests
		return order.and(Sort.by("id").descending());
	}

	/**
	 * Every word in the query must match the start of a word (case-insensitive) in at
	 * least one of: title, brand, description, color, or any level of the category.
	 * So "red shirt" matches a "Cotton Shirt" whose color is "Red", and "shi" matches
	 * "T-Shirt", but "red" does not match "Checkered". Plural words are searched by their
	 * singular form, so "shirts" also finds "Shirt".
	 */
	private Specification<Product> searchSpecification(String query) {
		String[] terms = Arrays.stream(query.trim().toLowerCase(Locale.ROOT).split("\\s+"))
				.limit(MAX_SEARCH_TERMS)
				.map(ProductServiceImplementation::singular)
				.toArray(String[]::new);

		return (root, cq, cb) -> {
			Join<Product, Category> category = root.join("category", JoinType.LEFT);
			Join<Category, Category> parent = category.join("parentCategory", JoinType.LEFT);
			Join<Category, Category> topLevel = parent.join("parentCategory", JoinType.LEFT);

			List<Expression<String>> fields = List.of(
					root.<String>get("title"),
					root.<String>get("brand"),
					root.<String>get("description"),
					root.<String>get("color"),
					category.<String>get("name"),
					parent.<String>get("name"),
					topLevel.<String>get("name"));

			Predicate[] termMatches = new Predicate[terms.length];
			for (int i = 0; i < terms.length; i++) {
				String term = escapeLike(terms[i]);
				// word starts at the beginning of the field, or after a space, hyphen or underscore
				// (category names look like "men_jeans")
				List<String> patterns = List.of(
						term + "%",
						"% " + term + "%",
						"%-" + term + "%",
						"%" + LIKE_ESCAPE + "_" + term + "%");

				termMatches[i] = cb.or(fields.stream()
						.flatMap(field -> patterns.stream()
								.map(pattern -> cb.like(cb.lower(field), pattern, LIKE_ESCAPE)))
						.toArray(Predicate[]::new));
			}
			return cb.and(termMatches);
		};
	}

	// "shirts" -> "shirt", "dresses" -> "dress", "sarees" -> "saree". Terms match the start of
	// a word, and the singular is always a prefix of the plural, so plurals still match too.
	private static String singular(String term) {
		if (term.length() <= 3 || !term.endsWith("s") || term.endsWith("ss")) {
			return term;
		}
		if (term.endsWith("sses") || term.endsWith("xes") || term.endsWith("zes")
				|| term.endsWith("ches") || term.endsWith("shes")) {
			return term.substring(0, term.length() - 2);
		}
		return term.substring(0, term.length() - 1);
	}

	// stop user input like "50%" or "_" from acting as SQL wildcards
	private String escapeLike(String term) {
		return term.replace(String.valueOf(LIKE_ESCAPE), "" + LIKE_ESCAPE + LIKE_ESCAPE)
				.replace("%", LIKE_ESCAPE + "%")
				.replace("_", LIKE_ESCAPE + "_");
	}


}
