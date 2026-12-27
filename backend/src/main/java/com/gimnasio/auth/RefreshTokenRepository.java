package com.gimnasio.auth;

import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Query("SELECT rt.usuarioId FROM RefreshToken rt WHERE rt.tokenHash = :tokenHash")
    Optional<Long> findUsuarioIdByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rt FROM RefreshToken rt WHERE rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(String tokenHash);

    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revocadoEn = :revocadoEn WHERE rt.familiaId = :familiaId AND rt.revocadoEn IS NULL")
    int revokeActiveByFamiliaId(UUID familiaId, OffsetDateTime revocadoEn);

    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revocadoEn = :revocadoEn WHERE rt.usuarioId = :usuarioId AND rt.revocadoEn IS NULL")
    int revokeActiveByUsuarioId(Long usuarioId, OffsetDateTime revocadoEn);
}
