package com.jspider.e_commerce.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.jspider.e_commerce.model.ProductImage;

@Repository
public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

	/** Ids only (no image data) of images uploaded before the cutoff. */
	@Query("select i.id from ProductImage i where i.createdAt < :cutoff")
	List<Long> findIdsCreatedBefore(@Param("cutoff") LocalDateTime cutoff);
}
