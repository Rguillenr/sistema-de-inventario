package pe.hrg.construmet.persistencia;

import pe.hrg.construmet.entidad.CompraEntidad;
import pe.hrg.construmet.entidad.DetalleOrdenCompraEntidad;
import pe.hrg.construmet.entidad.OrdenCompraEntidad;
import pe.hrg.construmet.repositorio.CompraJpaRepositorio;
import pe.hrg.construmet.repositorio.DetalleOrdenCompraJpaRepositorio;
import pe.hrg.construmet.repositorio.OrdenCompraJpaRepositorio;
import pe.hrg.construmet.modelo.CompraRecibida;
import pe.hrg.construmet.modelo.DetalleOrdenCompra;
import pe.hrg.construmet.modelo.OrdenCompra;
import pe.hrg.construmet.modelo.OrdenCompraRepositorio;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class OrdenCompraRepositorioJpa implements OrdenCompraRepositorio {
    private final OrdenCompraJpaRepositorio ordenes;
    private final DetalleOrdenCompraJpaRepositorio detalles;
    private final CompraJpaRepositorio compras;

    public OrdenCompraRepositorioJpa(OrdenCompraJpaRepositorio ordenes,
                                     DetalleOrdenCompraJpaRepositorio detalles,
                                     CompraJpaRepositorio compras) {
        this.ordenes = ordenes;
        this.detalles = detalles;
        this.compras = compras;
    }

    @Override
    public boolean existeCodigo(String codigo) {
        return ordenes.existsByCodigo(codigo);
    }

    @Override
    public boolean existeCodigo(String codigo, Long excluirId) {
        return ordenes.existsByCodigoAndIdNot(codigo, excluirId);
    }

    @Override
    public OrdenCompra guardarOrden(OrdenCompra orden) {
        OrdenCompraEntidad entidad = new OrdenCompraEntidad();
        entidad.setId(orden.id());
        entidad.setIdPedido(orden.idPedido());
        entidad.setIdProveedor(orden.idProveedor());
        entidad.setCodigo(orden.codigo());
        entidad.setFecha(orden.fecha());
        entidad.setEstado(orden.estado());
        entidad.setObservacion(orden.observacion());
        entidad.setActivo(orden.activo());
        entidad.setVersion(orden.version());
        return aDominio(ordenes.save(entidad));
    }

    @Override
    public Optional<OrdenCompra> buscarOrden(Long id) {
        return ordenes.findByIdAndActivoTrue(id).map(this::aDominio);
    }

    @Override
    public List<OrdenCompra> listarPorPedido(Long idPedido) {
        return ordenes.findAllByIdPedidoAndActivoTrueOrderByFechaDesc(idPedido).stream()
                .map(this::aDominio).toList();
    }

    @Override
    public List<OrdenCompra> listarTodas() {
        return ordenes.findAllByActivoTrueOrderByFechaDesc().stream().map(this::aDominio).toList();
    }

    @Override
    public Optional<OrdenCompra> bloquearOrdenActiva(Long id) {
        return ordenes.buscarActivaParaActualizar(id).map(this::aDominio);
    }

    @Override
    public List<DetalleOrdenCompra> buscarDetalles(Long idOrden) {
        return detalles.findAllByIdOrdenCompraOrderByIdAsc(idOrden).stream().map(this::aDominio).toList();
    }

    @Override
    public DetalleOrdenCompra guardarDetalle(DetalleOrdenCompra detalle) {
        DetalleOrdenCompraEntidad entidad = new DetalleOrdenCompraEntidad();
        entidad.setId(detalle.id());
        entidad.setIdOrdenCompra(detalle.idOrdenCompra());
        entidad.setIdInventario(detalle.idInventario() != null ? detalle.idInventario() : detalle.idInventarioEnsamblaje());
        entidad.setCantidadSolicitada(detalle.cantidadSolicitada());
        entidad.setPrecioUnitarioEstimado(detalle.precioUnitarioEstimado());
        entidad.setObservacion(detalle.observacion());
        return aDominio(detalles.save(entidad));
    }

    @Override
    public void eliminarDetalles(Long idOrden) {
        detalles.deleteAllByIdOrdenCompra(idOrden);
    }

    @Override
    public Optional<DetalleOrdenCompra> bloquearDetalle(Long idDetalle, Long idOrden) {
        return detalles.buscarParaRecepcion(idDetalle, idOrden).map(this::aDominio);
    }

    @Override
    public BigDecimal cantidadRecibida(Long idDetalle) {
        BigDecimal cantidad = compras.sumarCantidadActiva(idDetalle);
        return cantidad == null ? BigDecimal.ZERO : cantidad;
    }

    @Override
    public Optional<CompraRecibida> buscarRecepcionPorClave(String claveIdempotencia) {
        return compras.findByClaveIdempotencia(claveIdempotencia).map(this::aDominio);
    }

    @Override
    public CompraRecibida guardarRecepcion(CompraRecibida compra) {
        CompraEntidad entidad = new CompraEntidad();
        entidad.setId(compra.id());
        entidad.setIdDetalleOc(compra.idDetalleOrden());
        entidad.setIdProveedor(compra.idProveedor());
        entidad.setFecha(compra.fecha());
        entidad.setNumeroDocumento(compra.numeroDocumento());
        entidad.setClaveIdempotencia(compra.claveIdempotencia());
        entidad.setCantidad(compra.cantidad());
        entidad.setPrecioUnitario(compra.precioUnitario());
        entidad.setSubtotal(compra.subtotal());
        entidad.setObservacion(compra.observacion());
        entidad.setActivo(compra.activo());
        entidad.setVersion(compra.version());
        return aDominio(compras.save(entidad));
    }

    @Override
    public List<CompraRecibida> buscarRecepciones(Collection<Long> idsDetalle) {
        if (idsDetalle.isEmpty()) {
            return List.of();
        }
        return compras.findAllByIdDetalleOcInAndActivoTrueOrderByFechaDesc(idsDetalle).stream()
                .map(this::aDominio).toList();
    }

    private OrdenCompra aDominio(OrdenCompraEntidad entidad) {
        return new OrdenCompra(entidad.getId(), entidad.getIdPedido(), entidad.getIdProveedor(),
                entidad.getCodigo(), entidad.getFecha(), entidad.getEstado(), entidad.getObservacion(),
                entidad.isActivo(), entidad.getVersion());
    }

    private DetalleOrdenCompra aDominio(DetalleOrdenCompraEntidad entidad) {
        return new DetalleOrdenCompra(entidad.getId(), entidad.getIdOrdenCompra(), entidad.getIdInventario(),
                null, entidad.getCantidadSolicitada(), entidad.getPrecioUnitarioEstimado(), entidad.getObservacion());
    }

    private CompraRecibida aDominio(CompraEntidad entidad) {
        return new CompraRecibida(entidad.getId(), entidad.getIdDetalleOc(), entidad.getIdProveedor(),
                entidad.getFecha(), entidad.getNumeroDocumento(), entidad.getClaveIdempotencia(), entidad.getCantidad(),
                entidad.getPrecioUnitario(), entidad.getSubtotal(), entidad.getObservacion(),
                entidad.isActivo(), entidad.getVersion());
    }
}
