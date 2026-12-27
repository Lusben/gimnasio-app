package com.gimnasio.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "familia_id", nullable = false)
    private UUID familiaId;

    @Column(name = "expira_en", nullable = false)
    private OffsetDateTime expiraEn;

    @Column(name = "revocado_en")
    private OffsetDateTime revocadoEn;

    @Column(name = "reemplazado_por_hash", length = 64)
    private String reemplazadoPorHash;

    @Column(name = "creado_en", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime creadoEn;

    protected RefreshToken() {
    }

    public RefreshToken(Long usuarioId, String tokenHash, UUID familiaId, OffsetDateTime expiraEn) {
        this.usuarioId = usuarioId;
        this.tokenHash = tokenHash;
        this.familiaId = familiaId;
        this.expiraEn = expiraEn;
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getFamiliaId() {
        return familiaId;
    }

    public OffsetDateTime getExpiraEn() {
        return expiraEn;
    }

    public OffsetDateTime getRevocadoEn() {
        return revocadoEn;
    }

    public String getReemplazadoPorHash() {
        return reemplazadoPorHash;
    }

    public OffsetDateTime getCreadoEn() {
        return creadoEn;
    }

    public void revoke(OffsetDateTime when, String replacedByHash) {
        this.revocadoEn = when;
        this.reemplazadoPorHash = replacedByHash;
    }
}
