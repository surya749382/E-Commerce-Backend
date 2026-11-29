package com.jspider.e_commerce.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.jspider.e_commerce.model.RefreshToken;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

	Optional<RefreshToken> findByTokenHash(String tokenHash);

	Optional<RefreshToken> findFirstByPreviousTokenHash(String previousTokenHash);

	/** Removes sessions that can no longer be used (idle-expired, past their lifetime, or logged out). */
	@Transactional
	@Modifying
	@Query("delete from RefreshToken t where t.expiresAt < :now or t.sessionExpiresAt < :now or t.revoked = true")
	int deleteUnusable(@Param("now") Instant now);
}
