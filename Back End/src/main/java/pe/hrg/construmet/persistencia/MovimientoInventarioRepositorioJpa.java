package pe.hrg.construmet.persistencia;

import org.springframework.stereotype.Repository;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.modelo.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Adaptador JDBC del kardex normalizado; sus filas son de solo lectura tras insertarse. */
@Repository
public class MovimientoInventarioRepositorioJpa implements MovimientoInventarioRepositorio {
    private final ConsultaJpa db;
    public MovimientoInventarioRepositorioJpa(ConsultaJpa db) { this.db=db; }

    @Override public Optional<MovimientoInventario> buscarPorClave(String clave) { return Optional.ofNullable(db.consultarUno(sql(),(r,n)->movimiento(r),clave)); }
    @Override public Optional<MovimientoInventario> buscarPorId(Long id) { return Optional.ofNullable(db.consultarUno(sql().replace("WHERE r.clave_idempotencia=?","WHERE r.id_registro_inv=?"),(r,n)->movimiento(r),id)); }
    @Override public Optional<MovimientoInventario> buscarPorIdParaActualizar(Long id) { return buscarPorId(id); }
    @Override public List<MovimientoInventario> listarRegistradosPorInventarioAsc(Long id) { return db.consultar(sql().replace("WHERE r.clave_idempotencia=?","WHERE r.id_inventario=? ORDER BY r.registrado_en,r.id_registro_inv"),(r,n)->movimiento(r),id); }
    @Override public MovimientoInventarioPagina listarPorInventario(Long id,int pagina,int tamanio) {
        long total=db.escalar("SELECT COUNT(*) FROM registro_inv WHERE id_inventario=?",Long.class,id);
        List<MovimientoInventario> rows=db.consultar("SELECT r.id_registro_inv,r.id_inventario,r.registrado_en,r.tipo,r.cantidad,r.stock_resultante,r.id_compra,r.clave_idempotencia,r.referencia,r.observacion FROM registro_inv r WHERE r.id_inventario=? ORDER BY r.registrado_en DESC,r.id_registro_inv DESC LIMIT ? OFFSET ?",(r,n)->movimiento(r),id,tamanio,(long)pagina*tamanio);
        return new MovimientoInventarioPagina(rows,pagina,tamanio,total,(int)Math.ceil(total/(double)tamanio));
    }
    @Override public RegistroInventarioPagina buscarRegistros(Long idTrabajador,Long idInventario,String tipo,LocalDateTime desde,LocalDateTime hasta,String buscar,int pagina,int tamanio) {
        String dbTipo=tipo==null?null:(tipo.equals("SALIDA_EPP")?"SALIDA_CONSUMIBLE":tipo);
        String worker=idTrabajador==null?null:"TRABAJADOR:"+idTrabajador;
        String f=buscar==null||buscar.isBlank()?null:"%"+buscar.trim().toLowerCase()+"%";
        String where=" FROM registro_inv r JOIN inventario i ON i.id_inventario=r.id_inventario WHERE (? IS NULL OR r.referencia LIKE CONCAT(?,'%')) AND (? IS NULL OR r.id_inventario=?) AND (? IS NULL OR r.tipo=?) AND (? IS NULL OR r.registrado_en>=?) AND (? IS NULL OR r.registrado_en<?) AND (? IS NULL OR LOWER(i.codigo) LIKE ? OR LOWER(i.nombre) LIKE ? OR LOWER(COALESCE(r.referencia,'')) LIKE ? OR LOWER(COALESCE(r.observacion,'')) LIKE ?)";
        Object[] params={worker,worker,idInventario,idInventario,dbTipo,dbTipo,desde,desde,hasta,hasta,f,f,f,f,f};
        long total=db.escalar("SELECT COUNT(*)"+where,Long.class,params);
        List<RegistroInventario> rows=db.consultar("SELECT r.id_registro_inv,r.id_inventario,i.codigo,i.nombre,i.unidad,r.registrado_en,r.tipo,r.cantidad,r.stock_resultante,r.referencia,r.observacion"+where+" ORDER BY r.registrado_en DESC,r.id_registro_inv DESC LIMIT ? OFFSET ?",(r,n)->registro(r),concat(params,tamanio,(long)pagina*tamanio));
        return new RegistroInventarioPagina(rows,pagina,tamanio,total,(int)Math.ceil(total/(double)tamanio));
    }
    @Override public MovimientoInventario guardar(MovimientoInventario m) {
        if(m.id()!=null) throw new ConflictoNegocioException("El kardex es inmutable; no se permite editar ni reemplazar movimientos.");
        String tipo=m.tipo()==TipoMovimientoInventario.SALIDA_EPP?"SALIDA_CONSUMIBLE":m.tipo().name();
        if(!List.of("ENTRADA_COMPRA","SALIDA_PRODUCCION","SALIDA_CONSUMIBLE","AJUSTE_ENTRADA","AJUSTE_SALIDA","DEVOLUCION").contains(tipo)) throw new IllegalArgumentException("Tipo de movimiento no admitido por el nuevo esquema: "+tipo);
        Long idTrabajador=m.idTrabajador();
        String referencia=m.referencia();
        if(idTrabajador!=null) referencia="TRABAJADOR:"+idTrabajador+(referencia==null?"":" "+referencia);
        Long id=db.insertar("INSERT INTO registro_inv(id_inventario,id_compra,tipo,cantidad,stock_resultante,clave_idempotencia,referencia,observacion) VALUES(?,?,?,?,?,?,?,?)",m.idInventario(),m.idCompra(),tipo,m.cantidadAplicada(),m.stockResultante(),m.claveIdempotencia(),referencia,m.observacion());
        return buscarPorId(id).orElseThrow();
    }
    private static Object[] concat(Object[] a,Object...b){Object[] x=java.util.Arrays.copyOf(a,a.length+b.length);System.arraycopy(b,0,x,a.length,b.length);return x;}
    private String sql(){return "SELECT r.id_registro_inv,r.id_inventario,r.registrado_en,r.tipo,r.cantidad,r.stock_resultante,r.id_compra,r.clave_idempotencia,r.referencia,r.observacion FROM registro_inv r WHERE r.clave_idempotencia=?";}
    private static MovimientoInventario movimiento(ConsultaJpa.FilaJpa r){String t=r.getString("tipo");if("SALIDA_CONSUMIBLE".equals(t))t="SALIDA_EPP";String ref=r.getString("referencia");Long worker=null;if(ref!=null&&ref.startsWith("TRABAJADOR:")){int end=ref.indexOf(' ');try{worker=Long.valueOf(ref.substring(11,end<0?ref.length():end));}catch(NumberFormatException ignored){}}var q=r.getBigDecimal("cantidad");return new MovimientoInventario(r.getLong("id_registro_inv"),r.getLong("id_inventario"),r.getObject("registrado_en",LocalDateTime.class),TipoMovimientoInventario.valueOf(t),q,q,r.getBigDecimal("stock_resultante"),r.getObject("id_compra",Long.class),null,worker,ref,r.getString("clave_idempotencia"),"REGISTRADO",null,r.getString("observacion"),0);}
    private static RegistroInventario registro(ConsultaJpa.FilaJpa r){String t=r.getString("tipo");if("SALIDA_CONSUMIBLE".equals(t))t="SALIDA_EPP";Long worker=null;String ref=r.getString("referencia");if(ref!=null&&ref.startsWith("TRABAJADOR:")){int end=ref.indexOf(' ');try{worker=Long.valueOf(ref.substring(11,end<0?ref.length():end));}catch(NumberFormatException ignored){}}var q=r.getBigDecimal("cantidad");return new RegistroInventario(r.getLong("id_registro_inv"),r.getLong("id_inventario"),r.getString("codigo"),r.getString("nombre"),r.getString("unidad"),r.getObject("registrado_en",LocalDateTime.class),TipoMovimientoInventario.valueOf(t),q,q,r.getBigDecimal("stock_resultante"),worker,null,ref,"REGISTRADO",r.getString("observacion"),null,null,null);}
}
