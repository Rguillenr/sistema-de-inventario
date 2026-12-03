package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.modelo.CompraRecibida;
import pe.hrg.construmet.modelo.DetalleOrdenCompra;
import pe.hrg.construmet.modelo.OrdenCompra;
import pe.hrg.construmet.modelo.OrdenCompraRepositorio;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class OrdenCompraServicio {
    private static final String BORRADOR = "BORRADOR";
    private static final String ENVIADA = "ENVIADA";
    private static final String PARCIAL = "PARCIAL";
    private static final String COMPLETADA = "COMPLETADA";

    private final OrdenCompraRepositorio repositorio;
    private final CatalogoCompras catalogo;
    private final MovimientoInventarioServicio movimientos;

    public OrdenCompraServicio(OrdenCompraRepositorio repositorio, CatalogoCompras catalogo,
                               MovimientoInventarioServicio movimientos, InventarioEnsamblajeServicio movimientosEnsamblaje) {
        this.repositorio = repositorio;
        this.catalogo = catalogo;
        this.movimientos = movimientos;
    }

    private static void validarComando(CrearOrdenCompraCommand c) {
        if (c == null || c.idProveedor() == null || c.codigo() == null || c.codigo().isBlank() || c.fecha() == null || c.detalles() == null || c.detalles().isEmpty())
            throw new IllegalArgumentException("Pedido, proveedor, código, fecha y al menos un artículo son obligatorios.");
        if (c.codigo().trim().length() > 50)
            throw new IllegalArgumentException("El código no puede superar 50 caracteres.");
        for (var d : c.detalles())
            if (d == null || ((d.idInventario() == null) == (d.idInventarioEnsamblaje() == null)) || d.cantidad() == null || d.cantidad().signum() <= 0 || d.precioEstimado() == null || d.precioEstimado().signum() < 0)
                throw new IllegalArgumentException("Cada línea debe elegir un solo tipo de inventario, indicar cantidad positiva y precio estimado no negativo.");
    }

    private static String limpiar(String x) {
        return x == null || x.isBlank() ? null : x.trim();
    }

    @Transactional
    public OrdenCompraVista crear(CrearOrdenCompraCommand comando) {
        validarComando(comando);
        if (comando.idPedido() != null && !catalogo.pedidoActivo(comando.idPedido())) {
            throw new RecursoNoEncontradoException("No existe un pedido activo con ese id.");
        }
        if (!catalogo.proveedorActivo(comando.idProveedor())) {
            throw new RecursoNoEncontradoException("No existe un proveedor activo con ese id.");
        }
        if (repositorio.existeCodigo(comando.codigo())) {
            throw new ConflictoNegocioException("Ya existe una orden de compra con ese código.");
        }
        validarArticulos(comando.detalles());

        OrdenCompra orden = repositorio.guardarOrden(OrdenCompra.borrador(comando.idPedido(),
                comando.idProveedor(), comando.codigo(), comando.fecha(), comando.observacion()));
        guardarDetalles(orden.id(), comando.detalles());
        return obtener(orden.id());
    }

    @Transactional
    public OrdenCompraVista actualizarBorrador(Long id, CrearOrdenCompraCommand comando) {
        validarComando(comando);
        OrdenCompra orden = repositorio.bloquearOrdenActiva(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la orden de compra " + id + "."));
        if (!BORRADOR.equals(orden.estado()))
            throw new ConflictoNegocioException("Solo se puede modificar una orden de compra en borrador.");
        if (comando.idPedido() != null && !catalogo.pedidoActivo(comando.idPedido()))
            throw new RecursoNoEncontradoException("No existe un pedido activo con ese id.");
        if (!catalogo.proveedorActivo(comando.idProveedor()))
            throw new RecursoNoEncontradoException("No existe un proveedor activo con ese id.");
        String codigo = comando.codigo().trim();
        if (repositorio.existeCodigo(codigo, id))
            throw new ConflictoNegocioException("Ya existe una orden de compra con ese código.");
        validarArticulos(comando.detalles());
        for (var linea : repositorio.buscarDetalles(id))
            if (repositorio.cantidadRecibida(linea.id()).signum() > 0)
                throw new ConflictoNegocioException("No se puede modificar una orden que ya tiene recepciones.");

        repositorio.guardarOrden(orden.actualizarBorrador(comando.idPedido(), comando.idProveedor(), codigo, comando.fecha(), limpiar(comando.observacion())));
        repositorio.eliminarDetalles(id);
        guardarDetalles(id, comando.detalles());
        return obtener(id);
    }

    @Transactional(readOnly = true)
    public OrdenCompraVista obtener(Long id) {
        OrdenCompra orden = repositorio.buscarOrden(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la orden de compra " + id + "."));
        return construirVista(orden);
    }

    @Transactional(readOnly = true)
    public List<OrdenCompraVista> listarPorPedido(Long idPedido) {
        if (!catalogo.pedidoActivo(idPedido)) {
            throw new RecursoNoEncontradoException("No existe un pedido activo con ese id.");
        }
        return repositorio.listarPorPedido(idPedido).stream().map(this::construirVista).toList();
    }

    @Transactional(readOnly = true)
    public List<OrdenCompraVista> listarTodas() {
        return repositorio.listarTodas().stream().map(this::construirVista).toList();
    }

    @Transactional
    public OrdenCompraVista enviar(Long id) {
        OrdenCompra orden = repositorio.bloquearOrdenActiva(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la orden de compra " + id + "."));
        if (!BORRADOR.equals(orden.estado())) {
            throw new ConflictoNegocioException("Solo se puede enviar una orden que esté en borrador.");
        }
        if (repositorio.buscarDetalles(id).isEmpty()) {
            throw new ConflictoNegocioException("No se puede enviar una orden sin artículos.");
        }
        repositorio.guardarOrden(orden.conEstado(ENVIADA));
        return obtener(id);
    }

    @Transactional
    public OrdenCompraOperacion recibir(Long idOrden, Long idDetalle, RegistrarRecepcionCommand comando) {
        OrdenCompra orden = repositorio.bloquearOrdenActiva(idOrden)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la orden de compra " + idOrden + "."));

        var recepcionRepetida = repositorio.buscarRecepcionPorClave(comando.claveIdempotencia());
        if (recepcionRepetida.isPresent()) {
            CompraRecibida anterior = recepcionRepetida.get();
            boolean mismaSolicitud = anterior.idDetalleOrden().equals(idDetalle)
                    && anterior.fecha().equals(comando.fecha())
                    && java.util.Objects.equals(anterior.numeroDocumento(), comando.numeroDocumento())
                    && anterior.cantidad().compareTo(comando.cantidad()) == 0
                    && anterior.precioUnitario().compareTo(comando.precioUnitario()) == 0;
            if (!mismaSolicitud) {
                throw new ConflictoNegocioException("La clave de idempotencia ya se usó para otra recepción.");
            }
            return new OrdenCompraOperacion(construirVista(orden), true);
        }

        if (!ENVIADA.equals(orden.estado()) && !PARCIAL.equals(orden.estado())) {
            throw new ConflictoNegocioException("La orden debe estar enviada y no completada para recibir artículos.");
        }
        DetalleOrdenCompra detalle = repositorio.bloquearDetalle(idDetalle, idOrden)
                .orElseThrow(() -> new RecursoNoEncontradoException("El detalle no pertenece a esta orden."));

        BigDecimal recibido = repositorio.cantidadRecibida(idDetalle);
        BigDecimal pendiente = detalle.cantidadSolicitada().subtract(recibido);
        if (comando.cantidad().compareTo(pendiente) > 0) {
            throw new ConflictoNegocioException("La recepción supera lo pendiente: " + pendiente);
        }

        CompraRecibida compra = repositorio.guardarRecepcion(CompraRecibida.nueva(idDetalle,
                orden.idProveedor(), comando.fecha(), comando.numeroDocumento(), comando.claveIdempotencia(),
                comando.cantidad(), comando.precioUnitario(), comando.observacion()));
        movimientos.registrarEntradaCompra(detalle.idInventario() != null ? detalle.idInventario() : detalle.idInventarioEnsamblaje(), compra.id(), compra.cantidad(), "OC:" + orden.codigo(), compra.observacion());

        List<DetalleOrdenCompra> detalles = repositorio.buscarDetalles(idOrden);
        boolean completada = detalles.stream().allMatch(linea ->
                repositorio.cantidadRecibida(linea.id()).compareTo(linea.cantidadSolicitada()) >= 0);
        repositorio.guardarOrden(orden.conEstado(completada ? COMPLETADA : PARCIAL));
        return new OrdenCompraOperacion(obtener(idOrden), false);
    }

    private OrdenCompraVista construirVista(OrdenCompra orden) {
        List<DetalleOrdenCompra> detalles = repositorio.buscarDetalles(orden.id());
        List<Long> ids = detalles.stream().map(DetalleOrdenCompra::id).toList();
        Map<Long, List<CompraRecibida>> recibos = repositorio.buscarRecepciones(ids).stream()
                .collect(Collectors.groupingBy(CompraRecibida::idDetalleOrden));

        List<OrdenCompraVista.LineaVista> lineas = detalles.stream().map(detalle -> {
            List<CompraRecibida> compras = recibos.getOrDefault(detalle.id(), List.of());
            BigDecimal cantidadRecibida = compras.stream().map(CompraRecibida::cantidad)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            List<OrdenCompraVista.RecepcionVista> historial = compras.stream().map(compra ->
                    new OrdenCompraVista.RecepcionVista(compra.id(), compra.fecha(), compra.numeroDocumento(),
                            compra.cantidad(), compra.precioUnitario(), compra.subtotal(), compra.observacion())).toList();
            return new OrdenCompraVista.LineaVista(detalle.id(), detalle.idInventario() != null ? detalle.idInventario() : detalle.idInventarioEnsamblaje(), null, cantidadRecibida.signum() > 0,
                    detalle.cantidadSolicitada(), cantidadRecibida,
                    detalle.cantidadSolicitada().subtract(cantidadRecibida), detalle.precioUnitarioEstimado(),
                    detalle.observacion(), historial);
        }).toList();

        return new OrdenCompraVista(orden.id(), orden.idPedido(), orden.idProveedor(),
                catalogo.nombreProveedor(orden.idProveedor()), orden.codigo(), orden.fecha(), orden.estado(),
                orden.observacion(), lineas);
    }

    private void validarArticulos(List<CrearOrdenCompraCommand.LineaCommand> lineas) {
        for (var l : lineas) {
            boolean activo = l.idInventario() != null ? catalogo.articuloActivo(l.idInventario()) : catalogo.articuloEnsamblajeActivo(l.idInventarioEnsamblaje());
            if (!activo)
                throw new RecursoNoEncontradoException("No existe un artículo activo en el inventario elegido.");
        }
    }

    private void guardarDetalles(Long id, List<CrearOrdenCompraCommand.LineaCommand> lineas) {
        for (var l : lineas) {
            var detalle = l.idInventario() != null ? DetalleOrdenCompra.nuevo(id, l.idInventario(), l.cantidad(), l.precioEstimado(), limpiar(l.observacion())) : DetalleOrdenCompra.nuevoEnsamblaje(id, l.idInventarioEnsamblaje(), l.cantidad(), l.precioEstimado(), limpiar(l.observacion()));
            repositorio.guardarDetalle(detalle);
        }
    }
}
