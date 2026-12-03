package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Registro de avances, consumo BOM por área, fases y despachos con historial inmutable. */
@Service
public class EjecucionProduccionV4Servicio {
    private static final List<String> ORDEN_AREAS=List.of("HABILITACION","MECANIZADO","SOLDADURA","PINTURA","ENSAMBLAJE");
    private final ConsultaJpa db;
    public EjecucionProduccionV4Servicio(ConsultaJpa db){this.db=db;}

    @Transactional public InicioVista iniciar(Long idOp){
        Op op=opBloqueada(idOp);
        if("EN_PROCESO".equals(op.estado())||"COMPLETADA".equals(op.estado()))return new InicioVista(idOp,true,List.of());
        if(!"PROGRAMADA".equals(op.estado()))throw new ConflictoNegocioException("La OP no está programada.");
        db.ejecutar("UPDATE orden_produccion SET estado='EN_PROCESO' WHERE id_op=?",idOp);
        db.ejecutar("UPDATE orden_maestra_produccion SET estado='EN_PROCESO' WHERE id_pmp=? AND estado='PROGRAMADA'",op.idPmp());
        db.ejecutar("UPDATE lote_produccion SET estado='EN_PROCESO' WHERE id_op=? AND estado='PROGRAMADO'",idOp);
        // El BOM se consume por área y por cantidad al registrar el avance, no al iniciar toda la OP.
        return new InicioVista(idOp,false,List.of());
    }

    @Transactional public AvanceVista registrar(Long idOp,Avance c){
        validar(c);
        String area=c.area().trim().toUpperCase(Locale.ROOT);
        if("DESPACHO".equals(area))throw new ConflictoNegocioException("El despacho requiere seleccionar pedido, modelo y cantidad; usa la acción Registrar despacho.");
        if(!ORDEN_AREAS.contains(area))throw new IllegalArgumentException("Área de avance no válida.");
        String clave=c.claveIdempotencia().trim();
        AvanceVista repetido=buscarRepetido(idOp,c,area,clave);
        if(repetido!=null)return repetido;
        Op op=opBloqueada(idOp);if(!Set.of("EN_PROCESO","PROGRAMADA").contains(op.estado()))throw new ConflictoNegocioException("La OP ya no admite avances.");
        if("PROGRAMADA".equals(op.estado()))iniciar(idOp);

        Long idModelo=c.idModelo();
        List<LoteAsignacion> candidatos;
        if("ENSAMBLAJE".equals(area)){
            if(idModelo==null)throw new IllegalArgumentException("En Ensamblaje selecciona el modelo.");
            candidatos=lotesModelo(idOp,idModelo);
        }else{
            if(c.idLote()==null)throw new IllegalArgumentException("En esta área selecciona el lote.");
            LoteAsignacion lote=buscarLote(idOp,c.idLote());
            if(lote==null)throw new RecursoNoEncontradoException("El lote no pertenece a esta OP o está cancelado.");
            if(lote.idOpModelo()==null)throw new ConflictoNegocioException("Este lote antiguo no tiene una asignación única de modelo/destino. Debe resolverse antes de registrar avances.");
            if(idModelo!=null&&!idModelo.equals(lote.idModelo()))throw new ConflictoNegocioException("El modelo lo determina el lote seleccionado.");
            idModelo=lote.idModelo();
            candidatos=List.of(lote);
        }
        if(idModelo==null)throw new IllegalArgumentException("Selecciona el modelo.");
        List<String> ruta=ruta(op.idProducto(),idModelo);
        List<LoteCapacidad> capacidades=new ArrayList<>();
        for(LoteAsignacion lote:candidatos){
            if(!Objects.equals(lote.idModelo(),idModelo))continue;
            int indice=ruta.indexOf(area);
            if(indice<0)continue;
            int objetivo=lote.fase()==null?Integer.MAX_VALUE:indiceFase(lote.fase(),ruta);
            if(indice>objetivo)continue;
            BigDecimal maxArea=maximoArea(lote,area,ruta);
            if(maxArea.signum()>0)capacidades.add(new LoteCapacidad(lote,maxArea));
        }
        capacidades.sort(Comparator.comparingInt((LoteCapacidad x)->x.lote().secuencia()).thenComparingLong(x->x.lote().idLote()));
        BigDecimal disponibleArea=capacidades.stream().map(LoteCapacidad::cantidad).reduce(BigDecimal.ZERO,BigDecimal::add).setScale(0,RoundingMode.FLOOR);
        if(disponibleArea.signum()==0)throw new ConflictoNegocioException("No hay unidades disponibles de la etapa anterior para "+area+" en este modelo/lote.");

        List<Material> materiales=materiales(op.idProducto(),idModelo,area);
        Map<Long,BigDecimal> usoPorItem=new HashMap<>(),stockPorItem=new HashMap<>();
        for(Material m:materiales){if(!m.activo())throw new ConflictoNegocioException("El material "+m.codigo()+" está inactivo.");usoPorItem.merge(m.idInventario(),m.porUnidad(),BigDecimal::add);stockPorItem.putIfAbsent(m.idInventario(),m.stock());}
        BigDecimal maximoBom=maximoProducible(stockPorItem,usoPorItem);
        BigDecimal maximo=maximoBom.min(disponibleArea).setScale(0,RoundingMode.FLOOR);
        if(maximo.compareTo(c.cantidad())<0)throw new ConflictoNegocioException("Inventario/BOM o avance previo insuficiente para "+area+". MAXIMO_PRODUCIBLE: "+maximo.toPlainString()+" unidades.");

        List<Distribucion> distribucion=distribuir(c.cantidad(),capacidades,nvl(c.horas()));
        Map<Long,BigDecimal> saldos=new HashMap<>();for(Material m:materiales)saldos.putIfAbsent(m.idInventario(),m.stock());
        Long primerMovimiento=null;
        for(Distribucion parte:distribucion){
            LoteAsignacion lote=parte.lote();
            String clase="PEDIDO".equals(lote.destino())?"PENDIENTE_PEDIDO":"STOCK";
            String claveMovimiento="ENSAMBLAJE".equals(area)?limitar(clave+":LOTE:"+lote.idLote(),120):clave;
            long movimiento=db.insertar("INSERT INTO registro_inv_produccion(id_op,id_op_modelo,id_modelo,id_lote,tipo,area,clasificacion,cantidad,horas_reales,clave_idempotencia,es_prueba,observacion,registrado_por) VALUES(?,?,?,? ,'AVANCE_AREA',?,?,?,?,?,?,?,?)",
                    idOp,lote.idOpModelo(),idModelo,lote.idLote(),area,clase,parte.cantidad(),parte.horas(),claveMovimiento,c.esPrueba()==null?false:c.esPrueba(),limpiar(c.observacion()),c.idUsuario());
            if(primerMovimiento==null)primerMovimiento=movimiento;
            List<Material> porDetalle=materiales;
            for(Material m:porDetalle){BigDecimal consumido=m.porUnidad().multiply(parte.cantidad());BigDecimal saldo=saldos.get(m.idInventario()).subtract(consumido);saldos.put(m.idInventario(),saldo);String key=limitar(claveMovimiento+":BOM:"+m.idDetalle(),120);db.ejecutar("INSERT INTO registro_inv(id_inventario,id_movimiento_produccion,id_producto_detalle,tipo,cantidad,stock_resultante,clave_idempotencia,referencia,observacion,registrado_por) VALUES(?,?,?,'SALIDA_PRODUCCION',?,?,?,?,?,?)",m.idInventario(),movimiento,m.idDetalle(),consumido,saldo,key,"OP:"+idOp+"/LOTE:"+lote.idLote(),"Consumo por avance de "+area+" del modelo.",c.idUsuario());}
            String destinoFase=faseGenerada(area,ruta);
            if(destinoFase!=null){
                String origen=origenFase(area);
                if(origen!=null)ajustarSaldo(idOp,idModelo,lote.idLote(),clase,origen,parte.cantidad().negate());
                boolean debeGuardar=debeGuardarFase(lote.destino(),lote.fase(),destinoFase,ruta.indexOf(area),indiceFaseObjetivo(lote,ruta));
                if(debeGuardar){
                    ajustarSaldo(idOp,idModelo,lote.idLote(),clase,destinoFase,parte.cantidad());
                    String eventKey=limitar(claveMovimiento+":FASE:"+destinoFase,120);
                    db.ejecutar("INSERT INTO registro_inv_produccion(id_op,id_op_modelo,id_modelo,id_lote,tipo,area,fase_origen,fase_destino,clasificacion,cantidad,horas_reales,clave_idempotencia,es_prueba,observacion,registrado_por) VALUES(?,?,?,? ,'TRASLADO_FASE',?,?,?,?,?,?,?, ?,?,?)",idOp,lote.idOpModelo(),idModelo,lote.idLote(),area,origen,destinoFase,clase,parte.cantidad(),BigDecimal.ZERO,eventKey,c.esPrueba()==null?false:c.esPrueba(),"Actualización de saldo de inventario de producción.",c.idUsuario());
                }
            }
        }
        for(var saldo:saldos.entrySet())db.ejecutar("UPDATE inventario SET stock_actual=? WHERE id_inventario=?",saldo.getValue(),saldo.getKey());
        actualizarEstados(idOp,op.idPmp());
        return new AvanceVista(primerMovimiento,idOp,distribucion.get(0).lote().idLote(),idModelo,area,c.cantidad(),false);
    }

    private AvanceVista buscarRepetido(long idOp,Avance c,String area,String clave){
        if("ENSAMBLAJE".equals(area)){
            List<MovimientoPrevio> previos=db.consultar("SELECT id_movimiento,id_op,id_op_modelo,id_modelo,id_lote,area,clasificacion,cantidad,horas_reales FROM registro_inv_produccion WHERE clave_idempotencia LIKE ? AND tipo='AVANCE_AREA' ORDER BY id_movimiento",
                    (r,n)->new MovimientoPrevio(r.getLong("id_movimiento"),r.getLong("id_op"),r.getObject("id_op_modelo",Long.class),r.getLong("id_modelo"),r.getLong("id_lote"),r.getString("area"),r.getString("clasificacion"),r.getBigDecimal("cantidad"),r.getBigDecimal("horas_reales")),clave+":LOTE:%");
            if(previos.isEmpty())return null;
            BigDecimal cantidad=previos.stream().map(MovimientoPrevio::cantidad).reduce(BigDecimal.ZERO,BigDecimal::add);
            boolean coincide=previos.stream().allMatch(p->p.idOp()==idOp&&Objects.equals(p.idModelo(),c.idModelo())&&p.area().equals(area))&&cantidad.compareTo(c.cantidad())==0;
            if(!coincide)throw new ConflictoNegocioException("La clave de idempotencia ya se usó para otro avance.");
            MovimientoPrevio primero=previos.get(0);return new AvanceVista(primero.id(),idOp,primero.idLote(),primero.idModelo(),area,cantidad,true);
        }
        MovimientoPrevio previo=db.consultarUno("SELECT id_movimiento,id_op,id_op_modelo,id_modelo,id_lote,area,clasificacion,cantidad,horas_reales FROM registro_inv_produccion WHERE clave_idempotencia=? AND tipo='AVANCE_AREA'",
                (r,n)->new MovimientoPrevio(r.getLong("id_movimiento"),r.getLong("id_op"),r.getObject("id_op_modelo",Long.class),r.getLong("id_modelo"),r.getLong("id_lote"),r.getString("area"),r.getString("clasificacion"),r.getBigDecimal("cantidad"),r.getBigDecimal("horas_reales")),clave);
        if(previo==null)return null;
        boolean coincide=previo.idOp()==idOp&&Objects.equals(previo.idLote(),c.idLote())&&previo.area().equals(area)&&previo.cantidad().compareTo(c.cantidad())==0&&(c.idModelo()==null||Objects.equals(previo.idModelo(),c.idModelo()));
        if(!coincide)throw new ConflictoNegocioException("La clave de idempotencia ya se usó para otro avance.");
        return new AvanceVista(previo.id(),idOp,previo.idLote(),previo.idModelo(),area,previo.cantidad(),true);
    }

    private LoteAsignacion buscarLote(long idOp,long idLote){
        return db.consultarUno("SELECT l.id_lote,l.id_op_modelo,l.id_op,l.secuencia,l.cantidad_programada cantidad_lote,om.id_modelo,om.cantidad_programada cantidad_modelo,om.destino,om.fase_objetivo_stock FROM lote_produccion l JOIN orden_produccion o ON o.id_op=l.id_op AND o.id_producto=l.id_producto LEFT JOIN orden_produccion_modelo om ON om.id_op_modelo=l.id_op_modelo WHERE l.id_lote=? AND l.id_op=? AND l.estado<>'CANCELADO' FOR UPDATE",
                (r,n)->new LoteAsignacion(r.getLong("id_lote"),r.getObject("id_op_modelo",Long.class),r.getLong("id_op"),r.getInt("secuencia"),r.getBigDecimal("cantidad_lote"),r.getObject("id_modelo",Long.class),r.getBigDecimal("cantidad_modelo"),r.getString("destino"),r.getString("fase_objetivo_stock")),idLote,idOp);
    }

    private List<LoteAsignacion> lotesModelo(long idOp,long idModelo){
        return db.consultar("SELECT l.id_lote,l.id_op_modelo,l.id_op,l.secuencia,l.cantidad_programada cantidad_lote,om.id_modelo,om.cantidad_programada cantidad_modelo,om.destino,om.fase_objetivo_stock FROM lote_produccion l JOIN orden_produccion o ON o.id_op=l.id_op AND o.id_producto=l.id_producto JOIN orden_produccion_modelo om ON om.id_op_modelo=l.id_op_modelo WHERE l.id_op=? AND om.id_modelo=? AND l.estado<>'CANCELADO' ORDER BY l.secuencia,l.id_lote FOR UPDATE",
                (r,n)->new LoteAsignacion(r.getLong("id_lote"),r.getObject("id_op_modelo",Long.class),r.getLong("id_op"),r.getInt("secuencia"),r.getBigDecimal("cantidad_lote"),r.getLong("id_modelo"),r.getBigDecimal("cantidad_modelo"),r.getString("destino"),r.getString("fase_objetivo_stock")),idOp,idModelo);
    }

    private List<Material> materiales(long idProducto,long idModelo,String area){
        String filtro="ENSAMBLAJE".equals(area)?"d.id_modelo=?":"d.id_producto=? AND d.id_modelo IS NULL";
        Object clave="ENSAMBLAJE".equals(area)?idModelo:idProducto;
        List<Material> materiales=db.consultar("SELECT d.id_producto_detalle,d.id_inventario,d.cantidad_por_unidad,i.codigo,i.nombre,i.stock_actual,i.activo FROM producto_detalle d JOIN inventario i ON i.id_inventario=d.id_inventario WHERE "+filtro+" AND d.area=? AND d.activo=1 ORDER BY d.id_producto_detalle FOR UPDATE",
                (r,n)->new Material(r.getLong("id_producto_detalle"),r.getLong("id_inventario"),r.getBigDecimal("cantidad_por_unidad"),r.getString("codigo"),r.getString("nombre"),r.getBigDecimal("stock_actual"),r.getBoolean("activo")),clave,area);
        if(materiales.isEmpty())throw new ConflictoNegocioException("El producto/modelo no tiene BOM asignado al área "+area+".");
        return materiales;
    }

    private BigDecimal maximoArea(LoteAsignacion lote,String area,List<String> ruta){
        int indice=ruta.indexOf(area);
        if(indice<0)return BigDecimal.ZERO;
        BigDecimal avanceModelo=totalAvancePrograma(lote.idOpModelo(),area,null);
        BigDecimal avanceLote=totalAvancePrograma(lote.idOpModelo(),area,lote.idLote());
        BigDecimal restanteModelo=lote.cantidadModelo().subtract(avanceModelo);
        BigDecimal restanteLote=lote.cantidadLote().subtract(avanceLote);
        BigDecimal entrante;
        if(indice==0)entrante=restanteLote;
        else if("ENSAMBLAJE".equals(area))entrante=saldoFase(lote.idOp(),lote.idModelo(),lote.idLote(),"PEDIDO".equals(lote.destino())?"PENDIENTE_PEDIDO":"STOCK","PINTADO");
        else {String anterior=ruta.get(indice-1);entrante=totalAvancePrograma(lote.idOpModelo(),anterior,lote.idLote()).subtract(avanceLote);}
        BigDecimal maximo=restanteModelo.min(restanteLote).min(entrante).max(BigDecimal.ZERO);
        return maximo.setScale(0,RoundingMode.FLOOR);
    }

    private static List<Distribucion> distribuir(BigDecimal cantidad,List<LoteCapacidad> capacidades,BigDecimal horas){
        List<SaldoLote> saldos=capacidades.stream().map(x->new SaldoLote(x.lote().idLote(),x.lote().secuencia(),x.cantidad())).toList();
        Map<Long,LoteAsignacion> porLote=new HashMap<>();capacidades.forEach(x->porLote.put(x.lote().idLote(),x.lote()));
        return repartirPorSecuencia(cantidad,saldos,horas).stream().map(x->new Distribucion(porLote.get(x.idLote()),x.cantidad(),x.horas())).toList();
    }

    static List<ParteLote> repartirPorSecuencia(BigDecimal cantidad,List<SaldoLote> saldos,BigDecimal horas){
        if(cantidad==null||cantidad.signum()<=0||horas==null||horas.signum()<0)throw new IllegalArgumentException("Cantidad y horas no válidas.");
        BigDecimal pendiente=cantidad,horasAsignadas=BigDecimal.ZERO;
        List<ParteLote> partes=new ArrayList<>();
        List<SaldoLote> ordenados=saldos.stream().sorted(Comparator.comparingInt(SaldoLote::secuencia).thenComparingLong(SaldoLote::idLote)).toList();
        for(SaldoLote saldo:ordenados){
            if(pendiente.signum()<=0)break;
            BigDecimal parte=pendiente.min(saldo.disponible()).setScale(0,RoundingMode.FLOOR);
            if(parte.signum()<=0)continue;
            partes.add(new ParteLote(saldo.idLote(),parte,BigDecimal.ZERO));pendiente=pendiente.subtract(parte);
        }
        if(pendiente.signum()>0)throw new IllegalArgumentException("La cantidad supera el saldo disponible de las etapas anteriores.");
        for(int i=0;i<partes.size();i++){
            ParteLote parte=partes.get(i);
            BigDecimal horasParte=i==partes.size()-1?horas.subtract(horasAsignadas):horas.multiply(parte.cantidad()).divide(cantidad,4,RoundingMode.HALF_UP);
            horasAsignadas=horasAsignadas.add(horasParte);
            partes.set(i,new ParteLote(parte.idLote(),parte.cantidad(),horasParte));
        }
        return List.copyOf(partes);
    }

    private static String faseGenerada(String area,List<String> ruta){
        return switch(area){case "HABILITACION"->"HABILITADO";case "PINTURA"->ruta.contains("ENSAMBLAJE")?"PINTADO":"ENSAMBLADO";case "ENSAMBLAJE"->"ENSAMBLADO";default->null;};
    }
    static boolean debeGuardarFase(String destino,String faseObjetivo,String faseGenerada,int indiceArea,int indiceObjetivo){return "PEDIDO".equals(destino)||Objects.equals(faseObjetivo,faseGenerada)||indiceObjetivo>indiceArea;}
    private static String origenFase(String area){return switch(area){case "PINTURA"->"HABILITADO";case "ENSAMBLAJE"->"PINTADO";default->null;};}
    private static int indiceFaseObjetivo(LoteAsignacion lote,List<String> ruta){return lote.fase()==null?Integer.MAX_VALUE:indiceFase(lote.fase(),ruta);}

    @Transactional public DespachoVista despachar(Long idOp,Despacho c){
        if(c==null||c.idLote()==null||c.idModelo()==null||c.idDetallePedido()==null||c.cantidad()==null||c.cantidad().signum()<=0)throw new IllegalArgumentException("Selecciona lote, modelo, línea de pedido y cantidad positiva.");
        if(c.cantidad().stripTrailingZeros().scale()>0)throw new IllegalArgumentException("La cantidad despachada debe ser un número entero.");
        if(c.claveIdempotencia()==null||c.claveIdempotencia().isBlank())throw new IllegalArgumentException("La clave de idempotencia es obligatoria.");
        Op op=opBloqueada(idOp);if(!existe("SELECT COUNT(*) FROM lote_produccion l JOIN orden_produccion o ON o.id_op=l.id_op AND o.id_producto=l.id_producto WHERE l.id_lote=? AND l.id_op=?",c.idLote(),idOp))throw new RecursoNoEncontradoException("El lote no corresponde al producto de esta OP.");
        PedidoLinea pedido=db.consultarUno("SELECT d.cantidad,d.id_producto,d.id_modelo,COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_detalle_pedido=d.id_detalle_pedido AND r.tipo='DESPACHO'),0) atendido FROM pedido_detalle d JOIN pedido p ON p.id_pedido=d.id_pedido WHERE d.id_detalle_pedido=? AND d.activo=1 AND p.activo=1",
                (r,n)->new PedidoLinea(r.getBigDecimal("cantidad"),r.getLong("id_producto"),r.getLong("id_modelo"),r.getBigDecimal("atendido")),c.idDetallePedido());
        if(pedido==null)throw new RecursoNoEncontradoException("La línea de pedido no existe o está inactiva.");
        long productoLinea=pedido.idProducto(),modeloLinea=pedido.idModelo();
        if(productoLinea!=op.idProducto()||modeloLinea!=c.idModelo())throw new ConflictoNegocioException("El pedido no corresponde al producto/modelo de esta OP.");
        Long idOpModelo=db.escalar("SELECT id_op_modelo FROM orden_produccion_modelo WHERE id_op=? AND id_modelo=? AND destino='PEDIDO'",Long.class,idOp,c.idModelo());
        if(idOpModelo==null)throw new ConflictoNegocioException("Este modelo de la OP fue programado para stock, no para pedidos.");
        if(c.cantidad().compareTo(pedido.cantidad().subtract(pedido.atendido()))>0)throw new ConflictoNegocioException("El despacho supera el pendiente de esa línea del pedido.");
        BigDecimal available=saldoFase(idOp,c.idModelo(),c.idLote(),"PENDIENTE_PEDIDO","ENSAMBLADO");if(available.compareTo(c.cantidad())<0)throw new ConflictoNegocioException("Solo hay "+available+" unidades ensambladas y pendientes de pedido para despachar.");
        String key=c.claveIdempotencia().trim();if(existe("SELECT COUNT(*) FROM registro_inv_produccion WHERE clave_idempotencia=?",key))throw new ConflictoNegocioException("La clave de idempotencia ya se usó.");
        ajustarSaldo(idOp,c.idModelo(),c.idLote(),"PENDIENTE_PEDIDO","ENSAMBLADO",c.cantidad().negate());
        long id=db.insertar("INSERT INTO registro_inv_produccion(id_op,id_op_modelo,id_modelo,id_lote,id_detalle_pedido,tipo,area,fase_origen,clasificacion,cantidad,horas_reales,clave_idempotencia,es_prueba,observacion,registrado_por) VALUES(?,?,?,?,?,'DESPACHO','DESPACHO','ENSAMBLADO','PENDIENTE_PEDIDO',?,0,?,?,?,?)",idOp,idOpModelo,c.idModelo(),c.idLote(),c.idDetallePedido(),c.cantidad(),key,c.esPrueba()==null?false:c.esPrueba(),limpiar(c.observacion()),c.idUsuario());
        long idPedido=db.escalar("SELECT id_pedido FROM pedido_detalle WHERE id_detalle_pedido=?",Long.class,c.idDetallePedido());
        db.ejecutar("UPDATE pedido SET estado=CASE WHEN NOT EXISTS(SELECT 1 FROM pedido_detalle d WHERE d.id_pedido=pedido.id_pedido AND d.activo=1 AND d.cantidad>COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_detalle_pedido=d.id_detalle_pedido AND r.tipo='DESPACHO'),0)) THEN 'ATENDIDO' ELSE 'EN_PRODUCCION' END WHERE id_pedido=?",idPedido);
        return new DespachoVista(id,idOp,c.idLote(),c.idModelo(),c.idDetallePedido(),c.cantidad());
    }

    @Transactional(readOnly=true) public List<AvanceVista> listar(Long idOp){return db.consultar("SELECT id_movimiento,id_op,id_lote,id_modelo,area,cantidad FROM registro_inv_produccion WHERE id_op=? AND tipo='AVANCE_AREA' ORDER BY registrado_en,id_movimiento",(r,n)->new AvanceVista(r.getLong("id_movimiento"),r.getLong("id_op"),r.getLong("id_lote"),r.getLong("id_modelo"),r.getString("area"),r.getBigDecimal("cantidad"),false),idOp);}

    private void actualizarEstados(long idOp,long idPmp){long producto=nvl(db.escalar("SELECT id_producto FROM orden_produccion WHERE id_op=?",Long.class,idOp));List<ModeloProgramaEstado> modelos=db.consultar("SELECT om.id_op_modelo,om.id_modelo,om.destino,om.fase_objetivo_stock,om.cantidad_programada FROM orden_produccion_modelo om WHERE om.id_op=?",(r,n)->new ModeloProgramaEstado(r.getLong("id_op_modelo"),r.getLong("id_modelo"),r.getString("destino"),r.getString("fase_objetivo_stock"),r.getBigDecimal("cantidad_programada")),idOp);boolean completa=!modelos.isEmpty();for(ModeloProgramaEstado m:modelos){List<String> areas=ruta(producto,m.idModelo());String ultima="PEDIDO".equals(m.destino())?(areas.contains("ENSAMBLAJE")?"ENSAMBLAJE":"PINTURA"):areaDeFase(m.fase(),areas);if(ultima.isBlank()||totalAvancePrograma(m.idOpModelo(),ultima,null).compareTo(m.cantidad())<0){completa=false;break;}}if(completa)db.ejecutar("UPDATE orden_produccion SET estado='COMPLETADA' WHERE id_op=?",idOp);if(nvl(db.escalar("SELECT COUNT(*) FROM orden_produccion WHERE id_pmp=? AND estado<>'COMPLETADA' AND estado<>'CANCELADA'",Long.class,idPmp))==0)db.ejecutar("UPDATE orden_maestra_produccion SET estado='COMPLETADA' WHERE id_pmp=?",idPmp);}
    private BigDecimal saldoFase(long op,long modelo,long lote,String clase,String fase){return Optional.ofNullable(db.escalar("SELECT cantidad FROM inv_produccion WHERE id_op=? AND id_modelo=? AND id_lote=? AND clasificacion=? AND fase=?",BigDecimal.class,op,modelo,lote,clase,fase)).orElse(BigDecimal.ZERO);}
    private void ajustarSaldo(long op,long modelo,long lote,String clase,String fase,BigDecimal delta){BigDecimal actual=saldoFase(op,modelo,lote,clase,fase);BigDecimal nuevo=actual.add(delta);if(nuevo.signum()<0)throw new ConflictoNegocioException("El saldo "+fase+" es insuficiente.");if(delta.signum()>0)db.ejecutar("INSERT INTO inv_produccion(id_op,id_modelo,id_lote,fase,clasificacion,cantidad) VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE cantidad=cantidad+VALUES(cantidad)",op,modelo,lote,fase,clase,delta);else db.ejecutar("UPDATE inv_produccion SET cantidad=? WHERE id_op=? AND id_modelo=? AND id_lote=? AND fase=? AND clasificacion=?",nuevo,op,modelo,lote,fase,clase);}
    private BigDecimal totalAvancePrograma(long idOpModelo,String area,Long lote){StringBuilder q=new StringBuilder("SELECT COALESCE(SUM(cantidad),0) FROM registro_inv_produccion WHERE id_op_modelo=? AND tipo='AVANCE_AREA' AND area=?");List<Object>a=new ArrayList<>(List.of(idOpModelo,area));if(lote!=null){q.append(" AND id_lote=?");a.add(lote);}return Optional.ofNullable(db.escalar(q.toString(),BigDecimal.class,a.toArray())).orElse(BigDecimal.ZERO);}
    static BigDecimal maximoProducible(Map<Long,BigDecimal> stockPorItem,Map<Long,BigDecimal> usoPorItem){BigDecimal maximo=BigDecimal.valueOf(Integer.MAX_VALUE);for(var req:usoPorItem.entrySet()){BigDecimal stock=Optional.ofNullable(stockPorItem.get(req.getKey())).orElse(BigDecimal.ZERO);BigDecimal uso=req.getValue();if(uso.signum()<=0)throw new IllegalArgumentException("El consumo BOM por unidad debe ser positivo.");BigDecimal max=stock.divide(uso,0,RoundingMode.FLOOR);if(max.compareTo(maximo)<0)maximo=max;}return maximo;}
    private BigDecimal totalAvance(long op,Long modelo,String clase,String area,Long lote){StringBuilder q=new StringBuilder("SELECT COALESCE(SUM(cantidad),0) FROM registro_inv_produccion WHERE id_op=? AND tipo='AVANCE_AREA' AND area=?");List<Object>a=new ArrayList<>(List.of(op,area));if(modelo!=null){q.append(" AND id_modelo=?");a.add(modelo);}if(clase!=null){q.append(" AND clasificacion=?");a.add(clase);}if(lote!=null){q.append(" AND id_lote=?");a.add(lote);}return Optional.ofNullable(db.escalar(q.toString(),BigDecimal.class,a.toArray())).orElse(BigDecimal.ZERO);}
    private List<String> ruta(long producto,long modelo){return db.consultar("SELECT DISTINCT area FROM producto_detalle WHERE activo=1 AND ((id_producto=? AND id_modelo IS NULL) OR (id_modelo=? AND area='ENSAMBLAJE')) ORDER BY FIELD(area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE')",(r,n)->r.getString("area"),producto,modelo);}
    private static int indiceFase(String fase,List<String>ruta){String area=switch(fase){case "HABILITADO"->"HABILITACION";case "PINTADO"->"PINTURA";case "ENSAMBLADO"->ruta.contains("ENSAMBLAJE")?"ENSAMBLAJE":"PINTURA";default->"";};return ruta.indexOf(area);}
    private static String areaDeFase(String fase,List<String>ruta){int i=indiceFase(fase,ruta);return i<0?"":ruta.get(i);}
    private Op opBloqueada(long id){Op x=db.consultarUno("SELECT id_op,id_pmp,id_producto,estado FROM orden_produccion WHERE id_op=? FOR UPDATE",(r,n)->new Op(r.getLong("id_op"),r.getLong("id_pmp"),r.getLong("id_producto"),r.getString("estado")),id);if(x==null)throw new RecursoNoEncontradoException("No existe la OP indicada.");return x;}
    private boolean existe(String q,Object...p){return nvl(db.escalar(q,Long.class,p))>0;}
    private void exigir(String q,Object[]p,String e){if(!existe(q,p))throw new RecursoNoEncontradoException(e);}
    private static void validar(Avance c){if(c==null||c.area()==null||c.cantidad()==null||c.cantidad().signum()<=0)throw new IllegalArgumentException("Área y cantidad positiva son obligatorias.");if(c.cantidad().stripTrailingZeros().scale()>0)throw new IllegalArgumentException("Las unidades de producto terminado deben ser enteras.");if(c.horas()!=null&&c.horas().signum()<0)throw new IllegalArgumentException("Las horas reales no pueden ser negativas.");if(c.claveIdempotencia()==null||c.claveIdempotencia().isBlank())throw new IllegalArgumentException("La clave de idempotencia es obligatoria.");}
    private static BigDecimal nvl(BigDecimal v){return v==null?BigDecimal.ZERO:v;}private static long nvl(Long v){return v==null?0:v;}private static String limpiar(String s){return s==null||s.isBlank()?null:s.trim();}private static String limitar(String s,int n){return s.length()<=n?s:s.substring(0,n);}
    private record Op(long id,long idPmp,long idProducto,String estado){}private record PedidoLinea(BigDecimal cantidad,long idProducto,long idModelo,BigDecimal atendido){}private record ModeloPrograma(long idOpModelo,BigDecimal cantidad,String destino,String fase){}private record ModeloProgramaEstado(long idOpModelo,long idModelo,String destino,String fase,BigDecimal cantidad){}private record Material(long idDetalle,long idInventario,BigDecimal porUnidad,String codigo,String nombre,BigDecimal stock,boolean activo){}private record MovimientoPrevio(long id,long idOp,Long idOpModelo,Long idModelo,Long idLote,String area,String clase,BigDecimal cantidad,BigDecimal horas){}private record LoteAsignacion(long idLote,Long idOpModelo,long idOp,int secuencia,BigDecimal cantidadLote,Long idModelo,BigDecimal cantidadModelo,String destino,String fase){}private record LoteCapacidad(LoteAsignacion lote,BigDecimal cantidad){}private record Distribucion(LoteAsignacion lote,BigDecimal cantidad,BigDecimal horas){}record SaldoLote(long idLote,int secuencia,BigDecimal disponible){}record ParteLote(long idLote,BigDecimal cantidad,BigDecimal horas){}
    public record Avance(Long idModelo,Long idLote,String area,String destino,String faseObjetivoStock,BigDecimal cantidad,Long idTrabajador,Long idUsuario,BigDecimal horas,String claveIdempotencia,Boolean esPrueba,String observacion){}
    public record Despacho(Long idModelo,Long idLote,Long idDetallePedido,BigDecimal cantidad,String claveIdempotencia,Boolean esPrueba,String observacion,Long idUsuario){}
    public record InicioVista(Long idOrden,boolean yaIniciada,List<Object> materialesConsumidos){}
    public record AvanceVista(Long idMovimiento,Long idOrden,Long idLote,Long idModelo,String area,BigDecimal cantidad,boolean repetido){}
    public record DespachoVista(Long idMovimiento,Long idOrden,Long idLote,Long idModelo,Long idDetallePedido,BigDecimal cantidad){}
}
