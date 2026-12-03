package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.OrdenCompraEntidad;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrdenCompraJpaRepositorio extends JpaRepository<OrdenCompraEntidad, Long> {
    boolean existsByCodigo(String codigo);

    boolean existsByCodigoAndIdNot(String codigo, Long id);

    Optional<OrdenCompraEntidad> findByIdAndActivoTrue(Long id);

    List<OrdenCompraEntidad> findAllByIdPedidoAndActivoTrueOrderByFechaDesc(Long idPedido);

    List<OrdenCompraEntidad> findAllByActivoTrueOrderByFechaDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select orden from OrdenCompraEntidad orden where orden.id = :id and orden.activo = true")
    Optional<OrdenCompraEntidad> buscarActivaParaActualizar(@Param("id") Long id);
}
