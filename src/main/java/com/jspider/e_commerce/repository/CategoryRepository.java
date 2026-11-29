package com.jspider.e_commerce.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.jspider.e_commerce.model.Category;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {

	public Category findByName(String name);


	@Query("Select c from Category c where c.name=:name AND c.parentCategory.name=:parentCategoryName")
	public Category findByNameAndParent(@Param("name") String name, @Param("parentCategoryName") String parentCategoryName );

	// Look up by the parent entity, not its name: "Clothing" exists under both Men and Women,
	// so matching on the parent's name can return the wrong category or several at once.
	public Category findFirstByNameAndParentCategory(String name, Category parentCategory);

	public Category findFirstByNameAndLevel(String name, int level);

}
