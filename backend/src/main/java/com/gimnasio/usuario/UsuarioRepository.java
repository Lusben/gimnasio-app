package com.gimnasio.usuario;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmailIgnoreCase(String email);

    @Query("SELECT u.id AS id, u.passwordHash AS passwordHash FROM Usuario u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<UsuarioAuthView> findAuthViewByEmailIgnoreCase(String email);

    @Query("SELECT u.passwordHash FROM Usuario u WHERE u.id = :id")
    Optional<String> findPasswordHashById(Long id);

    boolean existsByEmailIgnoreCase(String email);

    // Refresh-session mutations lock the user before locking or updating any refresh-token rows.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Usuario u WHERE u.id = :id")
    Optional<Usuario> findByIdForUpdate(Long id);

    interface UsuarioAuthView {
        Long getId();

        String getPasswordHash();
    }
}
