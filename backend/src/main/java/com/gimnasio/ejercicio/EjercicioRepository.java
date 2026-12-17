package com.gimnasio.ejercicio;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EjercicioRepository extends JpaRepository<Ejercicio, Long> {

    @Query("SELECT e FROM Ejercicio e WHERE e.usuarioId IS NULL OR e.usuarioId = :usuarioId ORDER BY e.id ASC")
    List<Ejercicio> findVisibleForUser(Long usuarioId);

    @Query("SELECT e FROM Ejercicio e WHERE e.id = :id AND (e.usuarioId IS NULL OR e.usuarioId = :usuarioId)")
    Optional<Ejercicio> findVisibleByIdForUser(Long id, Long usuarioId);
}
