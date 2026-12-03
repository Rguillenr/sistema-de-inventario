package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.DetalleOrdenCompraEntidad;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DetalleOrdenCompraJpaRepositorio extends JpaRepository<DetalleOrdenCompraEntidad, Long> {
    List<DetalleOrdenCompraEntidad> findAllByIdOrdenCompraOrderByIdAsc(Long idOrdenCompra);

    void deleteAllByIdOrdenCompra(Long idOrdenCompra);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select detalle from DetalleOrdenCompraEntidad detalle " +
            "where detalle.id = :id and detalle.idOrdenCompra = :idOrdenCompra")
    Optional<DetalleOrdenCompraEntidad> buscarParaRecepcion(
            @Param("id") Long id, @Param("idOrdenCompra") Long idOrdenCompra);
}
