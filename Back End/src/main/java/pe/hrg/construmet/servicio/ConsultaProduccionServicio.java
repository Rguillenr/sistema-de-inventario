package pe.hrg.construmet.servicio;
import java.time.LocalDateTime;
import java.util.ArrayList;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import pe.hrg.construmet.dto.PaginaRespuesta;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Consultas de lectura para las Ã³rdenes de producciÃ³n y el inventario en proceso. */
@Transactional(readOnly = true)
public class ConsultaProduccionServicio {
    private final ConsultaJpa persistencia;

    public ConsultaProduccionServicio(ConsultaJpa persistencia) {
        this.persistencia = persistencia;
    }

    public PaginaRespuesta<OrdenResumen> listarOrdenes(String buscar, String estado, Long idMaestra,
                                                       Long idPedido, int pagina, int tamanio) {
        int page = Math.max(0, pagina);
        int size = Math.clamp(tamanio, 1, 100);
        StringBuilder filtro = new StringBuilder(" WHERE o.activo=TRUE");
        List<Object> args = new ArrayList<>();
        if (estado != null && !estado.isBlank()) {
            filtro.append(" AND UPPER(o.estado)=UPPER(?)");
            args.add(estado.trim());
        }
        if (idMaestra != null) {
            filtro.append(" AND o.id_orden_maestra=?");
            args.add(idMaestra);
        }
        if (idPedido != null) {
            filtro.append(" AND EXISTS (SELECT 1 FROM asignacion_op_pedido ap JOIN pedido_detalle pd ON pd.id_detalle=ap.id_detalle WHERE ap.id_orden=o.id_orden AND pd.id_pedido=?)");
            args.add(idPedido);
        }
        if (buscar != null && !buscar.isBlank()) {
            filtro.append(" AND (CAST(o.id_orden AS CHAR) LIKE ? OR p.Codigo_SKU LIKE ? OR p.Nombre LIKE ? OR m.codigo LIKE ?)");
            String term = "%" + buscar.trim() + "%";
            args.add(term); args.add(term); args.add(term); args.add(term);
        }
        long total = valorLong("SELECT COUNT(*) FROM orden_produccion o JOIN producto p ON p.id_producto=o.id_producto LEFT JOIN orden_maestra_produccion m ON m.id_orden_maestra=o.id_orden_maestra" + filtro, args);
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size); pageArgs.add((long) page * size);
        List<OrdenResumen> rows = persistencia.consultar("SELECT o.id_orden,o.id_orden_maestra,m.codigo codigo_maestra,o.id_producto,p.Codigo_SKU,p.Nombre producto,o.prioridad,o.cantidad_programada,o.cantidad_entregada,o.fecha_inicio,o.fecha_entrega,o.estado FROM orden_produccion o JOIN producto p ON p.id_producto=o.id_producto LEFT JOIN orden_maestra_produccion m ON m.id_orden_maestra=o.id_orden_maestra" + filtro + " ORDER BY COALESCE(m.secuencia_plan,2147483647),o.secuencia_plan,FIELD(UPPER(COALESCE(o.prioridad,'NORMAL')),'URGENTE','ALTA','NORMAL','BAJA'),o.id_orden DESC LIMIT ? OFFSET ?",
                (rs, n) -> new OrdenResumen(rs.getLong("id_orden"), rs.getObject("id_orden_maestra", Long.class), rs.getString("codigo_maestra"), rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("producto"), rs.getString("prioridad"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_entregada"), rs.getDate("fecha_inicio"), rs.getDate("fecha_entrega"), rs.getString("estado")), pageArgs.toArray());
        return new PaginaRespuesta<>(rows, page, size, total, (int) Math.ceil((double) total / size));
    }

    public OrdenDetalle obtenerOrden(Long id) {
        OrdenResumen op = persistencia.consultarUno("SELECT o.id_orden,o.id_orden_maestra,m.codigo codigo_maestra,o.id_producto,p.Codigo_SKU,p.Nombre producto,o.prioridad,o.cantidad_programada,o.cantidad_entregada,o.fecha_inicio,o.fecha_entrega,o.estado FROM orden_produccion o JOIN producto p ON p.id_producto=o.id_producto LEFT JOIN orden_maestra_produccion m ON m.id_orden_maestra=o.id_orden_maestra WHERE o.id_orden=? AND o.activo=TRUE",
                (rs, n) -> new OrdenResumen(rs.getLong("id_orden"), rs.getObject("id_orden_maestra", Long.class), rs.getString("codigo_maestra"), rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("producto"), rs.getString("prioridad"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_entregada"), rs.getDate("fecha_inicio"), rs.getDate("fecha_entrega"), rs.getString("estado")), id);
        if (op == null) throw new RecursoNoEncontradoException("No existe una orden de producciÃ³n activa con id " + id + ".");
        List<AsignacionPedido> pedidos = persistencia.consultar("SELECT a.id_detalle,d.id_pedido,p.codigo_pedido,c.razon_social cliente,d.id_producto,a.cantidad_asignada,d.cantidad,d.cantidad_atendida,d.descripcion_configuracion,d.lleva_componentes_ensamblaje,comp.componentes_resumen FROM asignacion_op_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle JOIN pedido p ON p.id_pedido=d.id_pedido JOIN cliente c ON c.id_cliente=p.id_cliente LEFT JOIN (SELECT x.id_detalle_pedido,GROUP_CONCAT(CONCAT(i.Codigo_Inv,' x ',x.cantidad_por_unidad) ORDER BY i.Nombre SEPARATOR ', ') componentes_resumen FROM pedido_detalle_componente_ensamblaje x JOIN inventario i ON i.id_inventario=x.id_inventario AND i.TIP_INV='ENSAMBLAJE' GROUP BY x.id_detalle_pedido) comp ON comp.id_detalle_pedido=d.id_detalle WHERE a.id_orden=? ORDER BY p.fecha_emision,p.id_pedido,d.id_detalle",
                (rs, n) -> new AsignacionPedido(rs.getLong("id_detalle"), rs.getLong("id_pedido"), rs.getString("codigo_pedido"), rs.getString("cliente"), rs.getBigDecimal("cantidad_asignada"), rs.getBigDecimal("cantidad"), rs.getBigDecimal("cantidad_atendida"),rs.getString("descripcion_configuracion"),rs.getBoolean("lleva_componentes_ensamblaje"),rs.getString("componentes_resumen")), id);
        List<LoteProduccion> lotes = persistencia.consultar("SELECT id_lote,codigo_lote,cantidad_programada,cantidad_producida,estado,fecha_inicio FROM lote_produccion WHERE id_orden=? ORDER BY secuencia_lote,id_lote",
                (rs, n) -> new LoteProduccion(rs.getLong("id_lote"), rs.getString("codigo_lote"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_producida"), rs.getString("estado"), rs.getObject("fecha_inicio", LocalDateTime.class), persistencia.consultar("SELECT a.id_detalle,d.id_pedido,p.codigo_pedido,c.razon_social cliente,a.cantidad_asignada FROM asignacion_lote_pedido a JOIN pedido_detalle d ON d.id_detalle=a.id_detalle JOIN pedido p ON p.id_pedido=d.id_pedido JOIN cliente c ON c.id_cliente=p.id_cliente WHERE a.id_lote=? ORDER BY d.id_detalle",
                        (x, i) -> new AsignacionLote(x.getLong("id_detalle"), x.getLong("id_pedido"), x.getString("codigo_pedido"), x.getString("cliente"), x.getBigDecimal("cantidad_asignada")), rs.getLong("id_lote"))), id);
        List<TiempoPlan> tiempos = persistencia.consultar("SELECT etapa,horas_por_unidad,horas_hombre_estimadas,trabajadores_planeados FROM orden_produccion_tiempo_plan WHERE id_orden=? ORDER BY FIELD(etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                (rs, n) -> new TiempoPlan(rs.getString("etapa"), rs.getBigDecimal("horas_por_unidad"), rs.getBigDecimal("horas_hombre_estimadas"), rs.getInt("trabajadores_planeados")), id);
        List<AvanceEtapa> avances = persistencia.consultar("SELECT etapa,COALESCE(SUM(cantidad_procesada),0) cantidad_procesada,COALESCE(SUM(horas),0) horas_registradas FROM registro_prod_hab WHERE id_orden=? AND activo=TRUE GROUP BY etapa ORDER BY FIELD(etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                (rs, n) -> new AvanceEtapa(rs.getString("etapa"), rs.getBigDecimal("cantidad_procesada"), rs.getBigDecimal("horas_registradas")), id);
        return new OrdenDetalle(op, pedidos, lotes, tiempos, avances);
    }

    public PaginaRespuesta<SaldoProceso> listarSaldosProceso(String buscar, String etapa, Long idOrden,
                                                             int pagina, int tamanio) {
        int page = Math.max(0, pagina);
        int size = Math.clamp(tamanio, 1, 100);
        StringBuilder filtro = new StringBuilder(" WHERE o.activo=TRUE AND p.activo=TRUE");
        List<Object> args = new ArrayList<>();
        if (etapa != null && !etapa.isBlank()) { filtro.append(" AND UPPER(ph.etapa)=UPPER(?)"); args.add(etapa.trim()); }
        if (idOrden != null) { filtro.append(" AND ph.id_orden=?"); args.add(idOrden); }
        if (buscar != null && !buscar.isBlank()) {
            filtro.append(" AND (p.Codigo_SKU LIKE ? OR p.Nombre LIKE ? OR o.id_orden_maestra IN (SELECT id_orden_maestra FROM orden_maestra_produccion WHERE codigo LIKE ?))");
            String term = "%" + buscar.trim() + "%"; args.add(term); args.add(term); args.add(term);
        }
        String from = " FROM inventario_ph ph JOIN producto p ON p.id_producto=ph.id_producto JOIN orden_produccion o ON o.id_orden=ph.id_orden LEFT JOIN lote_produccion l ON l.id_lote=ph.id_lote LEFT JOIN orden_maestra_produccion m ON m.id_orden_maestra=o.id_orden_maestra";
        long total = valorLong("SELECT COUNT(*)" + from + filtro, args);
        List<Object> pageArgs = new ArrayList<>(args); pageArgs.add(size); pageArgs.add((long) page * size);
        List<SaldoProceso> rows = persistencia.consultar("SELECT ph.id_inventario_ph,ph.id_producto,p.Codigo_SKU,p.Nombre producto,ph.id_orden,m.codigo codigo_maestra,ph.id_lote,l.codigo_lote,ph.etapa,ph.cantidad,ph.actualizado_en" + from + filtro + " ORDER BY o.id_orden,ph.id_lote,FIELD(ph.etapa,'HABILITADO','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO') LIMIT ? OFFSET ?",
                (rs, n) -> new SaldoProceso(rs.getLong("id_inventario_ph"), rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("producto"), rs.getLong("id_orden"), rs.getString("codigo_maestra"), rs.getObject("id_lote", Long.class), rs.getString("codigo_lote"), rs.getString("etapa"), rs.getBigDecimal("cantidad"), rs.getObject("actualizado_en", LocalDateTime.class)), pageArgs.toArray());
        return new PaginaRespuesta<>(rows, page, size, total, (int) Math.ceil((double) total / size));
    }

    public PaginaRespuesta<MovimientoProceso> listarMovimientosProceso(LocalDate desde, LocalDate hasta,
                                                                       Long idProducto, Long idOrden,
                                                                       Long idLote, String etapa,
                                                                       int pagina, int tamanio) {
        if (desde != null && hasta != null && hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha hasta debe ser igual o posterior a desde.");
        int page = Math.max(0, pagina);
        int size = Math.clamp(tamanio, 1, 100);
        StringBuilder filtro = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (desde != null) { filtro.append(" AND DATE(r.fecha_movimiento)>=?"); args.add(desde); }
        if (hasta != null) { filtro.append(" AND DATE(r.fecha_movimiento)<=?"); args.add(hasta); }
        if (idProducto != null) { filtro.append(" AND r.id_producto=?"); args.add(idProducto); }
        if (idOrden != null) { filtro.append(" AND r.id_orden=?"); args.add(idOrden); }
        if (idLote != null) { filtro.append(" AND r.id_lote=?"); args.add(idLote); }
        if (etapa != null && !etapa.isBlank()) { filtro.append(" AND (UPPER(r.etapa_origen)=UPPER(?) OR UPPER(r.etapa_destino)=UPPER(?))"); args.add(etapa.trim()); args.add(etapa.trim()); }
        String from = " FROM registro_inv_ph r JOIN producto p ON p.id_producto=r.id_producto JOIN orden_produccion o ON o.id_orden=r.id_orden LEFT JOIN lote_produccion l ON l.id_lote=r.id_lote LEFT JOIN trabajador t ON t.id_trabajador=r.id_trabajador";
        long total = valorLong("SELECT COUNT(*)" + from + filtro, args);
        List<Object> pageArgs = new ArrayList<>(args); pageArgs.add(size); pageArgs.add((long) page * size);
        List<MovimientoProceso> rows = persistencia.consultar("SELECT r.id_registro_inv_ph,r.fecha_movimiento,r.id_producto,p.Codigo_SKU,p.Nombre producto,r.id_orden,r.id_lote,l.codigo_lote,r.etapa_origen,r.etapa_destino,r.tipo,r.cantidad_solicitada,r.cantidad_aplicada,r.stock_resultante,r.id_trabajador,TRIM(CONCAT(COALESCE(t.nombres,''),' ',COALESCE(t.apellidos,''))) trabajador,r.estado,r.observacion" + from + filtro + " ORDER BY r.fecha_movimiento DESC,r.id_registro_inv_ph DESC LIMIT ? OFFSET ?",
                (rs, n) -> new MovimientoProceso(rs.getLong("id_registro_inv_ph"), rs.getObject("fecha_movimiento", LocalDateTime.class), rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("producto"), rs.getLong("id_orden"), rs.getObject("id_lote", Long.class), rs.getString("codigo_lote"), rs.getString("etapa_origen"), rs.getString("etapa_destino"), rs.getString("tipo"), rs.getBigDecimal("cantidad_solicitada"), rs.getBigDecimal("cantidad_aplicada"), rs.getBigDecimal("stock_resultante"), rs.getObject("id_trabajador", Long.class), rs.getString("trabajador"), rs.getString("estado"), rs.getString("observacion")), pageArgs.toArray());
        return new PaginaRespuesta<>(rows, page, size, total, (int) Math.ceil((double) total / size));
    }

    public PaginaRespuesta<SaldoInventarioFinal> listarSaldosFinales(String tipo, String buscar, int pagina, int tamanio) {
        boolean et = normalizarInventario(tipo).equals("ET");
        String tabla = et ? "inventario_et" : "inventario_pt";
        int page = Math.max(0, pagina), size = Math.clamp(tamanio, 1, 100);
        StringBuilder filtro = new StringBuilder(" WHERE i.cantidad>0");
        List<Object> args = new ArrayList<>();
        if (buscar != null && !buscar.isBlank()) {
            filtro.append(" AND (p.Codigo_SKU LIKE ? OR p.Nombre LIKE ? OR CAST(i.id_orden AS CHAR) LIKE ? OR l.codigo_lote LIKE ? OR m.codigo LIKE ?)");
            String term = "%" + buscar.trim() + "%";
            for (int i = 0; i < 5; i++) args.add(term);
        }
        String from = " FROM " + tabla + " i JOIN producto p ON p.id_producto=i.id_producto LEFT JOIN orden_produccion o ON o.id_orden=i.id_orden LEFT JOIN orden_maestra_produccion m ON m.id_orden_maestra=o.id_orden_maestra LEFT JOIN lote_produccion l ON l.id_lote=i.id_lote";
        if (!et) from += " LEFT JOIN pedido_detalle d ON d.id_detalle=i.id_detalle_pedido LEFT JOIN pedido pe ON pe.id_pedido=d.id_pedido";
        long total = valorLong("SELECT COUNT(*)" + from + filtro, args);
        List<Object> pageArgs = new ArrayList<>(args); pageArgs.add(size); pageArgs.add((long) page * size);
        String pedido = et ? "CAST(NULL AS CHAR)" : "pe.codigo_pedido";
        List<SaldoInventarioFinal> rows = persistencia.consultar("SELECT i.id_producto,p.Codigo_SKU,p.Nombre producto,i.id_orden,m.codigo codigo_maestra,i.id_lote,l.codigo_lote," + pedido + " codigo_pedido,i.cantidad,i.actualizado_en" + from + filtro + " ORDER BY p.Nombre,o.id_orden,l.codigo_lote LIMIT ? OFFSET ?",
                (rs, n) -> new SaldoInventarioFinal(rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("producto"), rs.getObject("id_orden", Long.class), rs.getString("codigo_maestra"), rs.getObject("id_lote", Long.class), rs.getString("codigo_lote"), rs.getString("codigo_pedido"), rs.getBigDecimal("cantidad"), rs.getObject("actualizado_en", LocalDateTime.class)), pageArgs.toArray());
        return new PaginaRespuesta<>(rows, page, size, total, (int) Math.ceil((double) total / size));
    }

    public PaginaRespuesta<MovimientoInventarioFinal> listarMovimientosFinales(String tipo, LocalDate desde, LocalDate hasta,
            String buscar, Long idTrabajador, int pagina, int tamanio) {
        if (desde != null && hasta != null && hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha hasta debe ser igual o posterior a desde.");
        boolean et = normalizarInventario(tipo).equals("ET");
        String tabla = et ? "registro_inv_et" : "registro_inv_pt";
        String pk = et ? "id_registro_inv_et" : "id_registro_inv_pt";
        int page = Math.max(0, pagina), size = Math.clamp(tamanio, 1, 100);
        StringBuilder filtro = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (desde != null) { filtro.append(" AND DATE(r.fecha_movimiento)>=?"); args.add(desde); }
        if (hasta != null) { filtro.append(" AND DATE(r.fecha_movimiento)<=?"); args.add(hasta); }
        if (idTrabajador != null) { filtro.append(" AND r.id_trabajador=?"); args.add(idTrabajador); }
        if (buscar != null && !buscar.isBlank()) {
            filtro.append(" AND (p.Codigo_SKU LIKE ? OR p.Nombre LIKE ? OR r.referencia LIKE ? OR l.codigo_lote LIKE ? OR CAST(r.id_orden AS CHAR) LIKE ?");
            String term = "%" + buscar.trim() + "%"; for (int i = 0; i < 5; i++) args.add(term);
            if (!et) { filtro.append(" OR CAST(r.id_detalle_pedido AS CHAR) LIKE ?"); args.add(term); }
            filtro.append(")");
        }
        String from = " FROM " + tabla + " r JOIN producto p ON p.id_producto=r.id_producto LEFT JOIN lote_produccion l ON l.id_lote=r.id_lote LEFT JOIN trabajador t ON t.id_trabajador=r.id_trabajador";
        if (!et) from += " LEFT JOIN pedido_detalle d ON d.id_detalle=r.id_detalle_pedido LEFT JOIN pedido pe ON pe.id_pedido=d.id_pedido";
        long total = valorLong("SELECT COUNT(*)" + from + filtro, args);
        List<Object> pageArgs = new ArrayList<>(args); pageArgs.add(size); pageArgs.add((long) page * size);
        String codigoPedido = et ? "CAST(NULL AS CHAR)" : "pe.codigo_pedido";
        List<MovimientoInventarioFinal> rows = persistencia.consultar("SELECT r." + pk + " id,r.fecha_movimiento,r.id_producto,p.Codigo_SKU,p.Nombre producto,r.id_orden,r.id_lote,l.codigo_lote," + codigoPedido + " codigo_pedido,r.tipo,r.cantidad_solicitada,r.cantidad_aplicada,r.stock_resultante,r.id_trabajador,TRIM(CONCAT(COALESCE(t.nombres,''),' ',COALESCE(t.apellidos,''))) trabajador,r.referencia,r.estado,r.observacion" + from + filtro + " ORDER BY r.fecha_movimiento DESC,r." + pk + " DESC LIMIT ? OFFSET ?",
                (rs, n) -> new MovimientoInventarioFinal(rs.getLong("id"), rs.getObject("fecha_movimiento", LocalDateTime.class), rs.getLong("id_producto"), rs.getString("Codigo_SKU"), rs.getString("producto"), rs.getObject("id_orden", Long.class), rs.getObject("id_lote", Long.class), rs.getString("codigo_lote"), rs.getString("codigo_pedido"), rs.getString("tipo"), rs.getBigDecimal("cantidad_solicitada"), rs.getBigDecimal("cantidad_aplicada"), rs.getBigDecimal("stock_resultante"), rs.getObject("id_trabajador", Long.class), rs.getString("trabajador"), rs.getString("referencia"), rs.getString("estado"), rs.getString("observacion")), pageArgs.toArray());
        return new PaginaRespuesta<>(rows, page, size, total, (int) Math.ceil((double) total / size));
    }

    private String normalizarInventario(String tipo) {
        if (tipo == null || (!tipo.equalsIgnoreCase("ET") && !tipo.equalsIgnoreCase("PT"))) throw new IllegalArgumentException("El inventario debe ser ET o PT.");
        return tipo.toUpperCase();
    }

    private long valorLong(String sql, List<Object> args) {
        Long value = persistencia.escalar(sql, Long.class, args.toArray());
        return value == null ? 0 : value;
    }

    public record OrdenResumen(Long id, Long idOrdenMaestra, String codigoMaestra, Long idProducto,
                               String codigoProducto, String producto, String prioridad, BigDecimal cantidadProgramada,
                               BigDecimal cantidadEntregada, LocalDate fechaInicio, LocalDate fechaEntrega,
                               String estado) { }
    public record OrdenDetalle(OrdenResumen orden, List<AsignacionPedido> pedidos, List<LoteProduccion> lotes,
                               List<TiempoPlan> tiempos, List<AvanceEtapa> avances) { }
    public record AsignacionPedido(Long idDetalle, Long idPedido, String codigoPedido, String cliente,
                                   BigDecimal cantidadAsignada, BigDecimal cantidadSolicitada,
                                   BigDecimal cantidadAtendida,String descripcionConfiguracion,boolean llevaComponentesEnsamblaje,String componentesResumen) { }
    public record AsignacionLote(Long idDetalle, Long idPedido, String codigoPedido, String cliente,
                                 BigDecimal cantidadAsignada) { }
    public record LoteProduccion(Long id, String codigo, BigDecimal cantidadProgramada,
                                 BigDecimal cantidadProducida, String estado, LocalDateTime fechaInicio,
                                 List<AsignacionLote> pedidos) { }
    public record TiempoPlan(String etapa, BigDecimal horasPorUnidad, BigDecimal horasHombreEstimadas,
                             Integer trabajadoresPlaneados) { }
    public record AvanceEtapa(String etapa, BigDecimal cantidadProcesada, BigDecimal horasRegistradas) { }
    public record SaldoProceso(Long id, Long idProducto, String codigoProducto, String producto, Long idOrden,
                               String codigoMaestra, Long idLote, String codigoLote, String etapa,
                               BigDecimal cantidad, LocalDateTime actualizadoEn) { }
    public record MovimientoProceso(Long id, LocalDateTime fecha, Long idProducto, String codigoProducto,
                                    String producto, Long idOrden, Long idLote, String codigoLote,
                                    String etapaOrigen, String etapaDestino, String tipo,
                                    BigDecimal cantidadSolicitada, BigDecimal cantidadAplicada,
                                    BigDecimal saldoResultante, Long idTrabajador, String trabajador,
                                    String estado, String observacion) { }
    public record SaldoInventarioFinal(Long idProducto, String codigoProducto, String producto, Long idOrden,
            String codigoMaestra, Long idLote, String codigoLote, String codigoPedido, BigDecimal cantidad, LocalDateTime actualizadoEn) { }
    public record MovimientoInventarioFinal(Long id, LocalDateTime fecha, Long idProducto, String codigoProducto,
            String producto, Long idOrden, Long idLote, String codigoLote, String codigoPedido, String tipo,
            BigDecimal cantidadSolicitada, BigDecimal cantidadAplicada, BigDecimal saldoResultante,
            Long idTrabajador, String trabajador, String referencia, String estado, String observacion) { }
}
