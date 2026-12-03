package pe.hrg.construmet.servicio;
import java.util.ArrayList;
import pe.hrg.construmet.entidad.ClienteEntidad;
import pe.hrg.construmet.repositorio.ClienteJpaRepositorio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import pe.hrg.construmet.entidad.PedidoDetalleEntidad;
import pe.hrg.construmet.repositorio.PedidoDetalleJpaRepositorio;
import pe.hrg.construmet.entidad.PedidoEntidad;
import pe.hrg.construmet.repositorio.PedidoJpaRepositorio;
import pe.hrg.construmet.entidad.ProductoEntidad;
import pe.hrg.construmet.repositorio.ProductoJpaRepositorio;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class PedidoServicio {
    private final PedidoJpaRepositorio pedidos;
    private final PedidoDetalleJpaRepositorio detalles;
    private final ClienteJpaRepositorio clientes;
    private final ProductoJpaRepositorio productos;
    private final ConsultaJpa consulta;

    public PedidoServicio(PedidoJpaRepositorio pedidos, PedidoDetalleJpaRepositorio detalles,
                          ClienteJpaRepositorio clientes, ProductoJpaRepositorio productos, ConsultaJpa consulta) {
        this.pedidos = pedidos;
        this.detalles = detalles;
        this.clientes = clientes;
        this.productos = productos;
        this.consulta = consulta;
    }

    @Transactional
    public PedidoVista crear(CrearPedido comando) {
        if (comando == null || comando.codigo() == null || comando.codigo().isBlank() || comando.idCliente() == null || comando.fechaEmision() == null)
            throw new IllegalArgumentException("Código, cliente y fecha de emisión son obligatorios.");
        if (comando.detalles() == null || comando.detalles().isEmpty())
            throw new IllegalArgumentException("El pedido debe incluir al menos un producto.");
        String codigo = comando.codigo().trim();
        if (codigo.length() > 50) throw new IllegalArgumentException("El código no puede superar 50 caracteres.");
        if (pedidos.existsByCodigo(codigo)) throw new ConflictoNegocioException("Ya existe un pedido con ese código.");
        ClienteEntidad cliente = clientes.findById(comando.idCliente()).filter(ClienteEntidad::isActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un cliente activo con ese id."));

        List<ProductoEntidad> articulos = comando.detalles().stream().map(linea -> {
            if (linea == null || linea.idProducto() == null || linea.cantidad() == null || linea.cantidad().signum() <= 0)
                throw new IllegalArgumentException("Cada línea requiere un producto y una cantidad mayor que cero.");
            if (linea.precioUnitario() != null && linea.precioUnitario().signum() < 0)
                throw new IllegalArgumentException("El precio no puede ser negativo.");
            validarConfiguracion(linea);
            return productos.buscarPorId(linea.idProducto()).filter(ProductoEntidad::isActivo)
                    .orElseThrow(() -> new RecursoNoEncontradoException("No existe producto activo con id " + linea.idProducto() + "."));
        }).toList();

        PedidoEntidad pedido = pedidos.save(PedidoEntidad.crear(codigo, cliente, comando.fechaEmision(),
                comando.fechaRequerimiento(), limpiar(comando.observacion())));
        for (int i = 0; i < comando.detalles().size(); i++) {
            LineaPedido linea = comando.detalles().get(i);
            BigDecimal precio = linea.precioUnitario() == null ? articulos.get(i).getPrecioUnitario() : linea.precioUnitario();
            PedidoDetalleEntidad detalle = detalles.save(PedidoDetalleEntidad.crear(pedido, articulos.get(i), linea.cantidad(), precio,
                    limpiar(linea.descripcionConfiguracion()), linea.llevaComponentesEnsamblaje(), true));
            if (detalle != null) guardarComponentes(detalle.getId(), linea.componentesEnsamblaje());
        }
        return obtener(pedido.getId());
    }

    @Transactional
    public PedidoVista actualizar(Long id, CrearPedido comando) {
        if (comando == null || comando.codigo() == null || comando.codigo().isBlank()
                || comando.idCliente() == null || comando.fechaEmision() == null)
            throw new IllegalArgumentException("Código, cliente y fecha de emisión son obligatorios.");
        if (comando.detalles() == null || comando.detalles().isEmpty())
            throw new IllegalArgumentException("El pedido debe incluir al menos un producto.");

        PedidoEntidad pedido = pedidos.findByIdAndActivoTrue(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe pedido activo con id " + id + "."));
        if (!"REGISTRADO".equalsIgnoreCase(pedido.getEstado()))
            throw new ConflictoNegocioException("Solo se pueden editar pedidos que todavía están en estado REGISTRADO.");
        if (pedido.getDetalles().stream().anyMatch(d -> d.isActivo() && d.getCantidadAtendida().signum() > 0))
            throw new ConflictoNegocioException("No se puede editar el pedido porque ya tiene cantidades atendidas en producción.");

        Long dependencias = consulta.escalar("SELECT ((SELECT COUNT(*) FROM orden_compra WHERE id_pedido=?) + " +
                "(SELECT COUNT(*) FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle WHERE d.id_pedido=?) + " +
                "(SELECT COUNT(*) FROM asignacion_lote_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle WHERE d.id_pedido=?)) AS dependencias",
                Long.class, id, id, id);
        if (dependencias != null && dependencias > 0)
            throw new ConflictoNegocioException("No se puede editar el pedido porque ya está relacionado con órdenes de compra o producción.");

        String codigo = comando.codigo().trim();
        if (codigo.length() > 50) throw new IllegalArgumentException("El código no puede superar 50 caracteres.");
        if (pedidos.existsByCodigoAndIdNot(codigo, id))
            throw new ConflictoNegocioException("Ya existe otro pedido con ese código.");
        if (comando.fechaRequerimiento() != null && comando.fechaRequerimiento().isBefore(comando.fechaEmision()))
            throw new IllegalArgumentException("La fecha requerida no puede ser anterior a la fecha de emisión.");

        ClienteEntidad cliente = clientes.findById(comando.idCliente()).filter(ClienteEntidad::isActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un cliente activo con ese id."));
        List<ProductoEntidad> articulos = comando.detalles().stream().map(linea -> {
            if (linea == null || linea.idProducto() == null || linea.cantidad() == null || linea.cantidad().signum() <= 0)
                throw new IllegalArgumentException("Cada línea requiere un producto y una cantidad mayor que cero.");
            validarConfiguracion(linea);
            return productos.buscarPorId(linea.idProducto()).filter(ProductoEntidad::isActivo)
                    .orElseThrow(() -> new RecursoNoEncontradoException("No existe producto activo con id " + linea.idProducto() + "."));
        }).toList();

        pedido.actualizar(codigo, cliente, comando.fechaEmision(), comando.fechaRequerimiento(), limpiar(comando.observacion()));
        pedido.getDetalles().stream().filter(PedidoDetalleEntidad::isActivo).forEach(PedidoDetalleEntidad::desactivar);
        for (int i = 0; i < comando.detalles().size(); i++) {
            LineaPedido linea = comando.detalles().get(i);
            PedidoDetalleEntidad nuevo = detalles.save(PedidoDetalleEntidad.crear(pedido, articulos.get(i),
                    linea.cantidad(), linea.precioUnitario() == null ? articulos.get(i).getPrecioUnitario() : linea.precioUnitario(),
                    limpiar(linea.descripcionConfiguracion()), linea.llevaComponentesEnsamblaje(), true));
            if (nuevo != null) guardarComponentes(nuevo.getId(), linea.componentesEnsamblaje());
            pedido.getDetalles().add(nuevo);
        }
        return obtener(id);
    }

    @Transactional
    public List<PedidoVista> listar(String estado) {
        // Los registros de despacho de la OMP son la fuente de verdad. Sincroniza
        // antes de filtrar para que un pedido cuyo estado quedó obsoleto aparezca
        // también al solicitar específicamente REGISTRADO/EN_PRODUCCION/COMPLETADA.
        consulta.consultar("SELECT id_pedido FROM pedido WHERE activo=TRUE ORDER BY id_pedido",
                (rs, n) -> rs.getLong("id_pedido")).forEach(this::recalcularAtendidoDesdeDespacho);
        List<PedidoEntidad> resultado = estado == null || estado.isBlank()
                ? pedidos.findByActivoTrueOrderByFechaEmisionDescIdDesc()
                : pedidos.findByActivoTrueAndEstadoOrderByFechaEmisionDescIdDesc(estado.trim().toUpperCase());
        return resultado.stream().map(this::vista).toList();
    }

    @Transactional
    public PedidoVista obtener(Long id) {
        recalcularAtendidoDesdeDespacho(id);
        PedidoEntidad pedido = pedidos.findByIdAndActivoTrue(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe pedido activo con id " + id + "."));
        return vista(pedido);
    }

    /** Recompone cantidades atendidas y estado desde los avances DESPACHO de la OMP. */
    private void recalcularAtendidoDesdeDespacho(Long idPedido) {
        List<DetalleDespacho> detallesPedido = consulta.consultar(
                "SELECT id_detalle,cantidad FROM pedido_detalle WHERE id_pedido=? AND activo=TRUE ORDER BY id_detalle",
                (rs, n) -> new DetalleDespacho(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad")), idPedido);
        if (detallesPedido.isEmpty()) return;

        List<AsignacionDespacho> asignacionesDirectas = consulta.consultar(
                "SELECT a.id_orden,NULL AS id_lote,a.id_detalle,a.cantidad_asignada FROM asignacion_op_pedido a " +
                        "JOIN pedido_detalle d ON d.id_detalle=a.id_detalle WHERE d.id_pedido=? AND d.activo=TRUE ORDER BY a.id_orden,a.id_detalle",
                (rs, n) -> new AsignacionDespacho(rs.getLong("id_orden"), null, rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), idPedido);
        List<AsignacionDespacho> asignacionesLote = consulta.consultar(
                "SELECT l.id_orden,a.id_lote,a.id_detalle,a.cantidad_asignada FROM asignacion_lote_pedido a " +
                        "JOIN lote_produccion l ON l.id_lote=a.id_lote AND l.estado<>'CANCELADO' " +
                        "JOIN pedido_detalle d ON d.id_detalle=a.id_detalle WHERE d.id_pedido=? AND d.activo=TRUE ORDER BY l.id_orden,a.id_lote,a.id_detalle",
                (rs, n) -> new AsignacionDespacho(rs.getLong("id_orden"), rs.getLong("id_lote"), rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), idPedido);
        List<DespachoAcumulado> avances = consulta.consultar(
                "SELECT r.id_orden,r.id_lote,SUM(r.cantidad_procesada) AS cantidad FROM registro_prod_hab r " +
                        "WHERE r.activo=TRUE AND UPPER(r.etapa)='DESPACHO' AND EXISTS (" +
                        "SELECT 1 FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle " +
                        "WHERE a.id_orden=r.id_orden AND d.id_pedido=? AND d.activo=TRUE) " +
                        "GROUP BY r.id_orden,r.id_lote ORDER BY r.id_orden,r.id_lote",
                (rs, n) -> new DespachoAcumulado(rs.getLong("id_orden"), rs.getObject("id_lote", Long.class), rs.getBigDecimal("cantidad")), idPedido);

        Map<GrupoDespacho, List<AsignacionDespacho>> porGrupo = new java.util.HashMap<>();
        asignacionesLote.forEach(a -> porGrupo.computeIfAbsent(new GrupoDespacho(a.idOrden(), a.idLote()), k -> new java.util.ArrayList<>()).add(a));
        Map<Long, List<AsignacionDespacho>> directasPorOrden = new java.util.HashMap<>();
        asignacionesDirectas.forEach(a -> directasPorOrden.computeIfAbsent(a.idOrden(), k -> new java.util.ArrayList<>()).add(a));
        Set<Long> ordenesConLotes = asignacionesLote.stream().map(AsignacionDespacho::idOrden).collect(java.util.stream.Collectors.toSet());
        Map<Long, BigDecimal> atendidoPorDetalle = new java.util.HashMap<>();

        for (DespachoAcumulado avance : avances) {
            List<AsignacionDespacho> destinos;
            if (avance.idLote() == null) {
                // Una OP dividida en lotes no admite un despacho sin lote; si hay
                // un registro manual contradictorio, no lo asignamos dos veces.
                if (ordenesConLotes.contains(avance.idOrden())) continue;
                destinos = directasPorOrden.getOrDefault(avance.idOrden(), List.of());
            } else {
                destinos = porGrupo.getOrDefault(new GrupoDespacho(avance.idOrden(), avance.idLote()), List.of());
            }
            BigDecimal cursor = BigDecimal.ZERO;
            for (AsignacionDespacho destino : destinos) {
                BigDecimal techo = cursor.add(destino.cantidad());
                BigDecimal parte = avance.cantidad().min(techo).subtract(cursor).max(BigDecimal.ZERO);
                if (parte.signum() > 0)
                    atendidoPorDetalle.merge(destino.idDetalle(), parte, BigDecimal::add);
                cursor = techo;
            }
        }

        int iniciadas = 0, completas = 0;
        for (DetalleDespacho detalle : detallesPedido) {
            BigDecimal atendido = atendidoPorDetalle.getOrDefault(detalle.idDetalle(), BigDecimal.ZERO).min(detalle.cantidad());
            if (atendido.signum() > 0) iniciadas++;
            if (atendido.compareTo(detalle.cantidad()) >= 0) completas++;
            consulta.ejecutar("UPDATE pedido_detalle SET cantidad_atendida=? WHERE id_detalle=? AND id_pedido=? AND activo=TRUE",
                    atendido, detalle.idDetalle(), idPedido);
        }

        String estadoActual = consulta.escalar("SELECT estado FROM pedido WHERE id_pedido=? AND activo=TRUE", String.class, idPedido);
        boolean produccionIniciada = consulta.escalar(
                "SELECT COUNT(*) FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle " +
                        "JOIN orden_produccion o ON o.id_orden=a.id_orden WHERE d.id_pedido=? AND d.activo=TRUE AND o.activo=TRUE AND o.estado IN ('EN_PROCESO','COMPLETADA')",
                Integer.class, idPedido) > 0;
        String nuevoEstado = completas >= detallesPedido.size()
                ? "COMPLETADA"
                : (iniciadas > 0 || produccionIniciada || "EN_PRODUCCION".equalsIgnoreCase(estadoActual)
                    ? "EN_PRODUCCION" : "REGISTRADO");
        if (!nuevoEstado.equalsIgnoreCase(estadoActual == null ? "" : estadoActual))
            consulta.ejecutar("UPDATE pedido SET estado=? WHERE id_pedido=? AND activo=TRUE", nuevoEstado, idPedido);
    }

    @Transactional
    public void eliminar(Long id) {
        PedidoEntidad pedido = pedidos.findByIdAndActivoTrue(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un pedido activo con id " + id + "."));
        Long dependencias = consulta.escalar("SELECT ((SELECT COUNT(*) FROM orden_compra WHERE id_pedido=?) + " +
                "(SELECT COUNT(*) FROM orden_produccion WHERE id_pedido=?) + " +
                "(SELECT COUNT(*) FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle WHERE d.id_pedido=?) + " +
                "(SELECT COUNT(*) FROM asignacion_lote_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle WHERE d.id_pedido=?))",
                Long.class, id, id, id, id);
        if (dependencias != null && dependencias > 0)
            throw new ConflictoNegocioException("No se puede desactivar un pedido vinculado a compras u órdenes de producción.");
        pedido.getDetalles().stream().filter(PedidoDetalleEntidad::isActivo).forEach(PedidoDetalleEntidad::desactivar);
        pedido.desactivar();
    }

    private PedidoVista vista(PedidoEntidad x) {
        List<PedidoDetalleEntidad> activas = x.getDetalles().stream().filter(PedidoDetalleEntidad::isActivo).toList();
        List<Long> ids = activas.stream().map(PedidoDetalleEntidad::getId).toList();
        java.util.Map<Long, List<ComponenteLineaVista>> porDetalle = new java.util.HashMap<>();
        if (!ids.isEmpty()) {
            String marcas = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
            consulta.consultar("SELECT c.id_detalle_pedido,c.id_inventario,i.Codigo_Inv AS Codigo_Ens,i.Nombre,i.Tipo_Componente,i.Especificaciones,c.cantidad_por_unidad FROM pedido_detalle_componente_ensamblaje c JOIN inventario i ON i.id_inventario=c.id_inventario AND i.TIP_INV='ENSAMBLAJE' WHERE c.id_detalle_pedido IN (" + marcas + ") ORDER BY c.id_detalle_pedido,i.Nombre",
                    (r, n) -> new ComponentePedidoFila(r.getLong("id_detalle_pedido"), new ComponenteLineaVista(r.getLong("id_inventario"), r.getString("Codigo_Ens"), r.getString("Nombre"), r.getString("Tipo_Componente"), r.getString("Especificaciones"), r.getBigDecimal("cantidad_por_unidad"))), ids.toArray())
                    .forEach(r -> porDetalle.computeIfAbsent(r.idDetalle(), k -> new java.util.ArrayList<>()).add(r.componente()));
        }
        List<LineaVista> lineas = activas.stream()
                .map(d -> new LineaVista(d.getId(), d.getProducto().getId(), d.getProducto().getSku(), d.getProducto().getNombre(),
                        d.getCantidad(), d.getCantidadAtendida(), d.getPrecioUnitario(), d.getDescripcionConfiguracion(),
                        d.isLlevaComponentesEnsamblaje(), d.isConfiguracionEnsamblajeDefinida(), porDetalle.getOrDefault(d.getId(), List.of()))).toList();
        ClienteEntidad cliente = x.getCliente();
        return new PedidoVista(x.getId(), x.getCodigo(), cliente.getId(), cliente.getRazonSocial(), x.getFechaEmision(),
                x.getFechaRequerimiento(), x.getEstado(), x.getObservacion(), lineas);
    }

    private void validarConfiguracion(LineaPedido linea) {
        String descripcion = limpiar(linea.descripcionConfiguracion());
        if (descripcion != null && descripcion.length() > 200)
            throw new IllegalArgumentException("La descripción de configuración no puede superar 200 caracteres.");
        List<ComponenteLinea> componentes = linea.componentesEnsamblaje() == null ? List.of() : linea.componentesEnsamblaje();
        if (linea.llevaComponentesEnsamblaje() && componentes.isEmpty())
            throw new IllegalArgumentException("Agrega al menos un motor, motoreductor o cabezal a la configuración.");
        if (!linea.llevaComponentesEnsamblaje() && !componentes.isEmpty())
            throw new IllegalArgumentException("La configuración marcada sin componentes no puede incluir motores o cabezales.");
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (ComponenteLinea c : componentes) {
            if (c == null || c.idInventarioEnsamblaje() == null || c.cantidadPorUnidad() == null || c.cantidadPorUnidad().signum() <= 0)
                throw new IllegalArgumentException("Cada componente requiere un artículo y una cantidad por unidad mayor que cero.");
            if (c.cantidadPorUnidad().stripTrailingZeros().scale() > 4)
                throw new IllegalArgumentException("La cantidad por unidad admite hasta cuatro decimales.");
            if (!ids.add(c.idInventarioEnsamblaje()))
                throw new IllegalArgumentException("No repitas un componente en la misma configuración.");
            Integer activo = consulta.escalar("SELECT COUNT(*) FROM inventario WHERE id_inventario=? AND TIP_INV='ENSAMBLAJE' AND activo=TRUE", Integer.class, c.idInventarioEnsamblaje());
            if (activo == null || activo == 0)
                throw new RecursoNoEncontradoException("No existe un componente activo con id " + c.idInventarioEnsamblaje() + ".");
        }
    }

    private void guardarComponentes(Long idDetalle, List<ComponenteLinea> componentes) {
        if (componentes == null) return;
        for (ComponenteLinea c : componentes)
            consulta.ejecutar("INSERT INTO pedido_detalle_componente_ensamblaje(id_detalle_pedido,id_inventario,cantidad_por_unidad) VALUES(?,?,?)",
                    idDetalle, c.idInventarioEnsamblaje(), c.cantidadPorUnidad());
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    public record CrearPedido(String codigo, Long idCliente, LocalDate fechaEmision, LocalDate fechaRequerimiento,
                              String observacion, List<LineaPedido> detalles) {
    }

    public record LineaPedido(Long idProducto, BigDecimal cantidad, BigDecimal precioUnitario,
                              String descripcionConfiguracion, boolean llevaComponentesEnsamblaje,
                              List<ComponenteLinea> componentesEnsamblaje) {
        public LineaPedido(Long idProducto, BigDecimal cantidad, BigDecimal precioUnitario) {
            this(idProducto, cantidad, precioUnitario, null, false, List.of());
        }
    }

    public record PedidoVista(Long id, String codigo, Long idCliente, String cliente, LocalDate fechaEmision,
                              LocalDate fechaRequerimiento, String estado, String observacion,
                              List<LineaVista> detalles) {
    }

    public record LineaVista(Long idDetalle, Long idProducto, String codigoSku, String producto, BigDecimal cantidad,
                             BigDecimal cantidadAtendida, BigDecimal precioUnitario, String descripcionConfiguracion,
                             boolean llevaComponentesEnsamblaje, boolean configuracionEnsamblajeDefinida, List<ComponenteLineaVista> componentesEnsamblaje) {
    }

    public record ComponenteLinea(Long idInventarioEnsamblaje, BigDecimal cantidadPorUnidad) { }
    public record ComponenteLineaVista(Long idInventarioEnsamblaje, String codigo, String nombre,
                                       String tipoComponente, String especificaciones, BigDecimal cantidadPorUnidad) { }
    private record ComponentePedidoFila(Long idDetalle, ComponenteLineaVista componente) { }
    private record DetalleDespacho(Long idDetalle, BigDecimal cantidad) { }
    private record AsignacionDespacho(Long idOrden, Long idLote, Long idDetalle, BigDecimal cantidad) { }
    private record DespachoAcumulado(Long idOrden, Long idLote, BigDecimal cantidad) { }
    private record GrupoDespacho(Long idOrden, Long idLote) { }
}
