package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.ProductoDetalleEntidad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductoDetalleJpaRepositorio extends JpaRepository<ProductoDetalleEntidad, Long> {
    List<ProductoDetalleEntidad> findByProducto_IdAndActivoTrueOrderById(Long productoId);
}
