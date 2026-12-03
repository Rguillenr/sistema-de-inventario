package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** PMP/OP V4 sobre el esquema limpio; no persiste reservas de líneas de pedido. */
@Service
public class PlanProduccionV4Servicio {
    private static final List<String> PRIORIDADES = List.of("BAJA", "NORMAL", "ALTA", "URGENTE");
    private static final Set<String> FASES = Set.of("HABILITADO", "PINTADO", "ENSAMBLADO");
    private final ConsultaJpa db;

    public PlanProduccionV4Servicio(ConsultaJpa db) { this.db = db; }

    @Transactional(readOnly = true)
    public List<PlanResumen> listar() {
        return db.consultar("SELECT m.id_pmp,m.codigo,m.descripcion,m.prioridad,m.fecha_inicio_planificada,m.fecha_objetivo,m.estado, " +
                        "ROW_NUMBER() OVER(ORDER BY m.fecha_inicio_planificada,m.id_pmp) secuencia, " +
                        "COUNT(DISTINCT o.id_op) ordenes,COALESCE(SUM(om.cantidad_programada),0) cantidad " +
                        "FROM orden_maestra_produccion m LEFT JOIN orden_produccion o ON o.id_pmp=m.id_pmp AND o.estado<>'CANCELADA' " +
                        "LEFT JOIN orden_produccion_modelo om ON om.id_op=o.id_op WHERE m.estado<>'CANCELADA' " +
                        "GROUP BY m.id_pmp ORDER BY m.fecha_inicio_planificada,m.id_pmp",
                (r,n)->new PlanResumen(r.getLong("id_pmp"),r.getString("codigo"),r.getString("descripcion"),r.getString("prioridad"),
                        r.getObject("fecha_inicio_planificada",LocalDate.class),r.getObject("fecha_objetivo",LocalDate.class),
                        r.getInt("secuencia"),r.getString("estado"),r.getInt("ordenes"),r.getBigDecimal("cantidad")));
    }

    @Transactional
    public Long crear(CrearPlan c) {
        validarCabecera(c);
        if (existe("SELECT COUNT(*) FROM orden_maestra_produccion WHERE codigo=?",c.codigo().trim()))
            throw new ConflictoNegocioException("Ya existe ese código PMP.");
        Set<Long> productos=new HashSet<>();
        List<OrdenPreparada> ordenes=new ArrayList<>();
        for(OrdenEntrada orden:c.ordenes()) {
            if(orden==null||orden.idProducto()==null||!productos.add(orden.idProducto()))
                throw new IllegalArgumentException("Incluye cada producto una sola vez en el PMP y agrupa sus modelos en una OP.");
            exigir("SELECT COUNT(*) FROM producto WHERE id_producto=? AND activo=1",orden.idProducto(),"El producto no existe o está inactivo.");
            Map<Long,BigDecimal> porModelo=new LinkedHashMap<>();
            Map<String,ModeloDestino> destinos=new LinkedHashMap<>();
            for(ModeloEntrada m:Optional.ofNullable(orden.modelos()).orElse(List.of())) {
                    validarModelo(orden.idProducto(),m);
                    String destino=normalizar(m.destino()==null?"PEDIDO":m.destino());
                    String fase=m.faseObjetivoStock()==null?null:normalizar(m.faseObjetivoStock());
                    validarDestino(destino,fase);
                    String k=m.idModelo()+":"+destino+":"+Objects.toString(fase,"");
                    ModeloDestino prev=destinos.get(k);
                    BigDecimal cantidad=prev==null?m.cantidad():prev.cantidad().add(m.cantidad());
                    destinos.put(k,new ModeloDestino(m.idModelo(),destino,fase,cantidad));
                    porModelo.merge(m.idModelo(),m.cantidad(),BigDecimal::add);
            }
            {
                // Compatibilidad con la pantalla anterior: las líneas solo se usan para inferir modelo/cantidad.
                for(DetalleSeleccionado d:Optional.ofNullable(orden.asignaciones()).orElse(List.of())) {
                    if(d.idDetalle()==null||d.cantidad()==null||d.cantidad().signum()<=0||d.cantidad().stripTrailingZeros().scale()>0) throw new IllegalArgumentException("La selección del pedido debe tener una cantidad positiva.");
                    LineaPedido l=db.consultarUno("SELECT d.id_producto,d.id_modelo,d.cantidad,COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_detalle_pedido=d.id_detalle_pedido AND r.tipo='DESPACHO'),0) atendido FROM pedido_detalle d JOIN pedido p ON p.id_pedido=d.id_pedido WHERE d.id_detalle_pedido=? AND d.activo=1 AND p.activo=1",
                            (r,n)->new LineaPedido(r.getLong("id_producto"),r.getLong("id_modelo"),r.getBigDecimal("cantidad"),r.getBigDecimal("atendido")),d.idDetalle());
                    if(l==null||!l.idProducto().equals(orden.idProducto())) throw new RecursoNoEncontradoException("Una línea seleccionada no corresponde al producto del PMP.");
                    if(d.cantidad().compareTo(l.cantidad().subtract(l.atendido()))>0) throw new ConflictoNegocioException("La cantidad programada supera el pendiente de pedido disponible.");
                    porModelo.merge(l.idModelo(),d.cantidad(),BigDecimal::add);
                    String k=l.idModelo()+":PEDIDO:";
                    ModeloDestino prev=destinos.get(k);
                    destinos.put(k,new ModeloDestino(l.idModelo(),"PEDIDO",null,prev==null?d.cantidad():prev.cantidad().add(d.cantidad())));
                }
            }
            BigDecimal stock=Optional.ofNullable(orden.cantidadStock()).orElse(BigDecimal.ZERO);
            if(stock.signum()>0) throw new IllegalArgumentException("Para programar stock selecciona explícitamente el modelo, su cantidad y la fase objetivo.");
            if(destinos.isEmpty()) throw new IllegalArgumentException("Cada OP debe contener al menos un modelo y una cantidad positiva.");
            for(ModeloDestino m:destinos.values()) {
                if(m.cantidad().signum()<=0 || m.cantidad().stripTrailingZeros().scale()>0) throw new IllegalArgumentException("La cantidad por modelo debe ser un entero positivo.");
                if("STOCK".equals(m.destino()) && !tieneArea(m.idModelo(),areaFase(m.fase(),m.idModelo())))
                    throw new IllegalArgumentException("El modelo no incluye los componentes necesarios para llegar a la fase de stock " + m.fase()+".");
            }
            ordenes.add(new OrdenPreparada(orden.idProducto(),prioridad(orden.prioridad(),c.prioridad()),List.copyOf(destinos.values()),porModelo));
        }
        long idPmp=db.insertar("INSERT INTO orden_maestra_produccion(codigo,descripcion,prioridad,fecha_inicio_planificada,fecha_objetivo,estado,observacion) VALUES(?,?,?,?,?,'PROGRAMADA',?)",
                c.codigo().trim(),limpiar(c.descripcion()),prioridad(c.prioridad(),"NORMAL"),c.fechaInicio(),c.fechaObjetivo(),limpiar(c.observacion()));
        int seq=0;
        for(OrdenPreparada o:ordenes) {
            seq++;
            String sku=db.escalar("SELECT sku FROM producto WHERE id_producto=?",String.class,o.idProducto());
            long idOp=db.insertar("INSERT INTO orden_produccion(id_pmp,id_producto,codigo,secuencia_pmp,prioridad,estado) VALUES(?,?,?,?,?,'PROGRAMADA')",
                    idPmp,o.idProducto(),codigoOp(c.codigo(),seq),seq,o.prioridad());
            int secuenciaLote=0;
            for(ModeloDestino m:o.modelos()) {
                long idOpModelo=db.insertar("INSERT INTO orden_produccion_modelo(id_op,id_modelo,destino,fase_objetivo_stock,cantidad_programada) VALUES(?,?,?,?,?)",
                        idOp,m.idModelo(),m.destino(),m.fase(),m.cantidad());
                secuenciaLote++;
                String sufijo="-M"+idOpModelo;
                String prefijo="LOTE-"+limpiarCodigo(sku)+"-OP"+idOp;
                String codigoLote=(prefijo.length()+sufijo.length()>80?prefijo.substring(0,80-sufijo.length()):prefijo)+sufijo;
                db.ejecutar("INSERT INTO lote_produccion(id_op,id_producto,id_op_modelo,codigo_lote,secuencia,cantidad_programada,estado,observacion) VALUES(?,?,?,?,?,?, 'PROGRAMADO',?)",
                        idOp,o.idProducto(),idOpModelo,codigoLote,secuenciaLote,m.cantidad(),"Lote inicial de modelo/destino del PMP");
            }
        }
        return idPmp;
    }

    @Transactional(readOnly=true)
    public PlanDetalle obtener(Long id) {
        Cabecera h=db.consultarUno("SELECT id_pmp,codigo,descripcion,prioridad,fecha_inicio_planificada,fecha_objetivo,estado,observacion FROM orden_maestra_produccion WHERE id_pmp=?",
                (r,n)->new Cabecera(r.getLong("id_pmp"),r.getString("codigo"),r.getString("descripcion"),r.getString("prioridad"),r.getObject("fecha_inicio_planificada",LocalDate.class),r.getObject("fecha_objetivo",LocalDate.class),r.getString("estado"),r.getString("observacion")),id);
        if(h==null) throw new RecursoNoEncontradoException("No existe el PMP indicado.");
        List<OrdenVista> ops=db.consultar("SELECT o.id_op,o.id_producto,p.sku,p.nombre,o.prioridad,o.estado,o.secuencia_pmp,COALESCE(SUM(om.cantidad_programada),0) cantidad, " +
                        "COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_op=o.id_op AND r.tipo='DESPACHO'),0) despachado " +
                        "FROM orden_produccion o JOIN producto p ON p.id_producto=o.id_producto LEFT JOIN orden_produccion_modelo om ON om.id_op=o.id_op " +
                        "WHERE o.id_pmp=? AND o.estado<>'CANCELADA' GROUP BY o.id_op ORDER BY o.secuencia_pmp,o.id_op",
                (r,n)->ordenVista(r.getLong("id_op"),r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getString("prioridad"),r.getBigDecimal("cantidad"),r.getBigDecimal("despachado"),r.getString("estado")),id);
        int secuencia=db.escalar("SELECT COUNT(*) FROM orden_maestra_produccion WHERE fecha_inicio_planificada < (SELECT fecha_inicio_planificada FROM orden_maestra_produccion WHERE id_pmp=?) OR (fecha_inicio_planificada=(SELECT fecha_inicio_planificada FROM orden_maestra_produccion WHERE id_pmp=?) AND id_pmp<=?)",Integer.class,id,id,id);
        return new PlanDetalle(h.id(),h.codigo(),h.descripcion(),h.prioridad(),h.inicio(),h.objetivo(),secuencia,h.estado(),h.observacion(),List.of(),ops);
    }

    private OrdenVista ordenVista(Long idOp,Long idProducto,String sku,String nombre,String prioridad,BigDecimal cantidad,BigDecimal despachado,String estado) {
        List<ModeloVista> modelos=db.consultar("SELECT om.id_op_modelo,om.id_modelo,m.codigo_modelo,m.nombre,om.destino,om.fase_objetivo_stock,om.cantidad_programada,(SELECT GROUP_CONCAT(DISTINCT d.area ORDER BY FIELD(d.area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE') SEPARATOR ',') FROM producto_detalle d WHERE d.activo=1 AND ((d.id_producto=o.id_producto AND d.id_modelo IS NULL) OR (d.id_modelo=om.id_modelo AND d.area='ENSAMBLAJE'))) areas FROM orden_produccion_modelo om JOIN producto_modelo m ON m.id_modelo=om.id_modelo JOIN orden_produccion o ON o.id_op=om.id_op WHERE om.id_op=? ORDER BY m.codigo_modelo,om.destino,om.fase_objetivo_stock",
                (r,n)->new ModeloVista(r.getLong("id_op_modelo"),r.getLong("id_modelo"),r.getString("codigo_modelo"),r.getString("nombre"),r.getString("destino"),r.getString("fase_objetivo_stock"),r.getBigDecimal("cantidad_programada"),r.getString("areas")==null?List.of():Arrays.asList(r.getString("areas").split(","))),idOp);
        List<LoteVista> lotes=db.consultar("SELECT l.id_lote,l.codigo_lote,l.cantidad_programada,l.estado,l.id_op_modelo,om.id_modelo,pm.codigo_modelo,pm.nombre modelo,om.destino,om.fase_objetivo_stock FROM lote_produccion l LEFT JOIN orden_produccion_modelo om ON om.id_op_modelo=l.id_op_modelo LEFT JOIN producto_modelo pm ON pm.id_modelo=om.id_modelo WHERE l.id_op=? ORDER BY l.secuencia,l.id_lote",
                (r,n)->new LoteVista(r.getLong("id_lote"),r.getString("codigo_lote"),r.getBigDecimal("cantidad_programada"),BigDecimal.ZERO,
                        db.escalar("SELECT COALESCE(SUM(cantidad),0) FROM registro_inv_produccion WHERE id_lote=? AND tipo='AVANCE_AREA'",BigDecimal.class,r.getLong("id_lote")),r.getString("estado"),List.of(),
                        r.getObject("id_op_modelo",Long.class),r.getObject("id_modelo",Long.class),r.getString("codigo_modelo"),r.getString("modelo"),r.getString("destino"),r.getString("fase_objetivo_stock")),idOp);
        List<AvanceLoteVista> avances=db.consultar("SELECT id_lote,area,COALESCE(SUM(cantidad),0) cantidad,COALESCE(SUM(horas_reales),0) horas FROM registro_inv_produccion WHERE id_op=? AND tipo='AVANCE_AREA' GROUP BY id_lote,area ORDER BY FIELD(area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE','DESPACHO')",
                (r,n)->new AvanceLoteVista(r.getObject("id_lote",Long.class),r.getString("area"),r.getBigDecimal("cantidad"),r.getBigDecimal("horas")),idOp);
        List<ProgresoModeloVista> progreso=db.consultar("SELECT id_op_modelo,area,COALESCE(SUM(cantidad),0) cantidad FROM registro_inv_produccion WHERE id_op=? AND tipo='AVANCE_AREA' AND id_op_modelo IS NOT NULL GROUP BY id_op_modelo,area ORDER BY id_op_modelo,FIELD(area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE')",
                (r,n)->new ProgresoModeloVista(r.getLong("id_op_modelo"),r.getString("area"),r.getBigDecimal("cantidad")),idOp);
        List<ProgresoLegadoVista> progresoLegado=db.consultar("SELECT area,COALESCE(SUM(cantidad),0) cantidad FROM registro_inv_produccion WHERE id_op=? AND tipo='AVANCE_AREA' AND id_op_modelo IS NULL GROUP BY area",
                (r,n)->new ProgresoLegadoVista(r.getString("area"),r.getBigDecimal("cantidad")),idOp);
        List<DespachoModeloVista> despachos=db.consultar("SELECT id_op_modelo,COALESCE(SUM(cantidad),0) cantidad FROM registro_inv_produccion WHERE id_op=? AND tipo='DESPACHO' AND id_op_modelo IS NOT NULL GROUP BY id_op_modelo",
                (r,n)->new DespachoModeloVista(r.getLong("id_op_modelo"),r.getBigDecimal("cantidad")),idOp);
        return new OrdenVista(idOp,idProducto,sku,nombre,prioridad,cantidad,despachado,BigDecimal.ZERO,estado,List.of(),List.of(),avances,lotes,modelos,progreso,progresoLegado,despachos);
    }

    @Transactional
    public void eliminar(Long id) {
        String estado=db.consultarUno("SELECT estado FROM orden_maestra_produccion WHERE id_pmp=? FOR UPDATE",(r,n)->r.getString("estado"),id);
        if(estado==null) throw new RecursoNoEncontradoException("No existe el PMP indicado.");
        long movimientos=nvl(db.escalar("SELECT COUNT(*) FROM registro_inv_produccion r JOIN orden_produccion o ON o.id_op=r.id_op WHERE o.id_pmp=?",Long.class,id));
        if(movimientos>0) throw new ConflictoNegocioException("El PMP ya tiene avances o despachos; el historial es inmutable y no se puede retirar.");
        db.ejecutar("UPDATE lote_produccion l JOIN orden_produccion o ON o.id_op=l.id_op SET l.estado='CANCELADO' WHERE o.id_pmp=?",id);
        db.ejecutar("UPDATE orden_produccion SET estado='CANCELADA' WHERE id_pmp=?",id);
        db.ejecutar("UPDATE orden_maestra_produccion SET estado='CANCELADA' WHERE id_pmp=?",id);
    }

    @Transactional
    public PlanDetalle reordenarOrdenes(Long id,List<Long> ids) {
        if(ids==null||ids.isEmpty()||new HashSet<>(ids).size()!=ids.size()) throw new IllegalArgumentException("Indica cada OP una vez y en el orden deseado.");
        validarPmpProgramado(id);
        List<Long> actuales=db.consultar("SELECT id_op FROM orden_produccion WHERE id_pmp=? AND estado<>'CANCELADA' ORDER BY secuencia_pmp,id_op FOR UPDATE",(r,n)->r.getLong("id_op"),id);
        if(!new HashSet<>(actuales).equals(new HashSet<>(ids))||actuales.size()!=ids.size()) throw new IllegalArgumentException("La lista debe incluir todas las OP activas del PMP.");
        for(int i=0;i<ids.size();i++) db.ejecutar("UPDATE orden_produccion SET secuencia_pmp=? WHERE id_op=?",100000+i,ids.get(i));
        for(int i=0;i<ids.size();i++) db.ejecutar("UPDATE orden_produccion SET secuencia_pmp=? WHERE id_op=?",i+1,ids.get(i));
        return obtener(id);
    }

    @Transactional
    public PlanDetalle reordenarLotes(Long id,Long idOp,List<Long> ids) {
        validarPmpProgramado(id);
        if(db.escalar("SELECT COUNT(*) FROM orden_produccion WHERE id_pmp=? AND id_op=? AND estado='PROGRAMADA'",Long.class,id,idOp)==0) throw new RecursoNoEncontradoException("La OP no pertenece al PMP o ya inició.");
        if(existe("SELECT COUNT(*) FROM registro_inv_produccion WHERE id_op=?",idOp)) throw new ConflictoNegocioException("No se reordenan lotes después del primer avance.");
        List<Long> lotes=db.consultar("SELECT id_lote FROM lote_produccion WHERE id_op=? AND estado<>'CANCELADO' ORDER BY secuencia,id_lote FOR UPDATE",(r,n)->r.getLong("id_lote"),idOp);
        if(ids==null||ids.size()!=lotes.size()||new HashSet<>(ids).size()!=ids.size()||!new HashSet<>(ids).equals(new HashSet<>(lotes))) throw new IllegalArgumentException("La lista debe incluir cada lote de la OP.");
        for(int i=0;i<ids.size();i++) db.ejecutar("UPDATE lote_produccion SET secuencia=? WHERE id_lote=?",100000+i,ids.get(i));
        for(int i=0;i<ids.size();i++) db.ejecutar("UPDATE lote_produccion SET secuencia=? WHERE id_lote=?",i+1,ids.get(i));
        return obtener(id);
    }

    @Transactional
    public PlanDetalle dividirLote(Long id,Long idOp,Long idLote,BigDecimal nueva) {
        validarPmpProgramado(id);
        if(nueva==null||nueva.signum()<=0||nueva.stripTrailingZeros().scale()>0) throw new IllegalArgumentException("La cantidad del lote nuevo debe ser positiva.");
        var lote=db.consultarUno("SELECT l.codigo_lote,l.cantidad_programada,l.secuencia,l.id_op_modelo,l.id_producto FROM lote_produccion l JOIN orden_produccion o ON o.id_op=l.id_op AND o.id_producto=l.id_producto WHERE l.id_lote=? AND l.id_op=? AND o.id_pmp=? AND o.estado='PROGRAMADA' FOR UPDATE",
                (r,n)->new Object[]{r.getString("codigo_lote"),r.getBigDecimal("cantidad_programada"),r.getInt("secuencia"),r.getObject("id_op_modelo",Long.class),r.getLong("id_producto")},idLote,idOp,id);
        if(lote==null) throw new RecursoNoEncontradoException("El lote no pertenece a una OP programada del PMP.");
        if(existe("SELECT COUNT(*) FROM registro_inv_produccion WHERE id_lote=?",idLote)) throw new ConflictoNegocioException("No se divide un lote con historial de avances.");
        BigDecimal saldo=(BigDecimal)lote[1];
        if(nueva.compareTo(saldo)>=0) throw new IllegalArgumentException("La cantidad nueva debe ser menor que la del lote original.");
        BigDecimal restante=saldo.subtract(nueva);
        db.ejecutar("UPDATE lote_produccion SET cantidad_programada=? WHERE id_lote=?",restante,idLote);
        int seq=Optional.ofNullable(db.escalar("SELECT COALESCE(MAX(secuencia),0)+1 FROM lote_produccion WHERE id_op=?",Integer.class,idOp)).orElse(1);
        String codigo="L-"+idOp+"-"+String.format(Locale.ROOT,"%02d",seq);
        db.ejecutar("INSERT INTO lote_produccion(id_op,id_producto,id_op_modelo,codigo_lote,secuencia,cantidad_programada,estado,observacion) VALUES(?,?,?,?,?,?, 'PROGRAMADO',?)",idOp,lote[4],lote[3],codigo,seq,nueva,"Dividido desde "+lote[0]);
        return obtener(id);
    }

    @Transactional
    public PlanDetalle actualizarSecuencia(Long id,Integer secuencia) {
        throw new ConflictoNegocioException("El esquema nuevo ordena los PMP por fecha de inicio; la secuencia configurable pertenece a las OP dentro del PMP.");
    }

    private void validarPmpProgramado(Long id) {
        String e=db.escalar("SELECT estado FROM orden_maestra_produccion WHERE id_pmp=? FOR UPDATE",String.class,id);
        if(e==null) throw new RecursoNoEncontradoException("No existe el PMP indicado.");
        if(!"PROGRAMADA".equals(e)) throw new ConflictoNegocioException("Esta acción solo se permite antes de iniciar el PMP.");
    }
    private void validarModelo(Long idProducto,ModeloEntrada m) {
        if(m==null||m.idModelo()==null||m.cantidad()==null||m.cantidad().signum()<=0||m.cantidad().stripTrailingZeros().scale()>0) throw new IllegalArgumentException("Cada modelo necesita una cantidad entera positiva.");
        exigir("SELECT COUNT(*) FROM producto_modelo WHERE id_producto=? AND id_modelo=? AND activo=1",new Object[]{idProducto,m.idModelo()},"El modelo no pertenece al producto o está inactivo.");
    }
    private static void validarDestino(String destino,String fase) {
        if(!List.of("PEDIDO","STOCK").contains(destino)) throw new IllegalArgumentException("Destino del modelo debe ser PEDIDO o STOCK.");
        if("PEDIDO".equals(destino)&&fase!=null) throw new IllegalArgumentException("Solo la producción de stock lleva fase objetivo.");
        if("STOCK".equals(destino)&&(fase==null||!FASES.contains(fase))) throw new IllegalArgumentException("Stock requiere fase objetivo HABILITADO, PINTADO o ENSAMBLADO.");
    }
    private String areaFase(String fase,long modelo) {
        return switch(fase) {
            case "HABILITADO" -> "HABILITACION";
            case "PINTADO" -> "PINTURA";
            case "ENSAMBLADO" -> existe("SELECT COUNT(*) FROM producto_detalle WHERE id_modelo=? AND activo=1 AND area='ENSAMBLAJE'",modelo) ? "ENSAMBLAJE" : "PINTURA";
            default -> throw new IllegalArgumentException("Fase no válida.");
        };
    }
    private boolean tieneArea(long modelo,String area) {
        return existe("SELECT COUNT(*) FROM producto_detalle d JOIN producto_modelo m ON m.id_modelo=? WHERE d.activo=1 AND d.area=? AND ((d.id_producto=m.id_producto AND d.id_modelo IS NULL) OR (d.id_modelo=m.id_modelo AND d.area='ENSAMBLAJE'))",modelo,area);
    }
    private static void validarCabecera(CrearPlan c) {
        if(c==null||c.codigo()==null||c.codigo().isBlank()||c.fechaInicio()==null||c.ordenes()==null||c.ordenes().isEmpty()) throw new IllegalArgumentException("El PMP requiere código, fecha de inicio y al menos una OP.");
        if(c.fechaObjetivo()!=null&&c.fechaObjetivo().isBefore(c.fechaInicio())) throw new IllegalArgumentException("La fecha objetivo no puede ser anterior al inicio.");
    }
    private static String prioridad(String x,String defecto) { String p=x==null||x.isBlank()?defecto:x.trim().toUpperCase(Locale.ROOT); if(!PRIORIDADES.contains(p)) throw new IllegalArgumentException("Prioridad no válida."); return p; }
    private static String codigoOp(String codigo,int seq) { String limpio=limpiarCodigo(codigo); String suf="-OP-"+String.format(Locale.ROOT,"%02d",seq); return (limpio.length()+suf.length()>60?limpio.substring(0,60-suf.length()):limpio)+suf; }
    private static String limpiarCodigo(String x) { return x==null?"PMP":x.replaceAll("[^A-Za-z0-9-]","-").replaceAll("-+","-"); }
    private static String normalizar(String x) { return x==null?"":x.trim().toUpperCase(Locale.ROOT); }
    private static String limpiar(String x) { return x==null||x.isBlank()?null:x.trim(); }
    private boolean existe(String sql,Object...p) { return nvl(db.escalar(sql,Long.class,p))>0; }
    private void exigir(String sql,Object p,String error) { exigir(sql,new Object[]{p},error); }
    private void exigir(String sql,Object[] p,String error) { if(!existe(sql,p)) throw new RecursoNoEncontradoException(error); }
    private static long nvl(Long n) { return n==null?0:n; }

    private record ModeloDestino(Long idModelo,String destino,String fase,BigDecimal cantidad){}
    private record OrdenPreparada(Long idProducto,String prioridad,List<ModeloDestino> modelos,Map<Long,BigDecimal> cantidades){}
    private record LineaPedido(Long idProducto,Long idModelo,BigDecimal cantidad,BigDecimal atendido){}
    private record Cabecera(Long id,String codigo,String descripcion,String prioridad,LocalDate inicio,LocalDate objetivo,String estado,String observacion){}
    public record CrearPlan(String codigo,String descripcion,String prioridad,LocalDate fechaInicio,LocalDate fechaObjetivo,String observacion,List<OrdenEntrada> ordenes){}
    public record ModeloEntrada(Long idModelo,String destino,String faseObjetivoStock,BigDecimal cantidad){}
    public record OrdenEntrada(Long idProducto,String prioridad,List<DetalleSeleccionado> asignaciones,List<ModeloEntrada> modelos,BigDecimal cantidadStock){}
    public record DetalleSeleccionado(Long idDetalle,BigDecimal cantidad){}
    public record PlanResumen(Long id,String codigo,String descripcion,String prioridad,LocalDate fechaInicio,LocalDate fechaObjetivo,Integer secuencia,String estado,Integer cantidadOrdenes,BigDecimal cantidadProgramada){}
    public record PlanDetalle(Long id,String codigo,String descripcion,String prioridad,LocalDate fechaInicio,LocalDate fechaObjetivo,Integer secuencia,String estado,String observacion,List<Object> capacidades,List<OrdenVista> ordenes){}
    public record ModeloVista(Long idOpModelo,Long idModelo,String codigo,String nombre,String destino,String faseObjetivoStock,BigDecimal cantidadProgramada,List<String> areas){}
    public record ProgresoModeloVista(Long idOpModelo,String area,BigDecimal cantidad){}
    public record ProgresoLegadoVista(String area,BigDecimal cantidad){}
    public record DespachoModeloVista(Long idOpModelo,BigDecimal cantidad){}
    public record OrdenVista(Long id,Long idProducto,String codigoProducto,String producto,String prioridad,BigDecimal cantidadProgramada,BigDecimal cantidadEntregada,BigDecimal cantidadStock,String estado,List<Object> pedidos,List<Object> tiempos,List<AvanceLoteVista> avancesPorLote,List<LoteVista> lotes,List<ModeloVista> modelos,List<ProgresoModeloVista> progresoModelos,List<ProgresoLegadoVista> progresoLegado,List<DespachoModeloVista> despachosModelos){}
    public record AvanceLoteVista(Long idLote,String etapa,BigDecimal cantidadProcesada,BigDecimal horasRegistradas){}
    public record LoteVista(Long id,String codigo,BigDecimal cantidadProgramada,BigDecimal cantidadStock,BigDecimal cantidadProducida,String estado,List<Object> pedidos,Long idOpModelo,Long idModelo,String codigoModelo,String modelo,String destino,String faseObjetivoStock){}
}
