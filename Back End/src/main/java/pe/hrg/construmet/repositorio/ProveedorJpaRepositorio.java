package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.ProveedorEntidad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProveedorJpaRepositorio extends JpaRepository<ProveedorEntidad, Long> {
    boolean existsByRuc(String ruc);

    boolean existsByRucAndIdNot(String ruc, Long id);

    boolean existsByIdAndActivoTrue(Long id);

    @Query("select p from ProveedorEntidad p where (:buscar is null or lower(p.razonSocial) like lower(concat('%', :buscar, '%')) or lower(p.ruc) like lower(concat('%', :buscar, '%')) or lower(p.rubro) like lower(concat('%', :buscar, '%')) or lower(p.contacto) like lower(concat('%', :buscar, '%'))) order by p.razonSocial")
    List<ProveedorEntidad> buscar(@Param("buscar") String buscar);
}
