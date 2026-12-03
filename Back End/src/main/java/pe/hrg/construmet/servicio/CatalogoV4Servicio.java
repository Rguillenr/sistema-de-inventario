package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import java.util.ArrayList;
import org.springframework.stereotype.Service;

import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Consultas y mantenimiento de catálogos usando exclusivamente el esquema HRG V4. */
@Service
@Transactional(readOnly = true)
public class CatalogoV4Servicio {
    private final ConsultaJpa db;

    public CatalogoV4Servicio(ConsultaJpa db) { this.db = db; }

    public List<Cliente> clientes(String buscar) {
        String filtro = like(buscar);
        return db.consultar("SELECT id_cliente,codigo,razon_social,ruc,correo,telefono,direccion,activo " +
                "FROM cliente WHERE (? IS NULL OR razon_social LIKE ? OR codigo LIKE ? OR ruc LIKE ?) ORDER BY razon_social",
                (r,n) -> new Cliente(r.getLong("id_cliente"),r.getString("codigo"),r.getString("razon_social"),r.getString("ruc"),r.getString("correo"),r.getString("telefono"),r.getString("direccion"),r.getBoolean("activo")),
                filtro,filtro,filtro,filtro);
    }

    public Cliente cliente(Long id) {
        Cliente x=db.consultarUno("SELECT id_cliente,codigo,razon_social,ruc,correo,telefono,direccion,activo FROM cliente WHERE id_cliente=?",
                (r,n) -> new Cliente(r.getLong("id_cliente"),r.getString("codigo"),r.getString("razon_social"),r.getString("ruc"),r.getString("correo"),r.getString("telefono"),r.getString("direccion"),r.getBoolean("activo")),id);
        if(x==null) throw new RecursoNoEncontradoException("No existe el cliente indicado.");
        return x;
    }

    @Transactional public Cliente crearCliente(ClienteEntrada x) {
        validarCliente(x);
        if (duplicado("SELECT COUNT(*) FROM cliente WHERE codigo=?",x.codigo()) || duplicado("SELECT COUNT(*) FROM cliente WHERE ruc=?",limpiar(x.ruc())))
            throw new ConflictoNegocioException("El código o RUC ya está registrado.");
        long id=db.insertar("INSERT INTO cliente(codigo,razon_social,ruc,contacto,telefono,correo,direccion,activo) VALUES(?,?,?,?,?,?,?,1)",
                limpiar(x.codigo()),limpiar(x.razonSocial()),limpiar(x.ruc()),null,limpiar(x.telefono()),limpiar(x.correo()),limpiar(x.direccion()));
        return cliente(id);
    }

    @Transactional public Cliente actualizarCliente(Long id, ClienteEntrada x) {
        validarCliente(x); cliente(id);
        if (duplicado("SELECT COUNT(*) FROM cliente WHERE codigo=? AND id_cliente<>?",limpiar(x.codigo()),id) || duplicado("SELECT COUNT(*) FROM cliente WHERE ruc=? AND id_cliente<>?",limpiar(x.ruc()),id))
            throw new ConflictoNegocioException("El código o RUC pertenece a otro cliente.");
        db.ejecutar("UPDATE cliente SET codigo=?,razon_social=?,ruc=?,telefono=?,correo=?,direccion=? WHERE id_cliente=?",
                limpiar(x.codigo()),limpiar(x.razonSocial()),limpiar(x.ruc()),limpiar(x.telefono()),limpiar(x.correo()),limpiar(x.direccion()),id);
        return cliente(id);
    }

    @Transactional public void desactivarCliente(Long id) { cliente(id); db.ejecutar("UPDATE cliente SET activo=0 WHERE id_cliente=?",id); }

    public List<Proveedor> proveedores(String buscar) {
        String filtro=like(buscar);
        return db.consultar("SELECT id_proveedor,codigo,razon_social,ruc,contacto,correo,telefono,direccion,activo FROM proveedor " +
                "WHERE (? IS NULL OR razon_social LIKE ? OR codigo LIKE ? OR ruc LIKE ?) ORDER BY razon_social",
                (r,n)->new Proveedor(r.getLong("id_proveedor"),r.getString("codigo"),r.getString("ruc"),r.getString("razon_social"),null,r.getString("contacto"),r.getString("correo"),r.getString("telefono"),r.getString("direccion"),r.getBoolean("activo")),filtro,filtro,filtro,filtro);
    }

    public Proveedor proveedor(Long id) {
        Proveedor x=db.consultarUno("SELECT id_proveedor,codigo,razon_social,ruc,contacto,correo,telefono,direccion,activo FROM proveedor WHERE id_proveedor=?",
                (r,n)->new Proveedor(r.getLong("id_proveedor"),r.getString("codigo"),r.getString("ruc"),r.getString("razon_social"),null,r.getString("contacto"),r.getString("correo"),r.getString("telefono"),r.getString("direccion"),r.getBoolean("activo")),id);
        if(x==null) throw new RecursoNoEncontradoException("No existe el proveedor indicado.");
        return x;
    }

    @Transactional public Proveedor crearProveedor(ProveedorEntrada x) {
        validarProveedor(x);
        if (x.ruc()!=null && duplicado("SELECT COUNT(*) FROM proveedor WHERE ruc=?",limpiar(x.ruc()))) throw new ConflictoNegocioException("El RUC ya está registrado.");
        long id=db.insertar("INSERT INTO proveedor(codigo,razon_social,ruc,contacto,correo,telefono,direccion,activo) VALUES(?,?,?,?,?,?,?,1)",
                limpiar(x.codigo()),limpiar(x.razonSocial()),limpiar(x.ruc()),limpiar(x.contacto()),limpiar(x.correo()),limpiar(x.telefono()),limpiar(x.direccion()));
        return proveedor(id);
    }

    @Transactional public Proveedor actualizarProveedor(Long id, ProveedorEntrada x) {
        validarProveedor(x); proveedor(id);
        if (x.ruc()!=null && duplicado("SELECT COUNT(*) FROM proveedor WHERE ruc=? AND id_proveedor<>?",limpiar(x.ruc()),id)) throw new ConflictoNegocioException("El RUC pertenece a otro proveedor.");
        db.ejecutar("UPDATE proveedor SET codigo=?,razon_social=?,ruc=?,contacto=?,correo=?,telefono=?,direccion=? WHERE id_proveedor=?",
                limpiar(x.codigo()),limpiar(x.razonSocial()),limpiar(x.ruc()),limpiar(x.contacto()),limpiar(x.correo()),limpiar(x.telefono()),limpiar(x.direccion()),id);
        return proveedor(id);
    }

    @Transactional public void desactivarProveedor(Long id) { proveedor(id); db.ejecutar("UPDATE proveedor SET activo=0 WHERE id_proveedor=?",id); }

    public List<Producto> productos(String buscar) {
        String f=like(buscar);
        List<Producto> productos=db.consultar("SELECT id_producto,sku,nombre,rubro,tipo,observaciones,codigo_bom,codigo_plano,activo " +
                "FROM producto WHERE (? IS NULL OR sku LIKE ? OR nombre LIKE ? OR rubro LIKE ?) ORDER BY sku",
                (r,n)->producto(r),f,f,f,f);
        if (productos.isEmpty()) return productos;
        List<CostoModeloFila> costos=db.consultar("SELECT m.id_producto,m.codigo_modelo,d.cantidad_por_unidad,i.costo_unitario " +
                "FROM producto_modelo m JOIN producto_detalle d ON d.activo=1 AND ((d.id_producto=m.id_producto AND d.id_modelo IS NULL) OR (d.id_modelo=m.id_modelo AND d.area='ENSAMBLAJE')) " +
                "JOIN inventario i ON i.id_inventario=d.id_inventario WHERE m.activo=1 ORDER BY m.id_producto,m.codigo_modelo",
                (r,n)->new CostoModeloFila(r.getLong("id_producto"),r.getString("codigo_modelo"),subtotal(r.getBigDecimal("cantidad_por_unidad"),r.getBigDecimal("costo_unitario"))));
        java.util.Map<Long,java.util.Map<String,BigDecimal>> porProducto=new java.util.LinkedHashMap<>();
        for (CostoModeloFila fila:costos) porProducto.computeIfAbsent(fila.idProducto(),k->new java.util.LinkedHashMap<>())
                .merge(fila.codigoModelo(),fila.costo(),BigDecimal::add);
        return productos.stream().map(p->new Producto(p.id(),p.sku(),p.nombre(),p.rubro(),p.tipo(),p.observaciones(),p.codigoBom(),p.codigoPlano(),p.activo(),
                porProducto.getOrDefault(p.id(),java.util.Map.of()).entrySet().stream().map(e->new CostoProduccionModelo(e.getKey(),e.getValue().setScale(4,java.math.RoundingMode.HALF_UP))).toList())).toList();
    }

    public ProductoDetalle producto(Long id) {
        Producto p=db.consultarUno("SELECT id_producto,sku,nombre,rubro,tipo,observaciones,codigo_bom,codigo_plano,activo FROM producto WHERE id_producto=?",
                (r,n)->producto(r),id);
        if(p==null) throw new RecursoNoEncontradoException("No existe el producto indicado.");
        List<Componente> bom=db.consultar("SELECT d.id_producto_detalle,d.id_modelo,m.codigo_modelo,m.nombre AS nombre_modelo,d.id_inventario,i.codigo AS codigo_inventario,i.nombre AS nombre_inventario,i.unidad,i.tipo_inventario,d.area,d.cantidad_por_unidad,d.dimension,d.m2,d.mt_lineal,d.m2_plancha,d.unidades_por_material,i.costo_unitario,d.activo " +
                "FROM producto_detalle d LEFT JOIN producto_modelo m ON m.id_modelo=d.id_modelo JOIN inventario i ON i.id_inventario=d.id_inventario " +
                "WHERE d.id_producto=? AND d.activo=1 ORDER BY COALESCE(m.codigo_modelo,'COMUN'),d.area,i.codigo,d.id_producto_detalle",
                (r,n)->new Componente(r.getLong("id_producto_detalle"),r.getObject("id_modelo",Long.class),r.getString("codigo_modelo"),r.getString("nombre_modelo"),r.getLong("id_inventario"),r.getString("codigo_inventario"),r.getString("nombre_inventario"),r.getString("unidad"),r.getString("tipo_inventario"),r.getString("area"),r.getBigDecimal("cantidad_por_unidad"),r.getString("dimension"),r.getString("m2"),r.getString("mt_lineal"),r.getString("m2_plancha"),r.getBigDecimal("unidades_por_material"),r.getBigDecimal("costo_unitario"),subtotal(r.getBigDecimal("cantidad_por_unidad"),r.getBigDecimal("costo_unitario")),r.getBoolean("activo")),id);
        return new ProductoDetalle(p,bom);
    }

    @Transactional public ProductoDetalle crearProducto(ProductoEntrada x) {
        validarProducto(x);
        if (duplicado("SELECT COUNT(*) FROM producto WHERE sku=?",limpiar(x.sku()))) throw new ConflictoNegocioException("El SKU ya está registrado.");
        long id=db.insertar("INSERT INTO producto(sku,nombre,rubro,tipo,codigo_plano,codigo_bom,observaciones,activo) VALUES(?,?,?,?,?,?,?,1)",
                limpiar(x.sku()),limpiar(x.nombre()),limpiar(x.rubro()),limpiar(x.tipo()),limpiar(x.codigoPlano()),limpiar(x.codigoBom()),limpiar(x.observaciones()));
        // Todo SKU inicia con un modelo base; las variantes se agregan explícitamente después.
        long modeloBase=db.insertar("INSERT INTO producto_modelo(id_producto,codigo_modelo,nombre,descripcion,activo) VALUES(?,?,?,NULL,1)",
                id,limpiar(x.sku()),limpiar(x.nombre()));
        guardarBom(id,modeloBase,x.componentes());
        return producto(id);
    }

    @Transactional public ProductoDetalle actualizarProducto(Long id, ProductoEntrada x) {
        validarProducto(x); producto(id);
        if (duplicado("SELECT COUNT(*) FROM producto WHERE sku=? AND id_producto<>?",limpiar(x.sku()),id)) throw new ConflictoNegocioException("El SKU pertenece a otro producto.");
        db.ejecutar("UPDATE producto SET sku=?,nombre=?,rubro=?,tipo=?,codigo_plano=?,codigo_bom=?,observaciones=? WHERE id_producto=?",
                limpiar(x.sku()),limpiar(x.nombre()),limpiar(x.rubro()),limpiar(x.tipo()),limpiar(x.codigoPlano()),limpiar(x.codigoBom()),limpiar(x.observaciones()),id);
        if (x.componentes()!=null) {
            boolean usado=duplicado("SELECT COUNT(*) FROM orden_produccion_modelo om JOIN orden_produccion o ON o.id_op=om.id_op JOIN producto_modelo m ON m.id_modelo=om.id_modelo WHERE m.id_producto=? AND o.estado<>'CANCELADA'",id);
            if (usado) throw new ConflictoNegocioException("No se puede cambiar el BOM mientras exista una OP que use este producto.");
            if (duplicado("SELECT COUNT(*) FROM registro_inv r JOIN producto_detalle d ON d.id_producto_detalle=r.id_producto_detalle WHERE d.id_producto=?",id)) throw new ConflictoNegocioException("El BOM tiene consumos históricos y no se puede reemplazar.");
            db.ejecutar("UPDATE producto_detalle SET activo=0 WHERE id_producto=? AND activo=1",id);
            guardarBom(id,null,x.componentes());
        }
        return producto(id);
    }

    @Transactional public void desactivarProducto(Long id) {
        producto(id);
        if (duplicado("SELECT (SELECT COUNT(*) FROM pedido_detalle WHERE id_producto=?) + (SELECT COUNT(*) FROM orden_produccion WHERE id_producto=?)",id,id))
            throw new ConflictoNegocioException("El producto tiene historial o está referenciado; no se puede eliminar físicamente.");
        db.ejecutar("UPDATE producto SET activo=0 WHERE id_producto=?",id);
    }

    public Tiempos tiempos(Long id) {
        if (!duplicado("SELECT COUNT(*) FROM producto WHERE id_producto=? AND activo=1",id)) throw new RecursoNoEncontradoException("No existe producto activo.");
        List<TiempoFila> rows=tiempoFilas("WHERE id_producto=? AND activo=1",id);
        return plegarTiempo(id,rows);
    }


    @Transactional public Tiempos guardarTiempos(Long id, TiemposEntrada x) {
        if (!duplicado("SELECT COUNT(*) FROM producto WHERE id_producto=? AND activo=1",id)) throw new RecursoNoEncontradoException("No existe producto activo.");
        if (x==null) throw new IllegalArgumentException("Se requieren los tiempos por área.");
        BigDecimal[] vals={x.teh(),x.tem(),x.tes(),x.tep(),x.tee(),x.ted()};
        for (BigDecimal v:vals) if (v==null || v.signum()<0) throw new IllegalArgumentException("Las horas deben ser cero o mayores.");
        db.ejecutar("UPDATE producto SET horas_hombre_habilitacion=?,horas_hombre_mecanizado=?,horas_hombre_soldadura=?,horas_hombre_pintura=?,horas_hombre_ensamblaje=?,horas_hombre_despacho=? WHERE id_producto=?", vals[0],vals[1],vals[2],vals[3],vals[4],vals[5],id);
        return tiempos(id);
    }

    public List<Modelo> modelosPorProducto(Long idProducto) {
        if (!duplicado("SELECT COUNT(*) FROM producto WHERE id_producto=?",idProducto)) throw new RecursoNoEncontradoException("No existe el producto indicado.");
        return db.consultar("SELECT id_modelo,codigo_modelo,nombre,descripcion,activo FROM producto_modelo WHERE id_producto=? AND activo=1 ORDER BY codigo_modelo",
                (r,n)->modeloVista(r.getLong("id_modelo"),r.getString("codigo_modelo"),r.getString("nombre"),r.getString("descripcion"),r.getBoolean("activo")),idProducto);
    }

    @Transactional public Modelo guardarModelo(Long idProducto,Long idModelo,ModeloEntrada x) {
        if(x==null||x.codigo()==null||x.codigo().isBlank()||x.nombre()==null||x.nombre().isBlank()) throw new IllegalArgumentException("Código y nombre de modelo son obligatorios.");
        if(!duplicado("SELECT COUNT(*) FROM producto WHERE id_producto=? AND activo=1",idProducto)) throw new RecursoNoEncontradoException("No existe el producto activo.");
        if(idModelo!=null) {
            if(!duplicado("SELECT COUNT(*) FROM producto_modelo WHERE id_modelo=? AND id_producto=? AND activo=1",idModelo,idProducto)) throw new RecursoNoEncontradoException("No existe el modelo activo para este producto.");
            if(duplicado("SELECT COUNT(*) FROM orden_produccion_modelo om JOIN producto_modelo m ON m.id_modelo=om.id_modelo JOIN orden_produccion o ON o.id_op=om.id_op WHERE m.id_modelo=?",idModelo))
                throw new ConflictoNegocioException("El modelo ya fue usado por una OP y no se puede editar.");
        }
        if(duplicado("SELECT COUNT(*) FROM producto_modelo WHERE id_producto=? AND codigo_modelo=? AND id_modelo<>COALESCE(?,0)",idProducto,x.codigo().trim(),idModelo)) throw new ConflictoNegocioException("Ya existe ese código de modelo para el producto.");
        if(idModelo==null) idModelo=db.insertar("INSERT INTO producto_modelo(id_producto,codigo_modelo,nombre,descripcion,activo) VALUES(?,?,?,?,1)",idProducto,x.codigo().trim(),x.nombre().trim(),limpiar(x.descripcion()));
        else db.ejecutar("UPDATE producto_modelo SET codigo_modelo=?,nombre=?,descripcion=? WHERE id_modelo=? AND id_producto=?",x.codigo().trim(),x.nombre().trim(),limpiar(x.descripcion()),idModelo,idProducto);
        long modelId=idModelo;
        if(x.componentes()!=null) {
            if(duplicado("SELECT COUNT(*) FROM registro_inv r JOIN producto_detalle d ON d.id_producto_detalle=r.id_producto_detalle WHERE d.id_modelo=?",modelId)) throw new ConflictoNegocioException("El BOM del modelo ya tiene consumos registrados y es inmutable.");
            db.ejecutar("UPDATE producto_detalle SET activo=0 WHERE id_modelo=? AND area='ENSAMBLAJE' AND activo=1",modelId);
            for(ModeloComponenteEntrada c:x.componentes()) {
                String area=c.area()==null?"ENSAMBLAJE":c.area().trim().toUpperCase(java.util.Locale.ROOT);
                if(c.idInventario()==null||c.cantidadPorUnidad()==null||c.cantidadPorUnidad().signum()<=0||!List.of("HABILITACION","MECANIZADO","SOLDADURA","PINTURA","ENSAMBLAJE").contains(area)) throw new IllegalArgumentException("Cada componente requiere artículo, área y cantidad positiva.");
                if(!duplicado("SELECT COUNT(*) FROM inventario WHERE id_inventario=? AND activo=1",c.idInventario())) throw new RecursoNoEncontradoException("Un artículo del BOM no existe o está inactivo.");
                if(!"ENSAMBLAJE".equals(area)) continue;
                db.ejecutar("INSERT INTO producto_detalle(id_producto,id_modelo,id_inventario,area,cantidad_por_unidad,dimension,costo_unitario,activo) VALUES(?,?,?,?,?,?,?,1)",idProducto,modelId,c.idInventario(),area,c.cantidadPorUnidad(),limpiar(c.observacion()),null);
            }
        }
        return modelo(modelId);
    }

    @Transactional public void eliminarModelo(Long idProducto,Long idModelo) {
        if(!duplicado("SELECT COUNT(*) FROM producto_modelo WHERE id_modelo=? AND id_producto=?",idModelo,idProducto)) throw new RecursoNoEncontradoException("No existe ese modelo.");
        if(duplicado("SELECT COUNT(*) FROM orden_produccion_modelo WHERE id_modelo=?",idModelo)||duplicado("SELECT COUNT(*) FROM pedido_detalle WHERE id_modelo=?",idModelo)) throw new ConflictoNegocioException("El modelo está referenciado por pedidos u OP; no se puede eliminar.");
        if(duplicado("SELECT COUNT(*) FROM registro_inv r JOIN producto_detalle d ON d.id_producto_detalle=r.id_producto_detalle WHERE d.id_modelo=?",idModelo)) throw new ConflictoNegocioException("El BOM del modelo tiene movimientos históricos y no se puede eliminar.");
        db.ejecutar("DELETE FROM producto_detalle WHERE id_modelo=?",idModelo);
        db.ejecutar("DELETE FROM producto_modelo WHERE id_modelo=? AND id_producto=?",idModelo,idProducto);
    }

    private Modelo modelo(Long id) {
        Modelo x=db.consultarUno("SELECT id_modelo,codigo_modelo,nombre,descripcion,activo FROM producto_modelo WHERE id_modelo=?",
                (r,n)->modeloVista(r.getLong("id_modelo"),r.getString("codigo_modelo"),r.getString("nombre"),r.getString("descripcion"),r.getBoolean("activo")),id);
        if(x==null) throw new RecursoNoEncontradoException("No existe el modelo.");
        return x;
    }
    private Modelo modeloVista(Long id,String codigo,String nombre,String descripcion,boolean activo) {
        List<ModeloComponente> componentes=componentesModelo(id);
        BigDecimal costo=componentes.stream().map(ModeloComponente::costoSubtotal).reduce(BigDecimal.ZERO,BigDecimal::add).setScale(4,java.math.RoundingMode.HALF_UP);
        return new Modelo(id,codigo,nombre,descripcion,activo,componentes,costo);
    }
    private List<ModeloComponente> componentesModelo(Long id) {
        return db.consultar("SELECT d.id_producto_detalle,d.id_inventario,i.codigo,i.nombre,i.tipo_componente,i.unidad,i.costo_unitario,d.area,d.cantidad_por_unidad,d.dimension FROM producto_detalle d JOIN producto_modelo m ON m.id_modelo=? JOIN inventario i ON i.id_inventario=d.id_inventario WHERE d.activo=1 AND ((d.id_producto=m.id_producto AND d.id_modelo IS NULL) OR (d.id_modelo=m.id_modelo AND d.area='ENSAMBLAJE')) ORDER BY d.area,i.codigo,d.id_producto_detalle",
                (r,n)->new ModeloComponente(r.getLong("id_producto_detalle"),r.getLong("id_inventario"),r.getString("codigo"),r.getString("nombre"),r.getString("tipo_componente"),r.getString("unidad"),r.getString("area"),r.getBigDecimal("cantidad_por_unidad"),r.getString("dimension"),r.getBigDecimal("costo_unitario"),subtotal(r.getBigDecimal("cantidad_por_unidad"),r.getBigDecimal("costo_unitario"))),id);
    }

    private void guardarBom(Long idProducto,Long modeloBase,List<ComponenteEntrada> lineas) {
        if (lineas==null) return;
        for (ComponenteEntrada x:lineas) {
            Long modeloLinea=x==null?null:(x.idModelo()==null?modeloBase:x.idModelo());
            if (x==null || x.idInventario()==null || x.area()==null || x.cantidadUsada()==null || x.cantidadUsada().signum()<=0)
                throw new IllegalArgumentException("Cada línea del BOM requiere modelo, artículo, área y cantidad positiva.");
            long modelo=db.escalar("SELECT COUNT(*) FROM producto_modelo WHERE id_modelo=? AND id_producto=? AND activo=1",Long.class,modeloLinea,idProducto);
            if(modelo==0) throw new IllegalArgumentException("El modelo de una línea BOM no pertenece al producto.");
            String area=x.area().trim().toUpperCase(java.util.Locale.ROOT);
            if (!"ENSAMBLAJE".equals(area)) modeloLinea=null;
            if(!List.of("HABILITACION","MECANIZADO","SOLDADURA","PINTURA","ENSAMBLAJE").contains(area)) throw new IllegalArgumentException("Área BOM no válida.");
            if(db.escalar("SELECT COUNT(*) FROM inventario WHERE id_inventario=? AND activo=1",Long.class,x.idInventario())==0) throw new RecursoNoEncontradoException("El artículo de inventario no existe o está inactivo.");
            db.ejecutar("INSERT INTO producto_detalle(id_producto,id_modelo,id_inventario,area,cantidad_por_unidad,dimension,m2,mt_lineal,m2_plancha,unidades_por_material,costo_unitario,activo) VALUES(?,?,?,?,?,?,?,?,?,?,?,1)",
                    idProducto,modeloLinea,x.idInventario(),area,x.cantidadUsada(),limpiar(x.dimension()),limpiar(x.m2()),limpiar(x.mtLineal()),limpiar(x.m2Plancha()),cero(x.undxMat()),x.costoUnitario());
        }
    }

    private List<TiempoFila> tiempoFilas(String where,Object...params) {
        String sql="SELECT t.id_producto,t.area,t.horas FROM ("+
                "SELECT id_producto,'HABILITACION' area,horas_hombre_habilitacion horas,activo FROM producto UNION ALL "+
                "SELECT id_producto,'MECANIZADO',horas_hombre_mecanizado,activo FROM producto UNION ALL "+
                "SELECT id_producto,'SOLDADURA',horas_hombre_soldadura,activo FROM producto UNION ALL "+
                "SELECT id_producto,'PINTURA',horas_hombre_pintura,activo FROM producto UNION ALL "+
                "SELECT id_producto,'ENSAMBLAJE',horas_hombre_ensamblaje,activo FROM producto UNION ALL "+
                "SELECT id_producto,'DESPACHO',horas_hombre_despacho,activo FROM producto) t "+where+" ORDER BY t.id_producto,t.area";
        return db.consultar(sql,(r,n)->new TiempoFila(r.getLong("id_producto"),r.getString("area"),r.getBigDecimal("horas")),params);
    }
    private Tiempos plegarTiempo(Long id,List<TiempoFila> filas) {
        java.util.Map<String,BigDecimal> v=new java.util.HashMap<>();filas.forEach(f->v.put(f.area(),f.horas()));
        return new Tiempos(id,v.getOrDefault("HABILITACION",BigDecimal.ZERO),v.getOrDefault("MECANIZADO",BigDecimal.ZERO),v.getOrDefault("SOLDADURA",BigDecimal.ZERO),v.getOrDefault("PINTURA",BigDecimal.ZERO),v.getOrDefault("ENSAMBLAJE",BigDecimal.ZERO),v.getOrDefault("DESPACHO",BigDecimal.ZERO));
    }
    private Producto producto(ConsultaJpa.FilaJpa r) { return new Producto(r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getString("rubro"),r.getString("tipo"),r.getString("observaciones"),r.getString("codigo_bom"),r.getString("codigo_plano"),r.getBoolean("activo"),List.of()); }
    private boolean duplicado(String sql,Object...p) { Long n=db.escalar(sql,Long.class,p);return n!=null&&n>0; }
    private String like(String s) { return s==null||s.isBlank()?null:"%"+s.trim()+"%"; }
    private String limpiar(String s) { return s==null||s.isBlank()?null:s.trim(); }
    private BigDecimal cero(BigDecimal x) { return x==null?BigDecimal.ZERO:x; }
    private BigDecimal subtotal(BigDecimal cantidad,BigDecimal costoUnitario) { return cero(cantidad).multiply(cero(costoUnitario)).setScale(4,java.math.RoundingMode.HALF_UP); }
    private void validarCliente(ClienteEntrada x) { if(x==null||x.codigo()==null||x.codigo().isBlank()||x.razonSocial()==null||x.razonSocial().isBlank())throw new IllegalArgumentException("Código y razón social son obligatorios."); }
    private void validarProveedor(ProveedorEntrada x) { if(x==null||x.razonSocial()==null||x.razonSocial().isBlank())throw new IllegalArgumentException("La razón social es obligatoria."); }
    private void validarProducto(ProductoEntrada x) { if(x==null||x.sku()==null||x.sku().isBlank()||x.nombre()==null||x.nombre().isBlank())throw new IllegalArgumentException("SKU y nombre son obligatorios."); }

    public record Cliente(Long id,String codigo,String razonSocial,String ruc,String correo,String telefono,String direccion,boolean activo){}
    public record ClienteEntrada(String codigo,String razonSocial,String ruc,String correo,String telefono,String direccion){}
    public record Proveedor(Long id,String codigo,String ruc,String razonSocial,String rubro,String contacto,String correo,String telefono,String direccion,boolean activo){}
    public record ProveedorEntrada(String codigo,String ruc,String razonSocial,String rubro,String contacto,String correo,String telefono,String direccion){}
    public record Producto(Long id,String sku,String nombre,String rubro,String tipo,String observaciones,String codigoBom,String codigoPlano,boolean activo,List<CostoProduccionModelo> costosProduccion){}
    public record CostoProduccionModelo(String codigoModelo,BigDecimal costoProduccion){}
    public record ProductoDetalle(Producto producto,List<Componente> componentes){}
    public record ProductoEntrada(Long idInventario,String sku,String nombre,String rubro,String tipo,String observaciones,String codigoBom,String codigoPlano,List<ComponenteEntrada> componentes){}
    public record Componente(Long id,Long idModelo,String codigoModelo,String modelo,Long idInventario,String codigoInventario,String inventario,String unidad,String tipoInventario,String area,BigDecimal cantidadUsada,String dimension,String m2,String mtLineal,String m2Plancha,BigDecimal undxMat,BigDecimal costoUnitario,BigDecimal costoSubtotal,boolean activo){}
    public record ComponenteEntrada(Long idInventario,BigDecimal cantidadUsada,String dimension,String m2,String mtLineal,String m2Plancha,BigDecimal undxMat,Long idModelo,String area,BigDecimal costoUnitario){}
    public record Tiempos(Long idProducto,BigDecimal habilitado,BigDecimal mecanizado,BigDecimal soldadura,BigDecimal pintura,BigDecimal ensamblaje,BigDecimal despacho){}
    public record TiemposEntrada(BigDecimal teh,BigDecimal tem,BigDecimal tes,BigDecimal tep,BigDecimal tee,BigDecimal ted){}
    public record Modelo(Long id,String codigo,String nombre,String descripcion,boolean activo,List<ModeloComponente> componentes,BigDecimal costoBomUnidad){}
    public record ModeloEntrada(String codigo,String nombre,String descripcion,List<ModeloComponenteEntrada> componentes){}
    public record ModeloComponente(Long idDetalle,Long idInventario,String codigo,String nombre,String tipoComponente,String unidad,String area,BigDecimal cantidadPorUnidad,String observacion,BigDecimal costoUnitario,BigDecimal costoSubtotal){}
    public record ModeloComponenteEntrada(Long idInventario,BigDecimal cantidadPorUnidad,String observacion,String area){}
    private record TiempoFila(Long idProducto,String area,BigDecimal horas){}
    private record CostoModeloFila(Long idProducto,String codigoModelo,BigDecimal costo){}
}
