package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.ClienteEntidad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClienteJpaRepositorio extends JpaRepository<ClienteEntidad, Long> {
    Optional<ClienteEntidad> findByRucAndActivoTrue(String ruc);

    Optional<ClienteEntidad> findByCodigoAndActivoTrue(String codigo);

    boolean existsByCodigo(String codigo);

    boolean existsByRuc(String ruc);

    boolean existsByCodigoAndIdNot(String codigo, Long id);

    boolean existsByRucAndIdNot(String ruc, Long id);

    boolean existsByIdAndActivoTrue(Long id);

    @Query("select c from ClienteEntidad c where (:buscar is null or lower(c.codigo) like lower(concat('%', :buscar, '%')) or lower(c.razonSocial) like lower(concat('%', :buscar, '%')) or lower(c.ruc) like lower(concat('%', :buscar, '%'))) order by c.razonSocial")
    List<ClienteEntidad> buscar(@Param("buscar") String buscar);
}
