package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.dto.PaginaRespuesta;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Lectura de OP, avances y los tres saldos desde el esquema unificado V4. */
@Service
@Transactional(readOnly=true)
public class ConsultaProduccionV4Servicio {
    private final ConsultaJpa db;
    public ConsultaProduccionV4Servicio(ConsultaJpa db){this.db=db;}

    public PaginaRespuesta<OrdenResumen> listarOrdenes(String buscar,String estado,Long idMaestra,Long idPedido,int pagina,int tamanio){
        int page=Math.max(0,pagina),size=Math.clamp(tamanio,1,100); StringBuilder w=new StringBuilder(" WHERE o.estado<>'CANCELADA'"); List<Object>a=new ArrayList<>();
        if(estado!=null&&!estado.isBlank()){w.append(" AND o.estado=?");a.add(estado.trim().toUpperCase(Locale.ROOT));}
        if(idMaestra!=null){w.append(" AND o.id_pmp=?");a.add(idMaestra);}
        if(idPedido!=null){w.append(" AND EXISTS(SELECT 1 FROM pedido_detalle d JOIN orden_produccion_modelo x ON x.id_modelo=d.id_modelo WHERE d.id_pedido=? AND d.id_producto=o.id_producto AND x.id_op=o.id_op)");a.add(idPedido);}
        if(buscar!=null&&!buscar.isBlank()){String q="%"+buscar.trim()+"%";w.append(" AND (o.codigo LIKE ? OR p.sku LIKE ? OR p.nombre LIKE ? OR m.codigo LIKE ?)");a.add(q);a.add(q);a.add(q);a.add(q);}
        String from=" FROM orden_produccion o JOIN producto p ON p.id_producto=o.id_producto JOIN orden_maestra_produccion m ON m.id_pmp=o.id_pmp";
        long total=nvl(db.escalar("SELECT COUNT(*)"+from+w,Long.class,a.toArray())); List<Object> pa=new ArrayList<>(a);pa.add(size);pa.add((long)page*size);
        List<OrdenResumen> rows=db.consultar("SELECT o.id_op,o.id_pmp,m.codigo codigo_maestra,o.id_producto,p.sku,p.nombre,o.prioridad,COALESCE(SUM(om.cantidad_programada),0) cantidad,COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_op=o.id_op AND r.tipo='DESPACHO'),0) entregada,o.estado"+from+" LEFT JOIN orden_produccion_modelo om ON om.id_op=o.id_op"+w+" GROUP BY o.id_op ORDER BY m.fecha_inicio_planificada,o.secuencia_pmp LIMIT ? OFFSET ?",
                (r,n)->new OrdenResumen(r.getLong("id_op"),r.getLong("id_pmp"),r.getString("codigo_maestra"),r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getString("prioridad"),r.getBigDecimal("cantidad"),r.getBigDecimal("entregada"),r.getString("estado")),pa.toArray());
        return new PaginaRespuesta<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public OrdenDetalle obtenerOrden(Long id){
        OrdenResumen op=db.consultarUno("SELECT o.id_op,o.id_pmp,m.codigo codigo_maestra,o.id_producto,p.sku,p.nombre,o.prioridad,COALESCE(SUM(om.cantidad_programada),0) cantidad,COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_op=o.id_op AND r.tipo='DESPACHO'),0) entregada,o.estado FROM orden_produccion o JOIN orden_maestra_produccion m ON m.id_pmp=o.id_pmp JOIN producto p ON p.id_producto=o.id_producto LEFT JOIN orden_produccion_modelo om ON om.id_op=o.id_op WHERE o.id_op=? GROUP BY o.id_op",
                (r,n)->new OrdenResumen(r.getLong("id_op"),r.getLong("id_pmp"),r.getString("codigo_maestra"),r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getString("prioridad"),r.getBigDecimal("cantidad"),r.getBigDecimal("entregada"),r.getString("estado")),id);
        if(op==null)throw new RecursoNoEncontradoException("No existe la OP indicada.");
        List<AsignacionPedido> pedidos=db.consultar("SELECT d.id_detalle_pedido,d.id_pedido,p.codigo_pedido,c.razon_social,om.id_modelo,SUM(r.cantidad) cantidad,d.cantidad,COALESCE((SELECT SUM(x.cantidad) FROM registro_inv_produccion x WHERE x.id_detalle_pedido=d.id_detalle_pedido AND x.tipo='DESPACHO'),0) atendido FROM registro_inv_produccion r JOIN pedido_detalle d ON d.id_detalle_pedido=r.id_detalle_pedido JOIN pedido p ON p.id_pedido=d.id_pedido JOIN cliente c ON c.id_cliente=p.id_cliente JOIN orden_produccion_modelo om ON om.id_op=r.id_op AND om.id_modelo=r.id_modelo WHERE r.id_op=? AND r.tipo='DESPACHO' GROUP BY d.id_detalle_pedido,r.id_modelo ORDER BY p.fecha_emision,p.codigo_pedido,d.id_detalle_pedido",
                (r,n)->new AsignacionPedido(r.getLong("id_detalle_pedido"),r.getLong("id_pedido"),r.getString("codigo_pedido"),r.getString("razon_social"),r.getBigDecimal("cantidad"),r.getBigDecimal("cantidad"),r.getBigDecimal("atendido"),null,false,null),id);
        List<LoteProduccion> lotes=db.consultar("SELECT l.id_lote,l.codigo_lote,l.cantidad_programada,l.estado,l.creado_en,COALESCE((SELECT MAX(t.cantidad) FROM (SELECT area,SUM(cantidad) cantidad FROM registro_inv_produccion a WHERE a.id_lote=l.id_lote AND a.tipo='AVANCE_AREA' GROUP BY area) t),0) producida FROM lote_produccion l WHERE l.id_op=? ORDER BY l.secuencia,l.id_lote",
                (r,n)->new LoteProduccion(r.getLong("id_lote"),r.getString("codigo_lote"),r.getBigDecimal("cantidad_programada"),r.getBigDecimal("producida"),r.getString("estado"),r.getObject("creado_en",LocalDateTime.class),List.of()),id);
        List<TiempoPlan> tiempos=db.consultar("SELECT t.area,SUM(om.cantidad_programada*t.horas) horas FROM orden_produccion_modelo om JOIN producto_modelo pm ON pm.id_modelo=om.id_modelo JOIN producto p ON p.id_producto=pm.id_producto JOIN (SELECT id_producto,'HABILITACION' area,horas_hombre_habilitacion horas FROM producto UNION ALL SELECT id_producto,'MECANIZADO',horas_hombre_mecanizado FROM producto UNION ALL SELECT id_producto,'SOLDADURA',horas_hombre_soldadura FROM producto UNION ALL SELECT id_producto,'PINTURA',horas_hombre_pintura FROM producto UNION ALL SELECT id_producto,'ENSAMBLAJE',horas_hombre_ensamblaje FROM producto UNION ALL SELECT id_producto,'DESPACHO',horas_hombre_despacho FROM producto) t ON t.id_producto=p.id_producto WHERE om.id_op=? GROUP BY t.area ORDER BY FIELD(t.area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                (r,n)->new TiempoPlan(r.getString("area"),null,r.getBigDecimal("horas"),null),id);
        List<ModeloOrden> modelos=db.consultar("SELECT om.id_modelo,pm.codigo_modelo,pm.nombre,om.destino,om.fase_objetivo_stock,om.cantidad_programada,GROUP_CONCAT(DISTINCT d.area ORDER BY FIELD(d.area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE')) areas FROM orden_produccion_modelo om JOIN producto_modelo pm ON pm.id_modelo=om.id_modelo LEFT JOIN producto_detalle d ON d.id_modelo=pm.id_modelo AND d.activo=1 WHERE om.id_op=? GROUP BY om.id_op_modelo ORDER BY pm.codigo_modelo,om.destino,om.fase_objetivo_stock",
                (r,n)->new ModeloOrden(r.getLong("id_modelo"),r.getString("codigo_modelo"),r.getString("nombre"),r.getString("destino"),r.getString("fase_objetivo_stock"),r.getBigDecimal("cantidad_programada"),r.getString("areas")==null?List.of():Arrays.asList(r.getString("areas").split(","))),id);
        List<AvanceEtapa> avances=db.consultar("SELECT area,COALESCE(SUM(cantidad),0) cantidad,COALESCE(SUM(horas_reales),0) horas FROM registro_inv_produccion WHERE id_op=? AND tipo='AVANCE_AREA' GROUP BY area ORDER BY FIELD(area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                (r,n)->new AvanceEtapa(r.getString("area"),r.getBigDecimal("cantidad"),r.getBigDecimal("horas")),id);
        return new OrdenDetalle(op,pedidos,lotes,tiempos,avances,modelos);
    }

    public List<LineaDespacho> lineasDespachables(Long idOp) {
        return db.consultar("SELECT d.id_detalle_pedido,d.id_pedido,p.codigo_pedido,c.razon_social,d.id_modelo,m.codigo_modelo,m.nombre nombre_modelo,d.cantidad solicitado,COALESCE((SELECT SUM(x.cantidad) FROM registro_inv_produccion x WHERE x.id_detalle_pedido=d.id_detalle_pedido AND x.tipo='DESPACHO'),0) despachado,i.id_lote,l.codigo_lote,i.cantidad disponible FROM orden_produccion o JOIN orden_produccion_modelo om ON om.id_op=o.id_op AND om.destino='PEDIDO' JOIN pedido_detalle d ON d.id_producto=o.id_producto AND d.id_modelo=om.id_modelo AND d.activo=1 JOIN pedido p ON p.id_pedido=d.id_pedido AND p.activo=1 JOIN cliente c ON c.id_cliente=p.id_cliente JOIN producto_modelo m ON m.id_modelo=d.id_modelo JOIN inv_produccion i ON i.id_op=o.id_op AND i.id_modelo=d.id_modelo AND i.fase='ENSAMBLADO' AND i.clasificacion='PENDIENTE_PEDIDO' AND i.cantidad>0 JOIN lote_produccion l ON l.id_lote=i.id_lote AND l.id_producto=o.id_producto WHERE o.id_op=? AND d.cantidad>COALESCE((SELECT SUM(x.cantidad) FROM registro_inv_produccion x WHERE x.id_detalle_pedido=d.id_detalle_pedido AND x.tipo='DESPACHO'),0) ORDER BY p.fecha_emision,p.codigo_pedido,d.id_detalle_pedido,l.secuencia",
                (r,n)->new LineaDespacho(r.getLong("id_detalle_pedido"),r.getLong("id_pedido"),r.getString("codigo_pedido"),r.getString("razon_social"),r.getLong("id_modelo"),r.getString("codigo_modelo"),r.getString("nombre_modelo"),r.getBigDecimal("solicitado"),r.getBigDecimal("despachado"),r.getLong("id_lote"),r.getString("codigo_lote"),r.getBigDecimal("disponible")),idOp);
    }

    public PaginaRespuesta<SaldoProceso> listarSaldosProceso(String buscar,String etapa,Long idOrden,int pagina,int tamanio){return listarSaldosProceso(buscar,etapa,null,idOrden,pagina,tamanio);}
    public PaginaRespuesta<SaldoProceso> listarSaldosProceso(String buscar,String etapa,String clasificacion,Long idOrden,int pagina,int tamanio){
        int page=Math.max(0,pagina),size=Math.clamp(tamanio,1,100);StringBuilder w=new StringBuilder(" WHERE i.cantidad>0");List<Object>a=new ArrayList<>();
        if(etapa!=null&&!etapa.isBlank()){String f=faseNormal(etapa);w.append(" AND i.fase=?");a.add(f);}
        if(clasificacion!=null&&!clasificacion.isBlank()){
            String valor=clasificacion.trim().toUpperCase(Locale.ROOT);
            if(!Set.of("STOCK","PENDIENTE_PEDIDO").contains(valor))throw new IllegalArgumentException("Clasificación de inventario no reconocida.");
            w.append(" AND i.clasificacion=?");a.add(valor);
        }
        if(idOrden!=null){w.append(" AND i.id_op=?");a.add(idOrden);}
        if(buscar!=null&&!buscar.isBlank()){String q="%"+buscar.trim()+"%";w.append(" AND (p.sku LIKE ? OR p.nombre LIKE ? OR m.codigo LIKE ? OR l.codigo_lote LIKE ? OR o.codigo LIKE ? OR CAST(o.id_op AS CHAR) LIKE ?)");for(int i=0;i<6;i++)a.add(q);}
        return consultarSaldos(w,a,page,size);
    }
    private PaginaRespuesta<SaldoProceso> listarSaldos(String fase,String buscar,String etapa,Long idOrden,int pagina,int tamanio,boolean todas){
        int page=Math.max(0,pagina),size=Math.clamp(tamanio,1,100);StringBuilder w=new StringBuilder(" WHERE i.cantidad>0");List<Object>a=new ArrayList<>();
        if(!todas){w.append(" AND i.fase=?");a.add(fase);}else if(etapa!=null&&!etapa.isBlank()){String f=faseNormal(etapa);w.append(" AND i.fase=?");a.add(f);}
        if(idOrden!=null){w.append(" AND i.id_op=?");a.add(idOrden);}
        if(buscar!=null&&!buscar.isBlank()){String q="%"+buscar.trim()+"%";w.append(" AND (p.sku LIKE ? OR p.nombre LIKE ? OR m.codigo LIKE ? OR l.codigo_lote LIKE ? OR o.codigo LIKE ? OR CAST(o.id_op AS CHAR) LIKE ?)");for(int i=0;i<6;i++)a.add(q);}
        return consultarSaldos(w,a,page,size);
    }
    private PaginaRespuesta<SaldoProceso> consultarSaldos(StringBuilder w,List<Object>a,int page,int size){
        String from=" FROM inv_produccion i JOIN orden_produccion o ON o.id_op=i.id_op JOIN orden_maestra_produccion m ON m.id_pmp=o.id_pmp JOIN producto_modelo pm ON pm.id_modelo=i.id_modelo JOIN producto p ON p.id_producto=pm.id_producto JOIN lote_produccion l ON l.id_lote=i.id_lote";
        long total=nvl(db.escalar("SELECT COUNT(*)"+from+w,Long.class,a.toArray()));List<Object>pa=new ArrayList<>(a);pa.add(size);pa.add((long)page*size);
        List<SaldoProceso> rows=db.consultar("SELECT i.id_inv_produccion,i.id_op,i.id_modelo,i.id_lote,i.fase,i.clasificacion,i.cantidad,p.id_producto,p.sku,p.nombre,m.codigo codigo_pmp,l.codigo_lote,i.actualizado_en"+from+w+" ORDER BY o.id_pmp,o.secuencia_pmp,l.secuencia,i.fase LIMIT ? OFFSET ?",
                (r,n)->new SaldoProceso(r.getLong("id_inv_produccion"),r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getLong("id_op"),r.getString("codigo_pmp"),r.getLong("id_lote"),r.getString("codigo_lote"),r.getString("fase"),r.getString("clasificacion"),r.getBigDecimal("cantidad"),r.getObject("actualizado_en",LocalDateTime.class)),pa.toArray());
        return new PaginaRespuesta<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    public PaginaRespuesta<MovimientoProceso> listarMovimientosProceso(LocalDate desde,LocalDate hasta,Long idProducto,Long idOrden,Long idLote,String etapa,int pagina,int tamanio){
        return listarRegistros(null,desde,hasta,idProducto,idOrden,idLote,etapa,pagina,tamanio);
    }

    public PaginaRespuesta<MovimientoProceso> listarRegistros(String buscar,LocalDate desde,LocalDate hasta,Long idProducto,Long idOrden,Long idLote,String etapa,int pagina,int tamanio){
        return listarRegistros(buscar,desde,hasta,idProducto,idOrden,idLote,etapa,null,pagina,tamanio);
    }

    public PaginaRespuesta<MovimientoProceso> listarRegistros(String buscar,LocalDate desde,LocalDate hasta,Long idProducto,Long idOrden,Long idLote,String etapa,String tipo,int pagina,int tamanio){
        if(desde!=null&&hasta!=null&&hasta.isBefore(desde))throw new IllegalArgumentException("La fecha hasta debe ser igual o posterior a desde.");
        int page=Math.max(0,pagina),size=Math.clamp(tamanio,1,100);StringBuilder w=new StringBuilder(" WHERE 1=1");List<Object>a=new ArrayList<>();
        if(buscar!=null&&!buscar.isBlank()){String q="%"+buscar.trim()+"%";w.append(" AND (p.sku LIKE ? OR p.nombre LIKE ? OR o.codigo LIKE ? OR m.codigo LIKE ? OR l.codigo_lote LIKE ? OR r.tipo LIKE ? OR r.clasificacion LIKE ? OR r.area LIKE ? OR r.observacion LIKE ? OR CAST(o.id_op AS CHAR) LIKE ?)");for(int i=0;i<10;i++)a.add(q);}
        if(desde!=null){w.append(" AND DATE(r.registrado_en)>=?");a.add(desde);}if(hasta!=null){w.append(" AND DATE(r.registrado_en)<=?");a.add(hasta);}if(idProducto!=null){w.append(" AND p.id_producto=?");a.add(idProducto);}if(idOrden!=null){w.append(" AND r.id_op=?");a.add(idOrden);}if(idLote!=null){w.append(" AND r.id_lote=?");a.add(idLote);}if(etapa!=null&&!etapa.isBlank()){w.append(" AND r.area=?");a.add(etapa.trim().toUpperCase(Locale.ROOT));}
        if(tipo!=null&&!tipo.isBlank()){
            String valor=tipo.trim().toUpperCase(Locale.ROOT);
            if(!Set.of("AVANCE_AREA","TRASLADO_FASE","DESPACHO").contains(valor))throw new IllegalArgumentException("Tipo de registro de producción no reconocido.");
            w.append(" AND r.tipo=?");a.add(valor);
        }
        String from=" FROM registro_inv_produccion r JOIN orden_produccion o ON o.id_op=r.id_op JOIN producto p ON p.id_producto=o.id_producto LEFT JOIN producto_modelo pm ON pm.id_modelo=r.id_modelo JOIN lote_produccion l ON l.id_lote=r.id_lote JOIN orden_maestra_produccion m ON m.id_pmp=o.id_pmp";
        long total=nvl(db.escalar("SELECT COUNT(*)"+from+w,Long.class,a.toArray()));List<Object>pa=new ArrayList<>(a);pa.add(size);pa.add((long)page*size);
        List<MovimientoProceso> rows=db.consultar("SELECT r.id_movimiento,r.registrado_en,p.id_producto,p.sku,p.nombre,r.id_op,o.codigo codigo_op,m.codigo codigo_pmp,r.id_lote,l.codigo_lote,pm.codigo_modelo,r.area,r.fase_origen,r.fase_destino,r.tipo,r.cantidad,r.horas_reales,r.clasificacion,r.observacion,r.es_prueba"+from+w+" ORDER BY r.registrado_en DESC,r.id_movimiento DESC LIMIT ? OFFSET ?",
                (r,n)->new MovimientoProceso(r.getLong("id_movimiento"),r.getObject("registrado_en",LocalDateTime.class),r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getLong("id_op"),r.getString("codigo_op"),r.getString("codigo_pmp"),r.getLong("id_lote"),r.getString("codigo_lote"),r.getString("codigo_modelo"),r.getString("area"),r.getString("fase_origen"),r.getString("fase_destino"),r.getString("tipo"),r.getBigDecimal("cantidad"),r.getBigDecimal("cantidad"),null,null,null,r.getString("clasificacion"),r.getBoolean("es_prueba")?"PRUEBA":"REGISTRADO",r.getString("observacion")),pa.toArray());
        return new PaginaRespuesta<>(rows,page,size,total,(int)Math.ceil((double)total/size));
    }

    private static String faseNormal(String x){String t=x.trim().toUpperCase(Locale.ROOT);return switch(t){case "HABILITADO","HABILITACION"->"HABILITADO";case "PINTADO","ET"->"PINTADO";case "ENSAMBLADO","PT"->"ENSAMBLADO";default->throw new IllegalArgumentException("Fase de inventario no reconocida.");};}
    private static long nvl(Long x){return x==null?0:x;}
    public record OrdenResumen(Long id,Long idOrdenMaestra,String codigoMaestra,Long idProducto,String codigoProducto,String producto,String prioridad,BigDecimal cantidadProgramada,BigDecimal cantidadEntregada,String estado){}
    public record OrdenDetalle(OrdenResumen orden,List<AsignacionPedido> pedidos,List<LoteProduccion> lotes,List<TiempoPlan> tiempos,List<AvanceEtapa> avances,List<ModeloOrden> modelos){}
    public record ModeloOrden(Long idModelo,String codigoModelo,String nombre,String destino,String faseObjetivoStock,BigDecimal cantidadProgramada,List<String> areas){}
    public record LineaDespacho(Long idDetallePedido,Long idPedido,String codigoPedido,String cliente,Long idModelo,String codigoModelo,String modelo,BigDecimal solicitado,BigDecimal despachado,Long idLote,String codigoLote,BigDecimal disponible){}
    public record AsignacionPedido(Long idDetalle,Long idPedido,String codigoPedido,String cliente,BigDecimal cantidadAsignada,BigDecimal cantidadSolicitada,BigDecimal cantidadAtendida,String descripcionConfiguracion,boolean llevaComponentesEnsamblaje,String componentesResumen){}
    public record LoteProduccion(Long id,String codigo,BigDecimal cantidadProgramada,BigDecimal cantidadProducida,String estado,LocalDateTime fechaInicio,List<Object> pedidos){}
    public record TiempoPlan(String etapa,BigDecimal horasPorUnidad,BigDecimal horasHombreEstimadas,Integer trabajadoresPlaneados){}
    public record AvanceEtapa(String etapa,BigDecimal cantidadProcesada,BigDecimal horasRegistradas){}
    public record SaldoProceso(Long id,Long idProducto,String codigoProducto,String producto,Long idOrden,String codigoMaestra,Long idLote,String codigoLote,String etapa,String clasificacion,BigDecimal cantidad,LocalDateTime actualizadoEn){}
    public record MovimientoProceso(Long id,LocalDateTime fecha,Long idProducto,String codigoProducto,String producto,Long idOrden,String codigoOrden,String codigoMaestra,Long idLote,String codigoLote,String codigoModelo,String area,String etapaOrigen,String etapaDestino,String tipo,BigDecimal cantidadSolicitada,BigDecimal cantidadAplicada,BigDecimal saldoResultante,Long idTrabajador,String trabajador,String clasificacion,String estado,String observacion){}
}
