package pe.hrg.construmet.modelo;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrdenCompraRepositorio {
    boolean existeCodigo(String codigo);

    boolean existeCodigo(String codigo, Long excluirId);

    OrdenCompra guardarOrden(OrdenCompra orden);

    Optional<OrdenCompra> buscarOrden(Long id);

    List<OrdenCompra> listarPorPedido(Long idPedido);

    List<OrdenCompra> listarTodas();

    Optional<OrdenCompra> bloquearOrdenActiva(Long id);

    List<DetalleOrdenCompra> buscarDetalles(Long idOrden);

    DetalleOrdenCompra guardarDetalle(DetalleOrdenCompra detalle);

    void eliminarDetalles(Long idOrden);

    Optional<DetalleOrdenCompra> bloquearDetalle(Long idDetalle, Long idOrden);

    BigDecimal cantidadRecibida(Long idDetalle);

    Optional<CompraRecibida> buscarRecepcionPorClave(String claveIdempotencia);

    CompraRecibida guardarRecepcion(CompraRecibida compra);

    List<CompraRecibida> buscarRecepciones(Collection<Long> idsDetalle);
}
