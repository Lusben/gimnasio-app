package com.gimnasio.rutina;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RutinaEjercicioRepository extends JpaRepository<RutinaEjercicio, Long> {

    @Query("SELECT re FROM RutinaEjercicio re JOIN FETCH re.ejercicio WHERE re.rutina.id = :rutinaId ORDER BY re.posicion ASC")
    List<RutinaEjercicio> findWithEjercicioByRutinaId(Long rutinaId);

    @Query("SELECT re FROM RutinaEjercicio re JOIN FETCH re.ejercicio WHERE re.id = :itemId AND re.rutina.id = :rutinaId")
    Optional<RutinaEjercicio> findWithEjercicioByIdAndRutinaId(Long itemId, Long rutinaId);
}
