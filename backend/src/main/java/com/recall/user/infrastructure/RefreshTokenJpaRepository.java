package com.recall.user.infrastructure;

import com.recall.user.domain.RefreshToken;
import com.recall.user.domain.RefreshTokenRepository;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RefreshTokenJpaRepository extends JpaRepository<RefreshToken, Long>, RefreshTokenRepository {

    @Override
    @Modifying
    @Query("delete from RefreshToken t where t.user.id = :userId and t.expiresAt < :now")
    void purgeExpiredTokens(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Override
    @Modifying
    @Query("delete from RefreshToken t where t.user.id = :userId and t.tokenHash = :tokenHash")
    void revokeToken(@Param("userId") Long userId, @Param("tokenHash") String tokenHash);
}
