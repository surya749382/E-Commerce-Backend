package com.jspider.e_commerce.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A user's passport-size profile photo: always a 350 x 450 JPEG (35 x 45 mm at 10 px/mm),
 * produced by PassportPhoto from whatever the user uploaded. Kept apart from User so the image
 * isn't loaded with every order, review or admin list.
 */
@Entity
@Table(name = "user_photos")
@Getter
@Setter
@NoArgsConstructor
public class UserPhoto {

	/** Same value as User.userId: one photo per user. */
	@Id
	private Long userId;

	@Lob
	@Column(nullable = false, columnDefinition = "MEDIUMBLOB")
	private byte[] data;

	@Column(nullable = false, length = 32)
	private String contentType;

	private LocalDateTime updatedAt;

	public UserPhoto(Long userId) {
		this.userId = userId;
	}
}
