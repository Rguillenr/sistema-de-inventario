package pe.hrg.construmet.servicio;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.util.List;

/** Inventario de artículos de ensamblaje y su kardex inmutable en el esquema hrgconstrumet. */
@Service
public class InventarioEnsamblajeServicio {
    private final ConsultaJpa db;
    public InventarioEnsamblajeServicio(ConsultaJpa db) { this.db = db; }

    private static String limpiar(String x) { return x == null || x.isBlank() ? null : x.trim(); }
    static void validar(ItemComando c) {
        if (c == null || limpiar(c.codigo()) == null || limpiar(c.nombre()) == null || limpiar(c.tipoComponente()) == null || limpiar(c.unidad()) == null)
            throw new IllegalArgumentException("Código, nombre, tipo de componente y unidad son obligatorios.");
        if (c.codigo().trim().length() > 60 || c.nombre().trim().length() > 200 || c.unidad().trim().length() > 30)
            throw new IllegalArgumentException("El código admite 60, el nombre 200 y la unidad 30 caracteres como máximo.");
        if (c.stockMinimo() == null || c.stockMinimo().signum() < 0 || c.precioUnitario() == null || c.precioUnitario().signum() < 0)
            throw new IllegalArgumentException("Stock mínimo y costo deben ser cero o mayores.");
    }
    static String validarMovimiento(MovimientoComando c) {
        if (c == null || c.cantidad() == null || c.cantidad().signum() <= 0)
            throw new IllegalArgumentException("La cantidad debe ser mayor que cero.");
        if (limpiar(c.claveIdempotencia()) == null || c.claveIdempotencia().trim().length() > 120)
            throw new IllegalArgumentException("La clave de idempotencia es obligatoria (máximo 120 caracteres).");
        String tipo = c.tipo().trim().toUpperCase();
        if (!List.of("AJUSTE_ENTRADA", "AJUSTE_SALIDA", "DEVOLUCION").contains(tipo))
            throw new IllegalArgumentException("Tipo válido: AJUSTE_ENTRADA, AJUSTE_SALIDA o DEVOLUCION.");
        return tipo;
    }

    @Transactional(readOnly = true)
    public List<ItemVista> listar(String buscar, Boolean activo) {
        String f = buscar == null || buscar.isBlank() ? null : "%" + buscar.trim().toLowerCase() + "%";
        return db.consultar("SELECT id_inventario,codigo,nombre,tipo_componente,especificaciones,unidad,stock_actual,stock_minimo,costo_unitario,activo FROM inventario WHERE tipo_inventario='ENSAMBLAJE' AND (? IS NULL OR LOWER(codigo) LIKE ? OR LOWER(nombre) LIKE ? OR LOWER(COALESCE(tipo_componente,'')) LIKE ?) AND (? IS NULL OR activo=?) ORDER BY nombre,codigo",
                (r,n) -> itemVista(r), f,f,f,f,activo,activo);
    }
    @Transactional(readOnly = true) public ItemVista obtener(Long id) { return item(id, false); }

    @Transactional public ItemVista crear(ItemComando c) {
        validar(c); String codigo=c.codigo().trim().toUpperCase();
        if (existe("SELECT COUNT(*) FROM inventario WHERE codigo=?",codigo)) throw new ConflictoNegocioException("Ya existe un artículo con ese código.");
        long id=db.insertar("INSERT INTO inventario(codigo,nombre,tipo_inventario,categoria,tipo_componente,especificaciones,unidad,cantidad_por_unidad,stock_actual,stock_minimo,costo_unitario) VALUES(?,?,'ENSAMBLAJE','ENSAMBLAJE',?,?,?,1,0,?,?)",
                codigo,c.nombre().trim(),limpiar(c.tipoComponente()),limpiar(c.especificaciones()),c.unidad().trim(),c.stockMinimo(),c.precioUnitario());
        return item(id,true);
    }
    @Transactional public ItemVista actualizar(Long id, ItemComando c) {
        validar(c); item(id,true); String codigo=c.codigo().trim().toUpperCase();
        if(existe("SELECT COUNT(*) FROM inventario WHERE codigo=? AND id_inventario<>?",codigo,id)) throw new ConflictoNegocioException("El código ya pertenece a otro artículo.");
        db.ejecutar("UPDATE inventario SET codigo=?,nombre=?,tipo_componente=?,especificaciones=?,unidad=?,stock_minimo=?,costo_unitario=? WHERE id_inventario=? AND tipo_inventario='ENSAMBLAJE' AND activo=1",
                codigo,c.nombre().trim(),limpiar(c.tipoComponente()),limpiar(c.especificaciones()),c.unidad().trim(),c.stockMinimo(),c.precioUnitario(),id);
        return item(id,true);
    }
    @Transactional public void desactivar(Long id) {
        ItemVista x=item(id,true);
        if(x.stockActual().signum()>0) throw new ConflictoNegocioException("No se puede desactivar un artículo con saldo disponible.");
        if(existe("SELECT COUNT(*) FROM producto_detalle WHERE id_inventario=?",id)) throw new ConflictoNegocioException("El artículo está referenciado por BOM; se conserva y se puede marcar inactivo desde Inventario.");
        db.ejecutar("UPDATE inventario SET activo=0 WHERE id_inventario=?",id);
    }

    @Transactional(readOnly = true) public List<MovimientoVista> movimientos(Long id) {
        item(id,false);
        return db.consultar("SELECT id_registro_inv,registrado_en,tipo,cantidad,stock_resultante,id_compra,referencia,observacion FROM registro_inv WHERE id_inventario=? ORDER BY registrado_en DESC,id_registro_inv DESC",
                (r,n)->movimiento(r),id);
    }
    @Transactional public MovimientoVista ajustar(Long id, MovimientoComando c) {
        String tipo=validarMovimiento(c); item(id,true);
        MovimientoVista repetido=db.consultarUno("SELECT id_registro_inv,registrado_en,tipo,cantidad,stock_resultante,id_compra,referencia,observacion FROM registro_inv WHERE clave_idempotencia=?",
                (r,n)->movimiento(r),c.claveIdempotencia().trim());
        if(repetido!=null) {
            if(repetido.idInventario().equals(id)&&repetido.tipo().equals(tipo)&&repetido.cantidadSolicitada().compareTo(c.cantidad())==0) return repetido;
            throw new ConflictoNegocioException("La clave de idempotencia ya se usó en otro movimiento.");
        }
        var stock=db.consultarUno("SELECT stock_actual,activo FROM inventario WHERE id_inventario=? FOR UPDATE",(r,n)->new Stock(r.getBigDecimal("stock_actual"),r.getBoolean("activo")),id);
        if(stock==null) throw new RecursoNoEncontradoException("No existe el artículo " + id + ".");
        if(!stock.activo()) throw new ConflictoNegocioException("El artículo está inactivo.");
        BigDecimal nuevo=tipo.equals("AJUSTE_SALIDA")?stock.cantidad().subtract(c.cantidad()):stock.cantidad().add(c.cantidad());
        if(nuevo.signum()<0) throw new ConflictoNegocioException("Stock insuficiente. Disponible: "+stock.cantidad()+".");
        db.ejecutar("UPDATE inventario SET stock_actual=? WHERE id_inventario=?",nuevo,id);
        long rid=db.insertar("INSERT INTO registro_inv(id_inventario,tipo,cantidad,stock_resultante,clave_idempotencia,referencia,observacion) VALUES(?,?,?,?,?,?,?)",id,tipo,c.cantidad(),nuevo,c.claveIdempotencia().trim(),"AJUSTE MANUAL",limpiar(c.observacion()));
        return db.consultarUno("SELECT id_registro_inv,registrado_en,tipo,cantidad,stock_resultante,id_compra,referencia,observacion FROM registro_inv WHERE id_registro_inv=?",(r,n)->movimiento(r),rid);
    }

    /** Recepción por compra escribe el saldo y un evento de kardex irrepetible. */
    @Transactional public void registrarEntradaCompra(Long idItem, Long idCompra, BigDecimal cantidad, String referencia, String observacion) {
        String clave="COMPRA:"+idCompra+":ENS";
        if(existe("SELECT COUNT(*) FROM registro_inv WHERE clave_idempotencia=?",clave)) return;
        var stock=db.consultarUno("SELECT stock_actual,activo FROM inventario WHERE id_inventario=? FOR UPDATE",(r,n)->new Stock(r.getBigDecimal("stock_actual"),r.getBoolean("activo")),idItem);
        if(stock==null||!stock.activo()) throw new RecursoNoEncontradoException("El artículo no existe o está inactivo.");
        BigDecimal saldo=stock.cantidad().add(cantidad);
        db.ejecutar("UPDATE inventario SET stock_actual=? WHERE id_inventario=?",saldo,idItem);
        db.ejecutar("INSERT INTO registro_inv(id_inventario,id_compra,tipo,cantidad,stock_resultante,clave_idempotencia,referencia,observacion) VALUES(?,?,'ENTRADA_COMPRA',?,?,?,?,?)",idItem,idCompra,cantidad,saldo,clave,limpiar(referencia),limpiar(observacion));
    }

    /** API antigua de consumo conservada solo para enlazar compilación; la producción nueva registra sus propios movimientos con el id de avance. */
    @Deprecated @Transactional public void consumirPorProduccion(Long idItem,Long idOrden,Long idLote,BigDecimal cantidad,String clave) { throw new ConflictoNegocioException("El consumo de BOM se aplica al registrar el avance del área; no se permite consumo manual por esta ruta."); }
    @Deprecated @Transactional public void consumirPorProduccion(Long idItem,Long idOrden,Long idLote,BigDecimal cantidad,String clave,Long idRegistroProdHab) { consumirPorProduccion(idItem,idOrden,idLote,cantidad,clave); }

    // Endpoints antiguos del BOM por SKU ya no son válidos: el BOM pertenece a un modelo absoluto.
    @Transactional(readOnly=true) public List<ComponenteProductoVista> listaComponentes(Long idProducto) { return db.consultar("SELECT d.id_producto_detalle,d.id_inventario,i.codigo,i.nombre,i.tipo_componente,i.especificaciones,d.cantidad_por_unidad,d.dimension,d.activo FROM producto_detalle d JOIN producto_modelo m ON m.id_modelo=d.id_modelo JOIN inventario i ON i.id_inventario=d.id_inventario WHERE m.id_producto=? ORDER BY m.codigo_modelo,d.area,i.nombre",(r,n)->new ComponenteProductoVista(r.getLong("id_producto_detalle"),idProducto,r.getLong("id_inventario"),r.getString("codigo"),r.getString("nombre"),r.getString("tipo_componente"),r.getString("especificaciones"),r.getBigDecimal("cantidad_por_unidad"),r.getString("dimension"),r.getBoolean("activo")),idProducto); }
    public ComponenteProductoVista agregarComponente(Long idProducto,ComponenteComando c) { throw new ConflictoNegocioException("El BOM se administra por modelo. Selecciona un modelo y edita sus componentes en el catálogo."); }
    public void quitarComponente(Long idProducto,Long idDetalle) { throw new ConflictoNegocioException("El BOM se administra por modelo. Selecciona un modelo y edita sus componentes en el catálogo."); }
    public ComponenteProductoVista actualizarComponente(Long idProducto,Long idDetalle,ComponenteComando c) { throw new ConflictoNegocioException("El BOM se administra por modelo. Selecciona un modelo y edita sus componentes en el catálogo."); }
    public List<ModeloEnsamblajeVista> modelosPorProducto(Long idProducto) { return List.of(); }
    public ModeloEnsamblajeVista guardarModelo(Long idProducto,Long idModelo,ModeloComando c) { throw new ConflictoNegocioException("Los modelos se administran desde el catálogo de productos."); }
    public void desactivarModelo(Long idProducto,Long idModelo) { throw new ConflictoNegocioException("Los modelos se administran desde el catálogo de productos."); }

    private boolean existe(String sql,Object...params) { Long n=db.escalar(sql,Long.class,params); return n!=null&&n>0; }
    private ItemVista item(Long id,boolean soloActivo) {
        ItemVista x=db.consultarUno("SELECT id_inventario,codigo,nombre,tipo_componente,especificaciones,unidad,stock_actual,stock_minimo,costo_unitario,activo FROM inventario WHERE id_inventario=? AND tipo_inventario='ENSAMBLAJE'"+(soloActivo?" AND activo=1":""),(r,n)->itemVista(r),id);
        if(x==null) throw new RecursoNoEncontradoException("No existe el artículo de ensamblaje "+id+"."); return x;
    }
    private static ItemVista itemVista(ConsultaJpa.FilaJpa r) { return new ItemVista(r.getLong("id_inventario"),r.getString("codigo"),r.getString("nombre"),r.getString("tipo_componente"),r.getString("especificaciones"),r.getString("unidad"),r.getBigDecimal("stock_actual"),r.getBigDecimal("stock_minimo"),r.getBigDecimal("costo_unitario"),r.getBoolean("activo"),0); }
    private static MovimientoVista movimiento(ConsultaJpa.FilaJpa r) { BigDecimal q=r.getBigDecimal("cantidad"); return new MovimientoVista(r.getLong("id_registro_inv"),r.getObject("registrado_en",LocalDateTime.class),r.getString("tipo"),q,q,r.getBigDecimal("stock_resultante"),r.getObject("id_compra",Long.class),null,null,null,r.getString("referencia"),"APLICADO",r.getString("observacion"),null); }
    private record Stock(BigDecimal cantidad,boolean activo) {}

    public record ItemComando(String codigo,String nombre,String tipoComponente,String especificaciones,String unidad,BigDecimal stockMinimo,BigDecimal precioUnitario) {}
    public record ItemVista(Long id,String codigo,String nombre,String tipoComponente,String especificaciones,String unidad,BigDecimal stockActual,BigDecimal stockMinimo,BigDecimal precioUnitario,boolean activo,long version) {}
    public record MovimientoComando(String tipo,BigDecimal cantidad,String claveIdempotencia,String observacion) {}
    public record MovimientoVista(Long id,LocalDateTime fecha,String tipo,BigDecimal cantidadSolicitada,BigDecimal cantidadAplicada,BigDecimal stockResultante,Long idCompra,Long idOrden,Long idLote,Long idTrabajador,String referencia,String estado,String observacion,Long idInventario) {
        public MovimientoVista(Long id,LocalDateTime fecha,String tipo,BigDecimal cantidadSolicitada,BigDecimal cantidadAplicada,BigDecimal stockResultante,Long idCompra,Long idOrden,Long idLote,Long idTrabajador,String referencia,String estado,String observacion) { this(id,fecha,tipo,cantidadSolicitada,cantidadAplicada,stockResultante,idCompra,idOrden,idLote,idTrabajador,referencia,estado,observacion,null); }
    }
    public record ComponenteComando(Long idInventarioEnsamblaje,BigDecimal cantidadPorUnidad,String observacion) {}
    public record ComponenteProductoVista(Long id,Long idProducto,Long idInventarioEnsamblaje,String codigo,String nombre,String tipoComponente,String especificaciones,BigDecimal cantidadPorUnidad,String observacion,boolean activo) {}
    public record ModeloComando(String codigo,String nombre,String descripcion,List<ModeloComponenteComando> componentes) {}
    public record ModeloComponenteComando(Long idInventario,BigDecimal cantidadPorUnidad,String observacion) {}
    public record ModeloEnsamblajeVista(Long id,String codigo,String nombre,String descripcion,boolean activo,List<Object> componentes) {}
}
