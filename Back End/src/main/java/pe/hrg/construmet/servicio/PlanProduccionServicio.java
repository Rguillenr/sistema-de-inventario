package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * Coordina la programacion maestra, OP consolidadas por producto y sus lotes.
 */
public class PlanProduccionServicio {
    private static final List<String> ETAPAS = List.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO");
    private static final List<String> COLUMNAS_TIEMPO = List.of("teh", "tem", "tes", "tep", "tee", "ted");
    private final ConsultaJpa persistencia;

    public PlanProduccionServicio(ConsultaJpa persistencia) {
        this.persistencia = persistencia;
    }

    @Transactional
    public Long crear(CrearPlan comando) {
        validarCabecera(comando);
        if (existe("SELECT COUNT(*) FROM orden_maestra_produccion WHERE codigo=?", comando.codigo().trim()))
            throw new ConflictoNegocioException("Ya existe una orden maestra con ese cÃ³digo.");
        Set<Long> productos = new HashSet<>();
        List<Map<Long, BigDecimal>> asignacionesPorOrden = new ArrayList<>();
        List<List<LoteSolicitado>> lotesPorOrden = new ArrayList<>();
        for (var orden : comando.ordenes()) {
            if (orden == null)
                throw new IllegalArgumentException("La lista de Ã³rdenes de producciÃ³n contiene una fila vacÃ­a.");
            if (orden.idProducto() == null || !productos.add(orden.idProducto()))
                throw new IllegalArgumentException("Cada producto debe aparecer una sola vez en la orden maestra; agrupa sus pedidos en una OP.");
            if (!existe("SELECT COUNT(*) FROM producto WHERE id_producto=? AND activo=TRUE", orden.idProducto()))
                throw new RecursoNoEncontradoException("No existe un producto activo con id " + orden.idProducto() + ".");
            BigDecimal cantidadStock = Optional.ofNullable(orden.cantidadStock()).orElse(BigDecimal.ZERO);
            if (cantidadStock.signum() < 0) throw new IllegalArgumentException("La cantidad para stock no puede ser negativa.");
            if ((orden.asignaciones() == null || orden.asignaciones().isEmpty()) && cantidadStock.signum() == 0)
                throw new IllegalArgumentException("Cada OP debe cubrir pedidos o programar cantidad para stock.");
            Map<Long, BigDecimal> asignaciones = new LinkedHashMap<>();
            for (var asignacion : Optional.ofNullable(orden.asignaciones()).orElse(List.of())) {
                if (asignacion.idDetalle() == null || asignacion.cantidad() == null || asignacion.cantidad().signum() <= 0)
                    throw new IllegalArgumentException("Cada asignacion necesita linea de pedido y cantidad positiva.");
                if (asignaciones.putIfAbsent(asignacion.idDetalle(), asignacion.cantidad()) != null)
                    throw new IllegalArgumentException("Una linea de pedido no debe repetirse en la misma OP.");
                validarDetalle(orden.idProducto(), asignacion);
            }
            List<LoteSolicitado> lotesIniciales = lotesIniciales(orden, asignaciones, cantidadStock);
            validarLotes(lotesIniciales, asignaciones, cantidadStock);
            asignacionesPorOrden.add(asignaciones);
            lotesPorOrden.add(lotesIniciales);
        }

        long idMaestra = insertar("INSERT INTO orden_maestra_produccion(codigo,descripcion,prioridad,fecha_planificada_inicio,fecha_objetivo,secuencia_plan,estado,observacion) VALUES(?,?,?,?,?,?, 'PROGRAMADA',?)",
                comando.codigo().trim(), limpiar(comando.descripcion()), valorO(comando.prioridad(), "NORMAL"), comando.fechaInicio(), comando.fechaObjetivo(), comando.secuencia(), limpiar(comando.observacion()));

        for (int i = 0; i < comando.ordenes().size(); i++) {
            OrdenSolicitada orden = comando.ordenes().get(i);
            Map<Long, BigDecimal> asignaciones = asignacionesPorOrden.get(i);
            BigDecimal cantidadStock = Optional.ofNullable(orden.cantidadStock()).orElse(BigDecimal.ZERO);
            BigDecimal totalPedidos = asignaciones.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal total = totalPedidos.add(cantidadStock);
            long idOrden = insertar("INSERT INTO orden_produccion(id_orden_maestra,id_producto,prioridad,tipo_produccion,cantidad_programada,cantidad_stock,secuencia_plan,estado) VALUES(?,?,?,?,?,?,?, 'PROGRAMADA')",
                    idMaestra, orden.idProducto(), valorO(orden.prioridad(), valorO(comando.prioridad(), "NORMAL")), limpiar(orden.tipoProduccion()), total, cantidadStock, i + 1);
            asignaciones.forEach((idDetalle, cantidad) -> persistencia.ejecutar("INSERT INTO asignacion_op_pedido(id_orden,id_detalle,cantidad_asignada) VALUES(?,?,?)", idOrden, idDetalle, cantidad));
            guardarPlanTiempos(idOrden, orden.idProducto(), total);
            {
                List<LoteSolicitado> lotes = lotesPorOrden.get(i);
                for (int indiceLote = 0; indiceLote < lotes.size(); indiceLote++) {
                    var lote = lotes.get(indiceLote);
                    BigDecimal cantidadStockLote = Optional.ofNullable(lote.cantidadStock()).orElse(BigDecimal.ZERO);
                    BigDecimal cantidadLote = Optional.ofNullable(lote.asignaciones()).orElse(List.of()).stream().map(AsignacionLote::cantidad).reduce(BigDecimal.ZERO, BigDecimal::add).add(cantidadStockLote);
                    String codigoLote = limitarConSufijo(lote.codigo().trim(), "-OP" + idOrden, 80);
                    long idLote = insertar("INSERT INTO lote_produccion(id_orden,codigo_lote,secuencia_lote,cantidad_programada,cantidad_stock_programada,estado,observacion) VALUES(?,?,?,?,?,'PROGRAMADO',?)",
                            idOrden, codigoLote, indiceLote + 1, cantidadLote, cantidadStockLote, limpiar(lote.observacion()));
                    for (var asignacion : Optional.ofNullable(lote.asignaciones()).orElse(List.of()))
                        persistencia.ejecutar("INSERT INTO asignacion_lote_pedido(id_lote,id_detalle,cantidad_asignada) VALUES(?,?,?)", idLote, asignacion.idDetalle(), asignacion.cantidad());
                }
            }
        }
        return idMaestra;
    }

    List<LoteSolicitado> lotesIniciales(OrdenSolicitada orden, Map<Long, BigDecimal> asignaciones,
                                        BigDecimal cantidadStock) {
        if (orden.lotes() != null && !orden.lotes().isEmpty()) return orden.lotes();
        List<AsignacionLote> asignacionesLote = asignaciones.entrySet().stream()
                .map(e -> new AsignacionLote(e.getKey(), e.getValue())).toList();
        return List.of(new LoteSolicitado("LOTE-PROD-" + orden.idProducto(),
                "Lote inicial creado automÃ¡ticamente al generar el PMP", cantidadStock, asignacionesLote));
    }

    /**
     * Retira el PMP. La cantidad no avanzada se libera para nuevos planes; el avance conserva
     * una OP activa desvinculada del PMP para completar su trazabilidad.
     */
    @Transactional
    public void eliminar(Long idMaestra) {
        String estado = persistencia.escalar(
                "SELECT estado FROM orden_maestra_produccion WHERE id_orden_maestra=? FOR UPDATE",
                String.class, idMaestra);
        if (estado == null) throw new RecursoNoEncontradoException("No existe el PMP indicado.");
        if ("CANCELADO".equalsIgnoreCase(estado) || "COMPLETADA".equalsIgnoreCase(estado))
            throw new ConflictoNegocioException("Solo se puede retirar un PMP activo.");
        Set<Long> pedidosAfectados = new HashSet<>(persistencia.consultar(
                "SELECT DISTINCT d.id_pedido FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle JOIN orden_produccion o ON o.id_orden=a.id_orden WHERE o.id_orden_maestra=? AND o.activo=TRUE",
                (rs, n) -> rs.getLong("id_pedido"), idMaestra));
        List<OrdenParaRetirar> ordenes = persistencia.consultar(
                "SELECT id_orden,id_producto,cantidad_programada,cantidad_entregada,cantidad_stock,estado FROM orden_produccion WHERE id_orden_maestra=? AND activo=TRUE FOR UPDATE",
                (rs, n) -> new OrdenParaRetirar(rs.getLong("id_orden"), rs.getLong("id_producto"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_entregada"), rs.getBigDecimal("cantidad_stock"), rs.getString("estado")), idMaestra);
        if (ordenes.isEmpty()) throw new ConflictoNegocioException("El PMP no tiene OP activas para retirar.");
        for (OrdenParaRetirar orden : ordenes) retirarOrdenDelPlan(idMaestra, orden);
        persistencia.ejecutar("UPDATE orden_maestra_produccion SET estado='CANCELADO' WHERE id_orden_maestra=?", idMaestra);
        pedidosAfectados.forEach(this::actualizarEstadoPedidoTrasRetiro);
    }

    private void actualizarEstadoPedidoTrasRetiro(Long idPedido) {
        persistencia.ejecutar("UPDATE pedido p SET p.estado=CASE "
                        + "WHEN EXISTS (SELECT 1 FROM pedido_detalle d WHERE d.id_pedido=p.id_pedido AND d.activo=TRUE) "
                        + "AND NOT EXISTS (SELECT 1 FROM pedido_detalle d WHERE d.id_pedido=p.id_pedido AND d.activo=TRUE AND d.cantidad_atendida<d.cantidad) THEN 'COMPLETADA' "
                        + "WHEN EXISTS (SELECT 1 FROM pedido_detalle d WHERE d.id_pedido=p.id_pedido AND d.activo=TRUE AND d.cantidad_atendida>0) "
                        + "OR EXISTS (SELECT 1 FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle JOIN orden_produccion o ON o.id_orden=a.id_orden WHERE d.id_pedido=p.id_pedido AND d.activo=TRUE AND o.activo=TRUE) THEN 'EN_PRODUCCION' "
                        + "ELSE 'REGISTRADO' END WHERE p.id_pedido=? AND p.activo=TRUE", idPedido);
    }

    private void retirarOrdenDelPlan(Long idMaestra, OrdenParaRetirar orden) {
        List<LoteParaRetirar> lotes = persistencia.consultar(
                "SELECT id_lote,cantidad_programada,cantidad_stock_programada FROM lote_produccion WHERE id_orden=? ORDER BY secuencia_lote,id_lote FOR UPDATE",
                (rs, n) -> new LoteParaRetirar(rs.getLong("id_lote"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_stock_programada")), orden.id());
        BigDecimal avancesSinLote = persistencia.escalar("SELECT COUNT(*) FROM registro_prod_hab WHERE id_orden=? AND id_lote IS NULL AND activo=TRUE", BigDecimal.class, orden.id());
        if (avancesSinLote != null && avancesSinLote.signum() > 0)
            throw new ConflictoNegocioException("La OP tiene avances sin lote asociado; no se puede liberar cantidades con seguridad.");

        Map<Long, BigDecimal> asignacionesConservadas = new HashMap<>();
        BigDecimal cantidadConservada = BigDecimal.ZERO;
        BigDecimal stockConservado = BigDecimal.ZERO;
        for (LoteParaRetirar lote : lotes) {
            List<AvanceEtapaLote> avances = persistencia.consultar(
                    "SELECT etapa,SUM(cantidad_procesada) cantidad FROM registro_prod_hab WHERE id_orden=? AND id_lote=? AND activo=TRUE GROUP BY etapa",
                    (rs, n) -> new AvanceEtapaLote(rs.getString("etapa"), rs.getBigDecimal("cantidad")), orden.id(), lote.id());
            BigDecimal avanzado = avances.stream().map(AvanceEtapaLote::cantidad).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            if (avanzado.compareTo(lote.cantidad()) > 0)
                throw new ConflictoNegocioException("El avance registrado supera la cantidad del lote " + lote.id() + ".");
            List<AsignacionLoteExistente> asignaciones = persistencia.consultar(
                    "SELECT id_asignacion_lote,id_detalle,cantidad_asignada FROM asignacion_lote_pedido WHERE id_lote=? ORDER BY id_detalle FOR UPDATE",
                    (rs, n) -> new AsignacionLoteExistente(rs.getLong("id_asignacion_lote"), rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), lote.id());
            BigDecimal totalPedidoLote = asignaciones.stream().map(AsignacionLoteExistente::cantidad).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (avanzado.compareTo(totalPedidoLote.add(lote.stock())) > 0)
                throw new ConflictoNegocioException("El lote tiene mÃ¡s avance que cantidades asignadas a pedido y stock; no se retirÃ³ el PMP.");
            BigDecimal pedidoConservado = avanzado.min(totalPedidoLote);
            BigDecimal pendienteConservar = pedidoConservado;
            for (AsignacionLoteExistente asignacion : asignaciones) {
                BigDecimal conservar = asignacion.cantidad().min(pendienteConservar);
                if (conservar.signum() == 0) persistencia.ejecutar("DELETE FROM asignacion_lote_pedido WHERE id_asignacion_lote=?", asignacion.id());
                else if (conservar.compareTo(asignacion.cantidad()) < 0)
                    persistencia.ejecutar("UPDATE asignacion_lote_pedido SET cantidad_asignada=? WHERE id_asignacion_lote=?", conservar, asignacion.id());
                if (conservar.signum() > 0) asignacionesConservadas.merge(asignacion.idDetalle(), conservar, BigDecimal::add);
                pendienteConservar = pendienteConservar.subtract(conservar);
            }
            BigDecimal stockLoteConservado = avanzado.subtract(pedidoConservado).max(BigDecimal.ZERO).min(lote.stock());
            devolverMaterialesNoAvanzados(idMaestra, orden, lote, lote.cantidad().subtract(avanzado));
            if (avanzado.signum() == 0) {
                persistencia.ejecutar("UPDATE lote_produccion SET estado='CANCELADO' WHERE id_lote=?", lote.id());
            } else {
                persistencia.ejecutar("UPDATE lote_produccion SET cantidad_programada=?,cantidad_stock_programada=?,estado='EN_PROCESO' WHERE id_lote=?",
                        avanzado, stockLoteConservado, lote.id());
            }
            cantidadConservada = cantidadConservada.add(avanzado);
            stockConservado = stockConservado.add(stockLoteConservado);
        }

        List<AsignacionOpExistente> asignacionesOp = persistencia.consultar(
                "SELECT id_detalle,cantidad_asignada FROM asignacion_op_pedido WHERE id_orden=? FOR UPDATE",
                (rs, n) -> new AsignacionOpExistente(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), orden.id());
        for (AsignacionOpExistente asignacion : asignacionesOp) {
            BigDecimal conservar = asignacionesConservadas.getOrDefault(asignacion.idDetalle(), BigDecimal.ZERO);
            if (conservar.signum() == 0) persistencia.ejecutar("DELETE FROM asignacion_op_pedido WHERE id_orden=? AND id_detalle=?", orden.id(), asignacion.idDetalle());
            else if (conservar.compareTo(asignacion.cantidad()) < 0)
                persistencia.ejecutar("UPDATE asignacion_op_pedido SET cantidad_asignada=? WHERE id_orden=? AND id_detalle=?", conservar, orden.id(), asignacion.idDetalle());
        }
        if (cantidadConservada.signum() == 0) {
            persistencia.ejecutar("UPDATE asignacion_produccion SET estado='CANCELADA' WHERE id_orden=?", orden.id());
            persistencia.ejecutar("UPDATE orden_produccion SET activo=FALSE,estado='CANCELADA',version=version+1 WHERE id_orden=?", orden.id());
            return;
        }
        if (orden.entregada().compareTo(cantidadConservada) > 0)
            throw new ConflictoNegocioException("Las unidades entregadas superan el avance conservado de la OP " + orden.id() + ".");
        persistencia.ejecutar("UPDATE asignacion_produccion SET estado='CANCELADA' WHERE id_orden=? AND id_lote IN (SELECT id_lote FROM lote_produccion WHERE id_orden=? AND estado='CANCELADO')", orden.id(), orden.id());
        persistencia.ejecutar("UPDATE orden_produccion SET id_orden_maestra=NULL,cantidad_programada=?,cantidad_stock=?,estado=?,version=version+1 WHERE id_orden=?",
                cantidadConservada, stockConservado, "COMPLETADA".equalsIgnoreCase(orden.estado()) ? "COMPLETADA" : "EN_PROCESO", orden.id());
        persistencia.ejecutar("UPDATE orden_produccion_tiempo_plan SET horas_hombre_estimadas=horas_por_unidad*? WHERE id_orden=?", cantidadConservada, orden.id());
    }

    private void devolverMaterialesNoAvanzados(Long idMaestra, OrdenParaRetirar orden, LoteParaRetirar lote, BigDecimal cantidad) {
        if (cantidad.signum() <= 0 || lote.cantidad().signum() <= 0) return;
        List<MaterialSalida> salidas = persistencia.consultar(
                "SELECT id_inventario,SUM(cantidad_aplicada) cantidad FROM registro_inv WHERE id_orden_produccion=? AND id_lote=? AND tipo='SALIDA_PRODUCCION' AND estado='REGISTRADO' AND id_registro_anulado IS NULL GROUP BY id_inventario FOR UPDATE",
                (rs, n) -> new MaterialSalida(rs.getLong("id_inventario"), rs.getBigDecimal("cantidad")), orden.id(), lote.id());
        for (MaterialSalida salida : salidas) {
            BigDecimal devolver = salida.cantidad().multiply(cantidad).divide(lote.cantidad(), 4, RoundingMode.HALF_UP);
            if (devolver.signum() <= 0) continue;
            BigDecimal stock = persistencia.escalar("SELECT StockActual FROM inventario WHERE id_inventario=? FOR UPDATE", BigDecimal.class, salida.idInventario());
            if (stock == null) throw new RecursoNoEncontradoException("No existe el material que debe devolverse al inventario.");
            BigDecimal saldo = stock.add(devolver);
            persistencia.ejecutar("UPDATE inventario SET StockActual=?,version=version+1 WHERE id_inventario=?", saldo, salida.idInventario());
            String clave = "PMP-RET:" + idMaestra + ":L:" + lote.id() + ":I:" + salida.idInventario();
            persistencia.ejecutar("INSERT INTO registro_inv(id_inventario,id_lote,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_orden_produccion,referencia,clave_idempotencia,observacion) VALUES(?,?,'DEVOLUCION',?,?,?,?,?,?,?)",
                    salida.idInventario(), lote.id(), devolver, devolver, saldo, orden.id(), "PMP-" + idMaestra, clave,
                    "Devolucion de material por retiro de cantidad no avanzada del PMP.");
        }
    }

    @Transactional(readOnly = true)
    public List<PlanResumen> listar() {
        return persistencia.consultar("SELECT m.id_orden_maestra,m.codigo,m.descripcion,m.prioridad,m.fecha_planificada_inicio,m.fecha_objetivo,m.secuencia_plan,m.estado,COUNT(DISTINCT o.id_orden) ordenes,COALESCE(SUM(o.cantidad_programada),0) cantidad FROM orden_maestra_produccion m LEFT JOIN orden_produccion o ON o.id_orden_maestra=m.id_orden_maestra AND o.activo=TRUE WHERE m.estado<>'CANCELADO' GROUP BY m.id_orden_maestra ORDER BY m.secuencia_plan,m.fecha_planificada_inicio,m.id_orden_maestra",
                (rs, n) -> new PlanResumen(rs.getLong("id_orden_maestra"), rs.getString("codigo"), rs.getString("descripcion"), rs.getString("prioridad"), rs.getDate("fecha_planificada_inicio") == null ? null : rs.getDate("fecha_planificada_inicio"), rs.getDate("fecha_objetivo") == null ? null : rs.getDate("fecha_objetivo"), rs.getInt("secuencia_plan"), rs.getString("estado"), rs.getInt("ordenes"), rs.getBigDecimal("cantidad")));
    }

    @Transactional(readOnly = true)
    public List<AsignacionActiva> asignacionesActivas() {
        return persistencia.consultar(
                "SELECT a.id_detalle,SUM(a.cantidad_asignada) cantidad_asignada FROM asignacion_op_pedido a JOIN orden_produccion o ON o.id_orden=a.id_orden WHERE o.activo=TRUE GROUP BY a.id_detalle",
                (rs, n) -> new AsignacionActiva(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")));
    }

    @Transactional
    public PlanDetalle actualizarSecuencia(Long id, Integer secuencia) {
        if (secuencia == null || secuencia < 0)
            throw new IllegalArgumentException("La secuencia debe ser un nÃºmero igual o mayor que cero.");
        String estado = persistencia.escalar("SELECT estado FROM orden_maestra_produccion WHERE id_orden_maestra=? FOR UPDATE", String.class, id);
        if (estado == null)
            throw new RecursoNoEncontradoException("No existe orden maestra con id " + id + ".");
        if (!"PROGRAMADA".equals(estado))
            throw new ConflictoNegocioException("Solo se puede reordenar una orden maestra que aÃºn no iniciÃ³ producciÃ³n.");
        persistencia.ejecutar("UPDATE orden_maestra_produccion SET secuencia_plan=? WHERE id_orden_maestra=?", secuencia, id);
        return obtener(id);
    }

    @Transactional
    public PlanDetalle reordenarOrdenes(Long idMaestra, List<Long> idsEnOrden) {
        if (idsEnOrden == null || idsEnOrden.isEmpty() || idsEnOrden.stream().anyMatch(Objects::isNull)
                || new HashSet<>(idsEnOrden).size() != idsEnOrden.size())
            throw new IllegalArgumentException("EnvÃ­a cada OP del plan una sola vez y en el orden deseado.");
        String estadoPlan = persistencia.escalar("SELECT estado FROM orden_maestra_produccion WHERE id_orden_maestra=? FOR UPDATE", String.class, idMaestra);
        if (estadoPlan == null)
            throw new RecursoNoEncontradoException("No existe el Plan Maestro indicado.");
        if (!"PROGRAMADA".equalsIgnoreCase(estadoPlan))
            throw new ConflictoNegocioException("Solo se pueden reordenar OP de un Plan Maestro que aÃºn no iniciÃ³.");
        List<Long> actuales = persistencia.consultar("SELECT id_orden FROM orden_produccion WHERE id_orden_maestra=? AND activo=TRUE ORDER BY secuencia_plan,id_orden FOR UPDATE",
                (rs, n) -> rs.getLong("id_orden"), idMaestra);
        if (actuales.size() != idsEnOrden.size() || !new HashSet<>(actuales).equals(new HashSet<>(idsEnOrden)))
            throw new IllegalArgumentException("La lista debe contener exactamente las OP activas de este Plan Maestro.");
        for (int i = 0; i < idsEnOrden.size(); i++)
            persistencia.ejecutar("UPDATE orden_produccion SET secuencia_plan=? WHERE id_orden=? AND id_orden_maestra=?",
                    i + 1, idsEnOrden.get(i), idMaestra);
        return obtener(idMaestra);
    }

    @Transactional
    public PlanDetalle reordenarLotes(Long idMaestra, Long idOrden, List<Long> idsEnOrden) {
        if (idsEnOrden == null || idsEnOrden.isEmpty() || idsEnOrden.stream().anyMatch(Objects::isNull)
                || new HashSet<>(idsEnOrden).size() != idsEnOrden.size())
            throw new IllegalArgumentException("EnvÃ­a cada lote de la OP una sola vez y en el orden deseado.");
        String estadoPlan = persistencia.escalar("SELECT estado FROM orden_maestra_produccion WHERE id_orden_maestra=? FOR UPDATE", String.class, idMaestra);
        if (estadoPlan == null) throw new RecursoNoEncontradoException("No existe el Plan Maestro indicado.");
        if (!"PROGRAMADA".equalsIgnoreCase(estadoPlan))
            throw new ConflictoNegocioException("Solo se pueden reordenar lotes de un Plan Maestro que aÃºn no iniciÃ³.");
        String estadoOrden = persistencia.consultarUno("SELECT estado FROM orden_produccion WHERE id_orden=? AND id_orden_maestra=? AND activo=TRUE FOR UPDATE",
                (rs, n) -> rs.getString("estado"), idOrden, idMaestra);
        if (estadoOrden == null)
            throw new RecursoNoEncontradoException("La OP no pertenece a este Plan Maestro.");
        if (!"PROGRAMADA".equalsIgnoreCase(estadoOrden))
            throw new ConflictoNegocioException("Solo se pueden reordenar lotes antes de iniciar la OP.");
        Integer avances = persistencia.escalar("SELECT COUNT(*) FROM registro_prod_hab WHERE id_orden=? AND activo=TRUE", Integer.class, idOrden);
        if (avances != null && avances > 0)
            throw new ConflictoNegocioException("No se pueden reordenar lotes despuÃ©s de registrar avances.");
        List<Long> actuales = persistencia.consultar("SELECT id_lote FROM lote_produccion WHERE id_orden=? AND COALESCE(UPPER(estado),'')<>'CANCELADO' ORDER BY secuencia_lote,id_lote FOR UPDATE",
                (rs, n) -> rs.getLong("id_lote"), idOrden);
        if (actuales.size() != idsEnOrden.size() || !new HashSet<>(actuales).equals(new HashSet<>(idsEnOrden)))
            throw new IllegalArgumentException("La lista debe contener exactamente los lotes de esta OP.");
        for (int i = 0; i < idsEnOrden.size(); i++)
            persistencia.ejecutar("UPDATE lote_produccion SET secuencia_lote=? WHERE id_lote=? AND id_orden=? AND COALESCE(UPPER(estado),'')<>'CANCELADO'",
                    i + 1, idsEnOrden.get(i), idOrden);
        return obtener(idMaestra);
    }

    @Transactional
    public PlanDetalle dividirLote(Long idMaestra, Long idOrden, Long idLote, BigDecimal cantidadNueva) {
        if (cantidadNueva == null || cantidadNueva.signum() <= 0)
            throw new IllegalArgumentException("La cantidad para el nuevo lote debe ser mayor que cero.");
        var orden = persistencia.consultarUno(
                "SELECT estado,cantidad_programada FROM orden_produccion WHERE id_orden=? AND id_orden_maestra=? AND activo=TRUE FOR UPDATE",
                (rs, n) -> new OrdenParaDividir(rs.getString("estado"), rs.getBigDecimal("cantidad_programada")), idOrden, idMaestra);
        if (orden == null)
            throw new RecursoNoEncontradoException("La OP no pertenece a este Plan Maestro.");
        if (!"PROGRAMADA".equalsIgnoreCase(orden.estado()))
            throw new ConflictoNegocioException("Solo se pueden dividir lotes antes de iniciar la OP.");
        Integer avances = persistencia.escalar(
                "SELECT COUNT(*) FROM registro_prod_hab WHERE id_orden=? AND activo=TRUE", Integer.class, idOrden);
        if (avances != null && avances > 0)
            throw new ConflictoNegocioException("No se puede dividir una OP que ya tiene avances registrados.");

        var lote = persistencia.consultar(
                "SELECT l.id_lote,l.codigo_lote,l.cantidad_programada,l.cantidad_stock_programada,l.cantidad_producida,p.Codigo_SKU " +
                        "FROM lote_produccion l JOIN orden_produccion o ON o.id_orden=l.id_orden " +
                        "JOIN producto p ON p.id_producto=o.id_producto " +
                        "WHERE l.id_lote=? AND l.id_orden=? FOR UPDATE",
                (rs, n) -> new LoteParaDividir(rs.getLong("id_lote"), rs.getString("codigo_lote"),
                        rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_stock_programada"),
                        rs.getBigDecimal("cantidad_producida"), rs.getString("Codigo_SKU")), idLote, idOrden)
                .stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("No existe ese lote en la OP."));
        if (lote.producida().signum() > 0)
            throw new ConflictoNegocioException("No se puede dividir un lote que ya tiene unidades producidas.");
        Integer lotesActuales = persistencia.escalar("SELECT COUNT(*) FROM lote_produccion WHERE id_orden=?", Integer.class, idOrden);
        BigDecimal maximoLotes = orden.cantidadProgramada().setScale(0, RoundingMode.CEILING).max(BigDecimal.ONE);
        if (BigDecimal.valueOf(Optional.ofNullable(lotesActuales).orElse(0) + 1L).compareTo(maximoLotes) > 0)
            throw new ConflictoNegocioException("No puedes crear mÃ¡s lotes que las unidades programadas para este producto.");
        BigDecimal restanteFuente = lote.cantidad().subtract(cantidadNueva);
        if (restanteFuente.signum() <= 0)
            throw new IllegalArgumentException("El nuevo lote debe ser menor que el lote de origen; deja al menos 0.0001 en el original.");
        if (cantidadNueva.stripTrailingZeros().scale() > 4)
            throw new IllegalArgumentException("La cantidad admite hasta cuatro decimales.");

        var asignaciones = persistencia.consultar(
                "SELECT id_asignacion_lote,id_detalle,cantidad_asignada FROM asignacion_lote_pedido WHERE id_lote=? ORDER BY id_detalle FOR UPDATE",
                (rs, n) -> new AsignacionLoteExistente(rs.getLong("id_asignacion_lote"), rs.getLong("id_detalle"),
                        rs.getBigDecimal("cantidad_asignada")), idLote);
        BigDecimal stockNuevo = lote.stock().min(cantidadNueva);
        BigDecimal pedidoPorMover = cantidadNueva.subtract(stockNuevo);
        BigDecimal pedidoDisponible = asignaciones.stream().map(AsignacionLoteExistente::cantidad).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pedidoPorMover.compareTo(pedidoDisponible) > 0)
            throw new IllegalArgumentException("La cantidad a dividir supera las unidades disponibles en el lote.");

        List<MovimientoAsignacionLote> movimientos = new ArrayList<>();
        BigDecimal pendiente = pedidoPorMover;
        for (var asignacion : asignaciones) {
            BigDecimal mover = asignacion.cantidad().min(pendiente);
            if (mover.signum() > 0) movimientos.add(new MovimientoAsignacionLote(asignacion, mover));
            pendiente = pendiente.subtract(mover);
            if (pendiente.signum() == 0) break;
        }

        BigDecimal stockRestante = lote.stock().subtract(stockNuevo);
        BigDecimal cantidadRestante = restanteFuente;
        persistencia.ejecutar("UPDATE lote_produccion SET cantidad_programada=?,cantidad_stock_programada=? WHERE id_lote=?",
                cantidadRestante, stockRestante, idLote);

        int secuencia = Optional.ofNullable(persistencia.escalar(
                "SELECT COALESCE(MAX(secuencia_lote),0)+1 FROM lote_produccion WHERE id_orden=?", Integer.class, idOrden)).orElse(1);
        String sku = lote.sku().replaceAll("[^A-Za-z0-9-]", "");
        String codigoNuevo = "L-" + sku + "-" + idOrden + "-" + String.format(Locale.ROOT, "%02d", secuencia);
        long idNuevo = insertar(
                "INSERT INTO lote_produccion(id_orden,codigo_lote,secuencia_lote,cantidad_programada,cantidad_stock_programada,estado,observacion) VALUES(?,?,?,?,?,'PROGRAMADO',?)",
                idOrden, codigoNuevo, secuencia, cantidadNueva, stockNuevo, "Lote dividido desde " + lote.codigo());

        for (var movimiento : movimientos) {
            var origen = movimiento.origen();
            BigDecimal nuevoSaldo = origen.cantidad().subtract(movimiento.cantidad());
            if (nuevoSaldo.signum() == 0)
                persistencia.ejecutar("DELETE FROM asignacion_lote_pedido WHERE id_asignacion_lote=?", origen.id());
            else
                persistencia.ejecutar("UPDATE asignacion_lote_pedido SET cantidad_asignada=? WHERE id_asignacion_lote=?",
                        nuevoSaldo, origen.id());
            persistencia.ejecutar("INSERT INTO asignacion_lote_pedido(id_lote,id_detalle,cantidad_asignada) VALUES(?,?,?)",
                    idNuevo, origen.idDetalle(), movimiento.cantidad());
        }
        return obtener(idMaestra);
    }

    @Transactional(readOnly = true)
    public PlanDetalle obtener(Long id) {
        var cabecera = persistencia.consultar("SELECT id_orden_maestra,codigo,descripcion,prioridad,fecha_planificada_inicio,fecha_objetivo,secuencia_plan,estado,observacion FROM orden_maestra_produccion WHERE id_orden_maestra=?",
                        (rs, n) -> new PlanCabecera(rs.getLong("id_orden_maestra"), rs.getString("codigo"), rs.getString("descripcion"), rs.getString("prioridad"), rs.getDate("fecha_planificada_inicio") == null ? null : rs.getDate("fecha_planificada_inicio"), rs.getDate("fecha_objetivo") == null ? null : rs.getDate("fecha_objetivo"), rs.getInt("secuencia_plan"), rs.getString("estado"), rs.getString("observacion")), id)
                .stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("No existe orden maestra con id " + id + "."));
        var ordenes = persistencia.consultar("SELECT o.id_orden,o.secuencia_plan,o.cantidad_stock,o.id_producto,p.Codigo_SKU,p.Nombre,o.prioridad,o.cantidad_programada,o.cantidad_entregada,o.estado FROM orden_produccion o JOIN producto p ON p.id_producto=o.id_producto WHERE o.id_orden_maestra=? AND o.activo=TRUE ORDER BY o.secuencia_plan,o.id_orden",
                (rs, n) -> new OrdenCabecera(rs.getLong("id_orden"), rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("Nombre"), rs.getString("prioridad"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_entregada"), rs.getBigDecimal("cantidad_stock"), rs.getString("estado")), id);
        var idsOrden = ordenes.stream().map(OrdenCabecera::id).toList();
        var pedidosPorOrden = new HashMap<Long, List<AsignacionVista>>();
        var tiemposPorOrden = new HashMap<Long, List<TiempoPlanVista>>();
        var avancesPorOrden = new HashMap<Long, List<AvanceLoteVista>>();
        var lotesPorOrden = new HashMap<Long, List<LoteCabecera>>();
        var pedidosPorLote = new HashMap<Long, List<AsignacionVista>>();
        if (!idsOrden.isEmpty()) {
            String marcas = String.join(",", Collections.nCopies(idsOrden.size(), "?"));
            Object[] ids = idsOrden.toArray();
            persistencia.consultar("SELECT a.id_orden,a.id_detalle,d.id_pedido,p.codigo_pedido,a.cantidad_asignada FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle JOIN pedido p ON p.id_pedido=d.id_pedido WHERE a.id_orden IN (" + marcas + ") ORDER BY a.id_orden,a.id_detalle",
                    (rs, n) -> new AsignacionOrden(rs.getLong("id_orden"), new AsignacionVista(rs.getLong("id_detalle"), rs.getLong("id_pedido"), rs.getString("codigo_pedido"), rs.getBigDecimal("cantidad_asignada"))), ids)
                    .forEach(r -> pedidosPorOrden.computeIfAbsent(r.idOrden(), k -> new ArrayList<>()).add(r.asignacion()));
            persistencia.consultar("SELECT id_orden,etapa,horas_por_unidad,horas_hombre_estimadas,trabajadores_planeados,horas_semana_disponibles FROM orden_produccion_tiempo_plan WHERE id_orden IN (" + marcas + ") ORDER BY id_orden,FIELD(etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                    (rs, n) -> new TiempoPlanVista(rs.getLong("id_orden"), rs.getString("etapa"), rs.getBigDecimal("horas_por_unidad"), rs.getBigDecimal("horas_hombre_estimadas"), rs.getInt("trabajadores_planeados"), rs.getBigDecimal("horas_semana_disponibles")), ids)
                    .forEach(r -> tiemposPorOrden.computeIfAbsent(r.idOrden(), k -> new ArrayList<>()).add(r));
            persistencia.consultar("SELECT id_orden,id_lote,etapa,COALESCE(SUM(cantidad_procesada),0) cantidad_procesada,COALESCE(SUM(horas),0) horas_registradas FROM registro_prod_hab WHERE id_orden IN (" + marcas + ") AND activo=TRUE GROUP BY id_orden,id_lote,etapa ORDER BY id_orden,id_lote,FIELD(etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                    (rs, n) -> new AvanceOrden(rs.getLong("id_orden"), new AvanceLoteVista(rs.getObject("id_lote", Long.class), rs.getString("etapa"), rs.getBigDecimal("cantidad_procesada"), rs.getBigDecimal("horas_registradas"))), ids)
                    .forEach(r -> avancesPorOrden.computeIfAbsent(r.idOrden(), k -> new ArrayList<>()).add(r.avance()));
            persistencia.consultar("SELECT id_orden,id_lote,codigo_lote,cantidad_programada,cantidad_stock_programada,cantidad_producida,estado FROM lote_produccion WHERE id_orden IN (" + marcas + ") ORDER BY id_orden,secuencia_lote,id_lote",
                    (rs, n) -> new LoteOrden(rs.getLong("id_orden"), new LoteCabecera(rs.getLong("id_lote"), rs.getString("codigo_lote"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_stock_programada"), rs.getBigDecimal("cantidad_producida"), rs.getString("estado"))), ids)
                    .forEach(r -> lotesPorOrden.computeIfAbsent(r.idOrden(), k -> new ArrayList<>()).add(r.lote()));
            persistencia.consultar("SELECT a.id_lote,a.id_detalle,d.id_pedido,p.codigo_pedido,a.cantidad_asignada FROM asignacion_lote_pedido a JOIN lote_produccion l ON l.id_lote=a.id_lote JOIN pedido_detalle d ON d.id_detalle=a.id_detalle JOIN pedido p ON p.id_pedido=d.id_pedido WHERE l.id_orden IN (" + marcas + ") ORDER BY a.id_lote,a.id_detalle",
                    (rs, n) -> new AsignacionLoteVista(rs.getLong("id_lote"), new AsignacionVista(rs.getLong("id_detalle"), rs.getLong("id_pedido"), rs.getString("codigo_pedido"), rs.getBigDecimal("cantidad_asignada"))), ids)
                    .forEach(r -> pedidosPorLote.computeIfAbsent(r.idLote(), k -> new ArrayList<>()).add(r.asignacion()));
        }
        var ordenVistas = ordenes.stream().map(o -> new OrdenVista(o.id(), o.idProducto(), o.sku(), o.producto(), o.prioridad(), o.programada(), o.entregada(), o.stock(), o.estado(),
                pedidosPorOrden.getOrDefault(o.id(), List.of()), tiemposPorOrden.getOrDefault(o.id(), List.of()), avancesPorOrden.getOrDefault(o.id(), List.of()),
                lotesPorOrden.getOrDefault(o.id(), List.of()).stream().map(l -> new LoteVista(l.id(), l.codigo(), l.programada(), l.stock(), l.producida(), l.estado(), pedidosPorLote.getOrDefault(l.id(), List.of()))).toList())).toList();
        var capacidades = persistencia.consultar("SELECT etapa,trabajadores_disponibles,horas_semana,configurada FROM capacidad_plan_maestro WHERE id_orden_maestra=? ORDER BY FIELD(etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                (rs, n) -> new CapacidadPlanVista(rs.getString("etapa"), rs.getInt("trabajadores_disponibles"), rs.getBigDecimal("horas_semana"), rs.getBoolean("configurada")), id);
        return new PlanDetalle(cabecera.id(), cabecera.codigo(), cabecera.descripcion(), cabecera.prioridad(), cabecera.inicio(), cabecera.objetivo(), cabecera.secuencia(), cabecera.estado(), cabecera.observacion(), capacidades, ordenVistas);
    }

    @Transactional
    public void guardarCapacidadPlan(Long idMaestra, String etapa, Integer personas, BigDecimal horasSemana) {
        if (!ETAPAS.contains(etapa) || personas == null || personas < 0 || horasSemana == null || horasSemana.signum() <= 0)
            throw new IllegalArgumentException("Etapa, personas u horas semanales no validas.");
        persistencia.ejecutar("INSERT INTO capacidad_plan_maestro(id_orden_maestra,etapa,trabajadores_disponibles,horas_semana,configurada) VALUES(?,?,?,?,TRUE) ON DUPLICATE KEY UPDATE trabajadores_disponibles=?,horas_semana=?,configurada=TRUE",
                idMaestra, etapa, personas, horasSemana, personas, horasSemana);
        // Mantiene sincronizados los datos del simulador historico por OP mientras el Plan Maestro es la fuente principal.
        persistencia.ejecutar("UPDATE orden_produccion_tiempo_plan tp JOIN orden_produccion o ON o.id_orden=tp.id_orden SET tp.trabajadores_planeados=?,tp.horas_semana_disponibles=? WHERE o.id_orden_maestra=? AND o.activo=TRUE AND tp.etapa=?", personas, horasSemana, idMaestra, etapa);
    }

    /** Lee los tiempos estÃ¡ndar vigentes del catÃ¡logo para una simulaciÃ³n, sin usar la copia de la OP. */
    public Map<String, BigDecimal> tiemposActualesProducto(Long idProducto) {
        return Optional.ofNullable(persistencia.consultarUno(
                "SELECT horas_hombre_habilitacion teh,horas_hombre_mecanizado tem,horas_hombre_soldadura tes,horas_hombre_pintura tep,horas_hombre_ensamblaje tee,horas_hombre_despacho ted FROM producto WHERE id_producto=? AND activo=TRUE",
                (rs, n) -> {
                    Map<String, BigDecimal> actuales = new LinkedHashMap<>();
                    for (int i = 0; i < ETAPAS.size(); i++)
                        actuales.put(ETAPAS.get(i), rs.getBigDecimal(COLUMNAS_TIEMPO.get(i)));
                    return actuales;
                }, idProducto)).orElseGet(Map::of);
    }

    private void validarDetalle(Long idProducto, AsignacionPedido a) {
        var r = persistencia.consultar("SELECT d.id_producto,d.cantidad,d.cantidad_atendida,p.estado FROM pedido_detalle d JOIN pedido p ON p.id_pedido=d.id_pedido WHERE d.id_detalle=? AND d.activo=TRUE AND p.activo=TRUE FOR UPDATE",
                (rs, n) -> new DetalleFuente(rs.getLong("id_producto"), rs.getBigDecimal("cantidad"), rs.getBigDecimal("cantidad_atendida"), rs.getString("estado")), a.idDetalle()).stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("No existe una lÃ­nea de pedido activa con id " + a.idDetalle() + "."));
        if (!Objects.equals(r.idProducto(), idProducto))
            throw new ConflictoNegocioException("La lÃ­nea de pedido " + a.idDetalle() + " no corresponde al producto de esta OP.");
        BigDecimal yaAsignado = persistencia.escalar("SELECT COALESCE(SUM(aop.cantidad_asignada),0) FROM asignacion_op_pedido aop JOIN orden_produccion o ON o.id_orden=aop.id_orden WHERE aop.id_detalle=? AND o.activo=TRUE", BigDecimal.class, a.idDetalle());
        BigDecimal pendiente = r.cantidad().subtract(r.atendida()).subtract(yaAsignado == null ? BigDecimal.ZERO : yaAsignado);
        if (a.cantidad().compareTo(pendiente) > 0)
            throw new ConflictoNegocioException("La cantidad asignada supera lo pendiente de la lÃ­nea " + a.idDetalle() + " (" + pendiente + " unidades).");
    }

    void validarLotes(List<LoteSolicitado> lotes, Map<Long, BigDecimal> asignaciones) {
        validarLotes(lotes, asignaciones, BigDecimal.ZERO);
    }

    void validarLotes(List<LoteSolicitado> lotes, Map<Long, BigDecimal> asignaciones, BigDecimal stockProgramado) {
        if (lotes == null || lotes.isEmpty()) {
            throw new IllegalArgumentException("Cada OP debe iniciar con un lote; podrÃ¡s dividirlo desde el Plan Maestro.");
        }
        if (lotes.size() != 1)
            throw new IllegalArgumentException("Cada OP debe iniciar con un solo lote. Divide la cantidad desde la pantalla principal del Plan Maestro.");
        BigDecimal totalProducto = asignaciones.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).add(stockProgramado);
        validarPrecision(stockProgramado, "La cantidad para stock");
        asignaciones.values().forEach(cantidad -> validarPrecision(cantidad, "La cantidad del pedido"));
        BigDecimal cantidadMaximaLotes = totalProducto.setScale(0, RoundingMode.CEILING).max(BigDecimal.ONE);
        if (BigDecimal.valueOf(lotes.size()).compareTo(cantidadMaximaLotes) > 0)
            throw new IllegalArgumentException("La cantidad de lotes no puede superar las unidades programadas para ese producto.");
        Map<Long, BigDecimal> totalPorDetalle = new HashMap<>();
        BigDecimal totalStockLotes = BigDecimal.ZERO;
        Set<String> codigos = new HashSet<>();
        for (var lote : lotes) {
            if (lote == null || lote.codigo() == null || lote.codigo().isBlank() || !codigos.add(lote.codigo().trim()))
                throw new IllegalArgumentException("Cada lote necesita un codigo unico.");
            BigDecimal stockLote = Optional.ofNullable(lote.cantidadStock()).orElse(BigDecimal.ZERO);
            validarPrecision(stockLote, "La cantidad de stock por lote");
            if (stockLote.signum() < 0) throw new IllegalArgumentException("La cantidad para stock del lote no puede ser negativa.");
            totalStockLotes = totalStockLotes.add(stockLote);
            List<AsignacionLote> lineas = Optional.ofNullable(lote.asignaciones()).orElse(List.of());
            if (lineas.isEmpty() && stockLote.signum() == 0)
                throw new IllegalArgumentException("Cada lote debe cubrir pedidos o tener cantidad para stock.");
            Set<Long> detallesEnLote = new HashSet<>();
            for (var item : lineas) {
                if (item == null || item.idDetalle() == null || !detallesEnLote.add(item.idDetalle()))
                    throw new IllegalArgumentException("No repitas una linea de pedido dentro del lote.");
                BigDecimal solicitada = asignaciones.get(item.idDetalle());
                if (solicitada == null) throw new IllegalArgumentException("El lote contiene una linea que no pertenece a la OP.");
                if (item.cantidad() == null || item.cantidad().signum() <= 0)
                    throw new IllegalArgumentException("La cantidad asignada al lote debe ser positiva.");
                validarPrecision(item.cantidad(), "La cantidad del pedido por lote");
                totalPorDetalle.merge(item.idDetalle(), item.cantidad(), BigDecimal::add);
            }
        }
        if (totalPorDetalle.size() != asignaciones.size() || asignaciones.entrySet().stream().anyMatch(e -> totalPorDetalle.get(e.getKey()) == null || totalPorDetalle.get(e.getKey()).compareTo(e.getValue()) != 0))
            throw new IllegalArgumentException("Los lotes deben distribuir exactamente las cantidades asignadas a pedido.");
        if (totalStockLotes.compareTo(stockProgramado) != 0)
            throw new IllegalArgumentException("La suma de cantidad para stock de los lotes debe coincidir con la OP.");
    }

    private void validarPrecision(BigDecimal cantidad, String campo) {
        if (cantidad != null && cantidad.stripTrailingZeros().scale() > 4)
            throw new IllegalArgumentException(campo + " admite hasta cuatro decimales.");
    }

    private void guardarPlanTiempos(long idOrden, long idProducto, BigDecimal cantidad) {
        Map<String, BigDecimal> tiempos = Optional.ofNullable(persistencia.consultarUno("SELECT horas_hombre_habilitacion teh,horas_hombre_mecanizado tem,horas_hombre_soldadura tes,horas_hombre_pintura tep,horas_hombre_ensamblaje tee,horas_hombre_despacho ted FROM producto WHERE id_producto=? AND activo=TRUE", (rs, n) -> {
            Map<String, BigDecimal> m = new LinkedHashMap<>();
            for (int i = 0; i < ETAPAS.size(); i++) m.put(ETAPAS.get(i), rs.getBigDecimal(COLUMNAS_TIEMPO.get(i)));
            return m;
        }, idProducto)).orElseGet(Map::of);
        for (String etapa : ETAPAS) {
            BigDecimal porUnidad = Optional.ofNullable(tiempos.get(etapa)).orElse(BigDecimal.ZERO);
            persistencia.ejecutar("INSERT INTO orden_produccion_tiempo_plan(id_orden,etapa,horas_por_unidad,horas_hombre_estimadas,trabajadores_planeados,horas_semana_disponibles) VALUES(?,?,?,?,0,48)", idOrden, etapa, porUnidad, porUnidad.multiply(cantidad));
        }
    }

    private void validarCabecera(CrearPlan c) {
        if (c.codigo() == null || c.codigo().isBlank() || c.codigo().length() > 50)
            throw new IllegalArgumentException("El cÃ³digo de la orden maestra (mÃ¡x. 50) es obligatorio.");
        if (c.ordenes() == null || c.ordenes().isEmpty())
            throw new IllegalArgumentException("La orden maestra debe incluir al menos una OP.");
        if (c.secuencia() != null && c.secuencia() < 0)
            throw new IllegalArgumentException("La secuencia de planta debe ser cero o mayor.");
        if (c.fechaInicio() != null && c.fechaObjetivo() != null && c.fechaObjetivo().isBefore(c.fechaInicio()))
            throw new IllegalArgumentException("La fecha objetivo no puede ser anterior al inicio planificado.");
    }


    private long insertar(String sql, Object... args) {
        return persistencia.insertar(sql, args);
    }

    private boolean existe(String sql, Object arg) {
        Integer n = persistencia.escalar(sql, Integer.class, arg);
        return n != null && n > 0;
    }

    private String limpiar(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private String limitarConSufijo(String valor, String sufijo, int maximo) {
        int longitudBase = Math.max(0, maximo - sufijo.length());
        return valor.substring(0, Math.min(valor.length(), longitudBase)) + sufijo;
    }

    private String valorO(String s, String alternativo) {
        return s == null || s.isBlank() ? alternativo : s.trim();
    }

    record OrdenParaRetirar(Long id, Long idProducto, BigDecimal cantidad, BigDecimal entregada, BigDecimal stock, String estado) { }
    record LoteParaRetirar(Long id, BigDecimal cantidad, BigDecimal stock) { }
    record AvanceEtapaLote(String etapa, BigDecimal cantidad) { }
    record AsignacionOpExistente(Long idDetalle, BigDecimal cantidad) { }
    record MaterialSalida(Long idInventario, BigDecimal cantidad) { }
    private record DetalleFuente(Long idProducto, BigDecimal cantidad, BigDecimal atendida, String estado) {
    }

    private record PlanCabecera(Long id, String codigo, String descripcion, String prioridad, LocalDate inicio,
                                LocalDate objetivo, Integer secuencia, String estado, String observacion) {
    }

    private record OrdenCabecera(Long id, Long idProducto, String sku, String producto, String prioridad, BigDecimal programada,
                                 BigDecimal entregada, BigDecimal stock, String estado) {
    }

    private record LoteCabecera(Long id, String codigo, BigDecimal programada, BigDecimal stock, BigDecimal producida, String estado) {
    }

    private record LoteParaDividir(Long id, String codigo, BigDecimal cantidad, BigDecimal stock,
                                   BigDecimal producida, String sku) {
    }

    private record OrdenParaDividir(String estado, BigDecimal cantidadProgramada) {
    }

    private record AsignacionOrden(Long idOrden, AsignacionVista asignacion) {
    }

    private record AvanceOrden(Long idOrden, AvanceLoteVista avance) {
    }

    private record LoteOrden(Long idOrden, LoteCabecera lote) {
    }

    private record AsignacionLoteVista(Long idLote, AsignacionVista asignacion) {
    }

    record AsignacionLoteExistente(Long id, Long idDetalle, BigDecimal cantidad) {
    }

    private record MovimientoAsignacionLote(AsignacionLoteExistente origen, BigDecimal cantidad) {
    }

    public record CrearPlan(String codigo, String descripcion, String prioridad, LocalDate fechaInicio,
                            LocalDate fechaObjetivo, Integer secuencia, String observacion,
                            List<OrdenSolicitada> ordenes) {
    }

    public record OrdenSolicitada(Long idProducto, String prioridad, String tipoProduccion, BigDecimal cantidadStock,
                                  List<AsignacionPedido> asignaciones, List<LoteSolicitado> lotes) {
    }

    public record AsignacionPedido(Long idDetalle, BigDecimal cantidad) {
    }

    public record LoteSolicitado(String codigo, String observacion, BigDecimal cantidadStock, List<AsignacionLote> asignaciones) {
    }

    public record AsignacionLote(Long idDetalle, BigDecimal cantidad) {
    }

    public record PlanResumen(Long id, String codigo, String descripcion, String prioridad, LocalDate fechaInicio,
                              LocalDate fechaObjetivo, Integer secuencia, String estado, Integer cantidadOrdenes,
                              BigDecimal cantidadProgramada) {
    }

    public record PlanDetalle(Long id, String codigo, String descripcion, String prioridad, LocalDate fechaInicio,
                              LocalDate fechaObjetivo, Integer secuencia, String estado, String observacion,
                              List<CapacidadPlanVista> capacidades, List<OrdenVista> ordenes) {
    }

    public record CapacidadPlanVista(String etapa, Integer trabajadoresDisponibles, BigDecimal horasSemana, Boolean configurada) {
    }

    public record OrdenVista(Long id, Long idProducto, String codigoProducto, String producto, String prioridad,
                             BigDecimal cantidadProgramada, BigDecimal cantidadEntregada, BigDecimal cantidadStock, String estado,
                              List<AsignacionVista> pedidos, List<TiempoPlanVista> tiempos,
                              List<AvanceLoteVista> avancesPorLote, List<LoteVista> lotes) {
    }

    public record AsignacionVista(Long idDetalle, Long idPedido, String codigoPedido, BigDecimal cantidadAsignada) {
    }

    public record AsignacionActiva(Long idDetalle, BigDecimal cantidadAsignada) { }

    public record TiempoPlanVista(Long idOrden, String etapa, BigDecimal horasPorUnidad,
                                  BigDecimal horasHombreEstimadas, Integer trabajadoresPlaneados, BigDecimal horasSemanaDisponibles) {
    }

    public record AvanceLoteVista(Long idLote, String etapa, BigDecimal cantidadProcesada, BigDecimal horasRegistradas) {
    }

    public record LoteVista(Long id, String codigo, BigDecimal cantidadProgramada, BigDecimal cantidadStock, BigDecimal cantidadProducida,
                            String estado, List<AsignacionVista> pedidos) {
    }
}
