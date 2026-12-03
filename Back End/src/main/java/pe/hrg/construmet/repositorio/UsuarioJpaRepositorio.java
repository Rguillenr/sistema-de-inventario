package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.UsuarioEntidad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsuarioJpaRepositorio extends JpaRepository<UsuarioEntidad, Long> {
    long countByActivoTrue();
    Optional<UsuarioEntidad> findByNombreUsuarioIgnoreCase(String nombreUsuario);

    boolean existsByNombreUsuarioIgnoreCase(String nombreUsuario);

    boolean existsByNombreUsuarioIgnoreCaseAndIdNot(String nombreUsuario, Long id);

    boolean existsByTrabajador_Id(Long idTrabajador);

    boolean existsByTrabajador_IdAndIdNot(Long idTrabajador, Long idUsuario);

    List<UsuarioEntidad> findAllByOrderByNombreUsuarioAsc();
}
