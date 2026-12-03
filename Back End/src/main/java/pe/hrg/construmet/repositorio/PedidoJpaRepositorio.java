package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.PedidoEntidad;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PedidoJpaRepositorio extends JpaRepository<PedidoEntidad, Long> {
    boolean existsByCodigo(String codigo);

    boolean existsByCodigoAndIdNot(String codigo, Long id);

    @EntityGraph(attributePaths = {"cliente", "detalles", "detalles.producto", "detalles.producto.inventario"})
    List<PedidoEntidad> findByActivoTrueOrderByFechaEmisionDescIdDesc();

    @EntityGraph(attributePaths = {"cliente", "detalles", "detalles.producto", "detalles.producto.inventario"})
    List<PedidoEntidad> findByActivoTrueAndEstadoOrderByFechaEmisionDescIdDesc(String estado);

    @EntityGraph(attributePaths = {"cliente", "detalles", "detalles.producto", "detalles.producto.inventario"})
    Optional<PedidoEntidad> findByIdAndActivoTrue(Long id);
}
