package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.CompraEntidad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface CompraJpaRepositorio extends JpaRepository<CompraEntidad, Long> {
    java.util.Optional<CompraEntidad> findByClaveIdempotencia(String claveIdempotencia);

    @Query("select coalesce(sum(compra.cantidad), 0) from CompraEntidad compra " +
            "where compra.idDetalleOc = :idDetalle and compra.activo = true")
    BigDecimal sumarCantidadActiva(@Param("idDetalle") Long idDetalle);

    List<CompraEntidad> findAllByIdDetalleOcInAndActivoTrueOrderByFechaDesc(Collection<Long> idsDetalle);
}
