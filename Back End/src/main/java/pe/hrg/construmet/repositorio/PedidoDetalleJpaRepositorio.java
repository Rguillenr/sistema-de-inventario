package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.PedidoDetalleEntidad;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoDetalleJpaRepositorio extends JpaRepository<PedidoDetalleEntidad, Long> {
}
