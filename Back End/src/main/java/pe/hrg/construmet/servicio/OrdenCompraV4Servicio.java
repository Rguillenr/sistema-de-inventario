package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Flujo de compra y recepción parcial; toda recepción actualiza el kardex en la misma transacción. */
@Service
public class OrdenCompraV4Servicio {
    private final ConsultaJpa db;
    private final MovimientoInventarioServicio movimientos;

    public OrdenCompraV4Servicio(ConsultaJpa db, MovimientoInventarioServicio movimientos) {
        this.db = db;
        this.movimientos = movimientos;
    }

    @Transactional(readOnly = true)
    public List<OrdenCompraVista> listarTodas() {
        return db.consultar("SELECT id_orden_compra FROM orden_compra ORDER BY fecha DESC,id_orden_compra DESC",
                (r, n) -> r.getLong("id_orden_compra")).stream().map(this::obtener).toList();
    }

    @Transactional(readOnly = true)
    public List<OrdenCompraVista> listarPorPedido(Long idPedido) { return List.of(); }

    @Transactional
    public OrdenCompraVista crear(CrearOrdenCompraCommand c) {
        validar(c);
        if (existe("SELECT COUNT(*) FROM orden_compra WHERE codigo=?", c.codigo().trim()))
            throw new ConflictoNegocioException("Ya existe ese código de orden de compra.");
        validarProveedor(c.idProveedor());
        validarArticulos(c.detalles());
        long id = db.insertar("INSERT INTO orden_compra(id_proveedor,codigo,fecha,estado,observacion) VALUES(?,?,?,'BORRADOR',?)",
                c.idProveedor(), c.codigo().trim(), c.fecha(), limpiar(c.observacion()));
        guardarDetalles(id, c.detalles());
        return obtener(id);
    }

    @Transactional
    public OrdenCompraVista actualizarBorrador(Long id, CrearOrdenCompraCommand c) {
        validar(c);
        if (!"BORRADOR".equals(estado(id, true))) throw new ConflictoNegocioException("Solo se puede editar una orden en borrador.");
        if (existe("SELECT COUNT(*) FROM compras r JOIN detalle_orden_compra d ON d.id_detalle_oc=r.id_detalle_oc WHERE d.id_orden_compra=?", id))
            throw new ConflictoNegocioException("La orden ya tiene recepciones registradas.");
        if (existe("SELECT COUNT(*) FROM orden_compra WHERE codigo=? AND id_orden_compra<>?", c.codigo().trim(), id))
            throw new ConflictoNegocioException("Ese código ya está en uso.");
        validarProveedor(c.idProveedor());
        validarArticulos(c.detalles());
        db.ejecutar("UPDATE orden_compra SET id_proveedor=?,codigo=?,fecha=?,observacion=? WHERE id_orden_compra=?",
                c.idProveedor(), c.codigo().trim(), c.fecha(), limpiar(c.observacion()), id);
        db.ejecutar("DELETE FROM detalle_orden_compra WHERE id_orden_compra=?", id);
        guardarDetalles(id, c.detalles());
        return obtener(id);
    }

    @Transactional(readOnly = true)
    public OrdenCompraVista obtener(Long id) {
        Cabecera h = db.consultarUno("SELECT o.id_orden_compra,o.id_proveedor,p.razon_social,o.codigo,o.fecha,o.estado,o.observacion FROM orden_compra o JOIN proveedor p ON p.id_proveedor=o.id_proveedor WHERE o.id_orden_compra=?",
                (r, n) -> new Cabecera(r.getLong("id_orden_compra"), r.getLong("id_proveedor"), r.getString("razon_social"), r.getString("codigo"), r.getObject("fecha", LocalDate.class), r.getString("estado"), r.getString("observacion")), id);
        if (h == null) throw new RecursoNoEncontradoException("No existe esa orden de compra.");

        List<Linea> lineas = db.consultar("SELECT d.id_detalle_oc,d.id_inventario,i.codigo,i.nombre,d.comprado,d.cantidad_solicitada,d.precio_unitario_estimado,d.observacion,COALESCE((SELECT SUM(c.cantidad) FROM compras c WHERE c.id_detalle_oc=d.id_detalle_oc),0) recibido FROM detalle_orden_compra d JOIN inventario i ON i.id_inventario=d.id_inventario WHERE d.id_orden_compra=? ORDER BY d.id_detalle_oc",
                (r, n) -> new Linea(r.getLong("id_detalle_oc"), r.getLong("id_inventario"), r.getString("codigo"), r.getString("nombre"), r.getBoolean("comprado"), r.getBigDecimal("cantidad_solicitada"), r.getBigDecimal("precio_unitario_estimado"), r.getString("observacion"), r.getBigDecimal("recibido")), id);

        List<OrdenCompraVista.LineaVista> detalles = lineas.stream().map(l -> {
            List<OrdenCompraVista.RecepcionVista> recibos = db.consultar("SELECT id_compra,fecha,numero_documento,cantidad,precio_unitario,subtotal,observacion FROM compras WHERE id_detalle_oc=? ORDER BY fecha,id_compra",
                    (r, n) -> {
                        Timestamp t = r.getObject("fecha", Timestamp.class);
                        return new OrdenCompraVista.RecepcionVista(r.getLong("id_compra"), t == null ? null : t.toLocalDateTime().toLocalDate(), r.getString("numero_documento"), r.getBigDecimal("cantidad"), r.getBigDecimal("precio_unitario"), r.getBigDecimal("subtotal"), r.getString("observacion"));
                    }, l.id());
            return new OrdenCompraVista.LineaVista(l.id(), l.idInventario(), null, l.comprado(), l.solicitada(), l.recibido(), l.solicitada().subtract(l.recibido()).max(BigDecimal.ZERO), l.precio(), l.observacion(), recibos);
        }).toList();
        return new OrdenCompraVista(h.id(), null, h.idProveedor(), h.proveedor(), h.codigo(), h.fecha(), h.estado(), h.observacion(), detalles);
    }

    @Transactional
    public OrdenCompraVista enviar(Long id) {
        if (!"BORRADOR".equals(estado(id, true))) throw new ConflictoNegocioException("Solo se puede enviar una orden en borrador.");
        if (!existe("SELECT COUNT(*) FROM detalle_orden_compra WHERE id_orden_compra=?", id)) throw new ConflictoNegocioException("Agrega al menos un artículo antes de enviar la orden.");
        db.ejecutar("UPDATE orden_compra SET estado='ENVIADA' WHERE id_orden_compra=?", id);
        return obtener(id);
    }

    /** Cada confirmación puede ser parcial. El detalle se marca comprado y ese mismo saldo entra al inventario. */
    @Transactional
    public OrdenCompraOperacion recibir(Long id, long idDetalle, RegistrarRecepcionCommand c) {
        if (c == null || c.claveIdempotencia() == null || c.claveIdempotencia().isBlank() || c.cantidad() == null || c.cantidad().signum() <= 0 || c.precioUnitario() == null || c.precioUnitario().signum() < 0)
            throw new IllegalArgumentException("Indica cantidad, precio e idempotencia válidos.");
        String estado = estado(id, true);
        Recepcion repetida = db.consultarUno("SELECT c.id_compra,c.id_detalle_oc,c.clave_idempotencia,c.cantidad,c.precio_unitario,c.numero_documento FROM compras c WHERE c.clave_idempotencia=?",
                (r, n) -> new Recepcion(r.getLong("id_compra"), r.getLong("id_detalle_oc"), r.getString("clave_idempotencia"), r.getBigDecimal("cantidad"), r.getBigDecimal("precio_unitario"), r.getString("numero_documento")), c.claveIdempotencia());
        if (repetida != null) {
            if (repetida.detalle() == idDetalle && repetida.cantidad().compareTo(c.cantidad()) == 0 && repetida.precio().compareTo(c.precioUnitario()) == 0)
                return new OrdenCompraOperacion(obtener(id), true);
            throw new ConflictoNegocioException("La clave de idempotencia ya se usó en otra recepción.");
        }
        if (!Set.of("ENVIADA", "PARCIAL").contains(estado)) throw new ConflictoNegocioException("La orden debe estar enviada y pendiente de recepción.");

        Linea l = db.consultarUno("SELECT d.id_detalle_oc,d.id_inventario,i.codigo,i.nombre,d.comprado,d.cantidad_solicitada,d.precio_unitario_estimado,d.observacion,COALESCE((SELECT SUM(c.cantidad) FROM compras c WHERE c.id_detalle_oc=d.id_detalle_oc),0) recibido FROM detalle_orden_compra d JOIN inventario i ON i.id_inventario=d.id_inventario WHERE d.id_detalle_oc=? AND d.id_orden_compra=? FOR UPDATE",
                (r, n) -> new Linea(r.getLong("id_detalle_oc"), r.getLong("id_inventario"), r.getString("codigo"), r.getString("nombre"), r.getBoolean("comprado"), r.getBigDecimal("cantidad_solicitada"), r.getBigDecimal("precio_unitario_estimado"), r.getString("observacion"), r.getBigDecimal("recibido")), idDetalle, id);
        if (l == null) throw new RecursoNoEncontradoException("El detalle no pertenece a esta orden.");
        BigDecimal pendiente = l.solicitada().subtract(l.recibido());
        if (c.cantidad().compareTo(pendiente) > 0) throw new ConflictoNegocioException("La recepción supera lo pendiente: " + pendiente.toPlainString());

        BigDecimal subtotal = c.cantidad().multiply(c.precioUnitario()).setScale(2, RoundingMode.HALF_UP);
        long idCompra = db.insertar("INSERT INTO compras(id_detalle_oc,id_proveedor,numero_documento,clave_idempotencia,cantidad,precio_unitario,subtotal,observacion) SELECT ?,id_proveedor,?,?,?,?,?,? FROM orden_compra WHERE id_orden_compra=?",
                idDetalle, limpiar(c.numeroDocumento()), c.claveIdempotencia().trim(), c.cantidad(), c.precioUnitario(), subtotal, limpiar(c.observacion()), id);
        movimientos.registrarEntradaCompra(l.idInventario(), idCompra, c.cantidad(), "OC:" + id, c.observacion());
        db.ejecutar("UPDATE detalle_orden_compra SET comprado=1 WHERE id_detalle_oc=?", idDetalle);

        BigDecimal solicitado = db.escalar("SELECT COALESCE(SUM(cantidad_solicitada),0) FROM detalle_orden_compra WHERE id_orden_compra=?", BigDecimal.class, id);
        BigDecimal recibido = db.escalar("SELECT COALESCE(SUM(c.cantidad),0) FROM compras c JOIN detalle_orden_compra d ON d.id_detalle_oc=c.id_detalle_oc WHERE d.id_orden_compra=?", BigDecimal.class, id);
        db.ejecutar("UPDATE orden_compra SET estado=? WHERE id_orden_compra=?", recibido.compareTo(solicitado) >= 0 ? "RECIBIDA" : "PARCIAL", id);
        return new OrdenCompraOperacion(obtener(id), false);
    }

    private void guardarDetalles(Long id, List<CrearOrdenCompraCommand.LineaCommand> ls) {
        for (var l : ls) db.ejecutar("INSERT INTO detalle_orden_compra(id_orden_compra,id_inventario,cantidad_solicitada,precio_unitario_estimado,comprado,observacion) VALUES(?,?,?,?,0,?)", id, l.idInventario(), l.cantidad(), l.precioEstimado(), limpiar(l.observacion()));
    }
    private void validarArticulos(List<CrearOrdenCompraCommand.LineaCommand> ls) {
        if (ls == null || ls.isEmpty()) throw new IllegalArgumentException("La orden requiere al menos una partida.");
        for (var l : ls) if (l == null || l.idInventario() == null || l.cantidad() == null || l.cantidad().signum() <= 0 || l.precioEstimado() == null || l.precioEstimado().signum() < 0)
            throw new IllegalArgumentException("Cada partida requiere artículo, cantidad y precio válidos.");
        for (var l : ls) if (!existe("SELECT COUNT(*) FROM inventario WHERE id_inventario=? AND activo=1", l.idInventario())) throw new RecursoNoEncontradoException("El artículo no existe o está inactivo.");
    }
    private void validarProveedor(Long id) { if (id == null || !existe("SELECT COUNT(*) FROM proveedor WHERE id_proveedor=? AND activo=1", id)) throw new RecursoNoEncontradoException("El proveedor no existe o está inactivo."); }
    private static void validar(CrearOrdenCompraCommand c) { if (c == null || c.idProveedor() == null || c.codigo() == null || c.codigo().isBlank() || c.codigo().trim().length() > 60 || c.fecha() == null) throw new IllegalArgumentException("Proveedor, código y fecha son obligatorios."); }
    private String estado(Long id, boolean bloquear) { String e = db.escalar("SELECT estado FROM orden_compra WHERE id_orden_compra=?" + (bloquear ? " FOR UPDATE" : ""), String.class, id); if (e == null) throw new RecursoNoEncontradoException("No existe la orden de compra."); return e; }
    private boolean existe(String q, Object... p) { Long n = db.escalar(q, Long.class, p); return n != null && n > 0; }
    private static String limpiar(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private record Cabecera(Long id, Long idProveedor, String proveedor, String codigo, LocalDate fecha, String estado, String observacion) { }
    private record Linea(Long id, Long idInventario, String codigo, String nombre, boolean comprado, BigDecimal solicitada, BigDecimal precio, String observacion, BigDecimal recibido) { }
    private record Recepcion(Long id, long detalle, String clave, BigDecimal cantidad, BigDecimal precio, String documento) { }
}
