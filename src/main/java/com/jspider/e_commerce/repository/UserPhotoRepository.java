package com.jspider.e_commerce.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.jspider.e_commerce.model.UserPhoto;

@Repository
public interface UserPhotoRepository extends JpaRepository<UserPhoto, Long> {
}
