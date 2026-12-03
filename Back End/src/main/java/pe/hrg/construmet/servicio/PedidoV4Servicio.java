package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.List;

/** Pedido V4: una fila por SKU+modelo, atención calculada solo desde despachos inmutables. */
@Service
@Transactional(readOnly = true)
public class PedidoV4Servicio {
    private final ConsultaJpa db;
    public PedidoV4Servicio(ConsultaJpa db) { this.db=db; }

    @Transactional public PedidoVista crear(Comando c) {
        validar(c);
        if(existe("SELECT COUNT(*) FROM pedido WHERE codigo_pedido=?",c.codigo().trim())) throw new ConflictoNegocioException("El código de pedido ya existe.");
        exigir("SELECT COUNT(*) FROM cliente WHERE id_cliente=? AND activo=1",c.idCliente(),"El cliente no existe o está inactivo.");
        validarLineas(c.lineas());
        long id=db.insertar("INSERT INTO pedido(id_cliente,codigo_pedido,fecha_emision,fecha_requerimiento,estado,observacion,activo) VALUES(?,?,?,?,'REGISTRADO',?,1)",c.idCliente(),c.codigo().trim(),c.fechaEmision(),c.fechaRequerimiento(),limpiar(c.observacion()));
        for(LineaEntrada l:c.lineas()) insertarLinea(id,l);
        return obtener(id);
    }

    @Transactional public ImportacionVista importarCsv(String contenido) {
        if (contenido == null || contenido.isBlank()) throw new IllegalArgumentException("El archivo CSV está vacío.");
        List<List<String>> filas = parseCsv(contenido.replaceFirst("^\\uFEFF", ""));
        if (filas.size() < 2) throw new IllegalArgumentException("El CSV debe incluir encabezados y al menos una línea de pedido.");
        List<String> encabezados = filas.remove(0).stream().map(PedidoV4Servicio::normalizarEncabezado).toList();
        Map<String,Integer> columnas = new LinkedHashMap<>();
        for (int i=0;i<encabezados.size();i++) columnas.putIfAbsent(encabezados.get(i),i);
        List<String> requeridos = List.of("codigo_pedido","cliente_ruc","fecha_emision","sku","codigo_modelo","cantidad");
        List<String> faltantes = requeridos.stream().filter(h -> !columnas.containsKey(h)).toList();
        if (!faltantes.isEmpty()) throw new IllegalArgumentException("Faltan columnas requeridas: " + String.join(", ",faltantes) + ".");
        Map<String,PedidoImportado> porCodigo = new LinkedHashMap<>();
        for (int i=0;i<filas.size();i++) {
            List<String> fila = filas.get(i);
            if (fila.stream().allMatch(String::isBlank)) continue;
            int numeroFila=i+2;
            String codigo=celda(fila,columnas,"codigo_pedido").trim();
            String ruc=celda(fila,columnas,"cliente_ruc").replaceAll("\\D","");
            String sku=celda(fila,columnas,"sku").trim();
            String codigoModelo=celda(fila,columnas,"codigo_modelo").trim();
            LocalDate emision=parseFecha(celda(fila,columnas,"fecha_emision"),numeroFila,"fecha_emision");
            String requerimientoTexto=celdaOpcional(fila,columnas,"fecha_requerimiento");
            LocalDate requerida=requerimientoTexto.isBlank()?null:parseFecha(requerimientoTexto,numeroFila,"fecha_requerimiento");
            if (codigo.isBlank()||ruc.isBlank()||sku.isBlank()||codigoModelo.isBlank()) throw new IllegalArgumentException("Fila "+numeroFila+": código, RUC, SKU y modelo son obligatorios.");
            BigDecimal cantidad;
            try { cantidad=new BigDecimal(celda(fila,columnas,"cantidad").trim().replace(",",".")); }
            catch (NumberFormatException ex) { throw new IllegalArgumentException("Fila "+numeroFila+": cantidad no válida."); }
            String observacion=celdaOpcional(fila,columnas,"observacion");
            ImportacionCabecera cabecera=new ImportacionCabecera(codigo,ruc,emision,requerida,observacion);
            PedidoImportado pedido=porCodigo.get(codigo);
            if (pedido!=null&&!pedido.cabecera().equals(cabecera)) throw new IllegalArgumentException("Fila "+numeroFila+": el pedido "+codigo+" repite datos de cabecera distintos.");
            if (pedido==null) { pedido=new PedidoImportado(cabecera,new ArrayList<>()); porCodigo.put(codigo,pedido); }
            pedido.lineas().add(new ImportacionLinea(sku,codigoModelo,cantidad,numeroFila));
        }
        if (porCodigo.isEmpty()) throw new IllegalArgumentException("No se encontraron pedidos para importar.");

        List<Comando> comandos=new ArrayList<>();
        for (PedidoImportado pedido : porCodigo.values()) {
            ImportacionCabecera h=pedido.cabecera();
            if (existe("SELECT COUNT(*) FROM pedido WHERE codigo_pedido=?",h.codigo())) throw new ConflictoNegocioException("El pedido "+h.codigo()+" ya existe.");
            Long idCliente=db.escalar("SELECT id_cliente FROM cliente WHERE activo=1 AND REPLACE(REPLACE(ruc,'-',''),' ','')=?",Long.class,h.ruc());
            if (idCliente==null) throw new RecursoNoEncontradoException("No existe cliente activo con RUC "+h.ruc()+" (pedido "+h.codigo()+").");
            List<LineaEntrada> lineas=new ArrayList<>();
            for (ImportacionLinea linea:pedido.lineas()) {
                Long idProducto=db.escalar("SELECT id_producto FROM producto WHERE activo=1 AND UPPER(sku)=UPPER(?)",Long.class,linea.sku());
                if (idProducto==null) throw new RecursoNoEncontradoException("Fila "+linea.fila()+": no existe SKU activo "+linea.sku()+".");
                Long idModelo=db.escalar("SELECT id_modelo FROM producto_modelo WHERE id_producto=? AND activo=1 AND UPPER(codigo_modelo)=UPPER(?)",Long.class,idProducto,linea.codigoModelo());
                if (idModelo==null) throw new RecursoNoEncontradoException("Fila "+linea.fila()+": el modelo "+linea.codigoModelo()+" no pertenece al SKU "+linea.sku()+".");
                lineas.add(new LineaEntrada(idProducto,idModelo,linea.cantidad(),BigDecimal.ZERO,h.observacion()));
            }
            Comando comando=new Comando(h.codigo(),idCliente,h.emision(),h.requerimiento(),h.observacion(),lineas);
            validar(comando); validarLineas(comando.lineas());
            comandos.add(comando);
        }
        List<PedidoVista> creados=new ArrayList<>();
        for (Comando comando:comandos) creados.add(crear(comando));
        return new ImportacionVista(creados.size(),creados.stream().map(PedidoVista::codigo).toList());
    }

    @Transactional public PedidoVista actualizar(Long id,Comando c) {
        validar(c); PedidoCabecera anterior=cabecera(id);
        if(!"REGISTRADO".equals(anterior.estado())) throw new ConflictoNegocioException("Solo se editan pedidos aún no iniciados.");
        if(existe("SELECT COUNT(*) FROM pedido WHERE codigo_pedido=? AND id_pedido<>?",c.codigo().trim(),id)) throw new ConflictoNegocioException("El código de pedido ya existe.");
        exigir("SELECT COUNT(*) FROM cliente WHERE id_cliente=? AND activo=1",c.idCliente(),"El cliente no existe o está inactivo.");
        if(existe("SELECT COUNT(*) FROM pedido_detalle d JOIN producto_modelo m ON m.id_modelo=d.id_modelo JOIN orden_produccion_modelo om ON om.id_modelo=m.id_modelo JOIN orden_produccion op ON op.id_op=om.id_op WHERE d.id_pedido=? AND op.estado<>'CANCELADA'",id))
            throw new ConflictoNegocioException("El modelo del pedido ya está programado en producción; no se pueden reemplazar sus líneas.");
        if(existe("SELECT COUNT(*) FROM registro_inv_produccion r JOIN pedido_detalle d ON d.id_detalle_pedido=r.id_detalle_pedido WHERE d.id_pedido=?",id))
            throw new ConflictoNegocioException("El pedido tiene despachos registrados y su historial es inmutable.");
        validarLineas(c.lineas());
        db.ejecutar("UPDATE pedido SET id_cliente=?,codigo_pedido=?,fecha_emision=?,fecha_requerimiento=?,observacion=? WHERE id_pedido=?",c.idCliente(),c.codigo().trim(),c.fechaEmision(),c.fechaRequerimiento(),limpiar(c.observacion()),id);
        db.ejecutar("UPDATE pedido_detalle SET activo=0 WHERE id_pedido=? AND activo=1",id);
        for(LineaEntrada l:c.lineas()) insertarLinea(id,l);
        return obtener(id);
    }

    @Transactional public List<PedidoVista> listar(String estado) {
        List<Long> ids=db.consultar("SELECT id_pedido FROM pedido WHERE activo=1 ORDER BY fecha_emision DESC,id_pedido DESC",(r,n)->r.getLong("id_pedido"));
        return ids.stream().map(this::obtener).filter(p->estado==null||estado.isBlank()||p.estado().equalsIgnoreCase(estado.trim())).toList();
    }
    @Transactional public PedidoVista obtener(Long id) {
        PedidoCabecera h=cabecera(id);
        List<LineaVista> lineas=db.consultar("SELECT d.id_detalle_pedido,d.id_producto,p.sku,p.nombre,d.id_modelo,m.codigo_modelo,m.nombre AS nombre_modelo,d.cantidad,d.precio_unitario,d.observacion,COALESCE((SELECT SUM(r.cantidad) FROM registro_inv_produccion r WHERE r.id_detalle_pedido=d.id_detalle_pedido AND r.tipo='DESPACHO'),0) AS atendido FROM pedido_detalle d JOIN producto p ON p.id_producto=d.id_producto JOIN producto_modelo m ON m.id_modelo=d.id_modelo WHERE d.id_pedido=? AND d.activo=1 ORDER BY d.id_detalle_pedido",
                (r,n)->new LineaVista(r.getLong("id_detalle_pedido"),r.getLong("id_producto"),r.getString("sku"),r.getString("nombre"),r.getLong("id_modelo"),r.getString("codigo_modelo"),r.getString("nombre_modelo"),r.getBigDecimal("cantidad"),r.getBigDecimal("atendido").min(r.getBigDecimal("cantidad")),r.getBigDecimal("precio_unitario"),r.getString("observacion"),r.getString("codigo_modelo"),true,true,List.of()),id);
        boolean completa=!lineas.isEmpty()&&lineas.stream().allMatch(l->l.cantidadAtendida().compareTo(l.cantidad())>=0);
        boolean tieneDespachos=lineas.stream().anyMatch(l->l.cantidadAtendida().signum()>0);
        String estadoVista=completa?"ATENDIDO":tieneDespachos?"EN_PRODUCCION":h.estado();
        return new PedidoVista(h.id(),h.codigo(),h.idCliente(),h.cliente(),h.fechaEmision(),h.fechaRequerimiento(),estadoVista,h.observacion(),lineas);
    }
    @Transactional public void eliminar(Long id) {
        cabecera(id);
        if(existe("SELECT COUNT(*) FROM pedido_detalle d JOIN registro_inv_produccion r ON r.id_detalle_pedido=d.id_detalle_pedido WHERE d.id_pedido=?",id)) throw new ConflictoNegocioException("No se puede eliminar un pedido con despachos históricos.");
        if(existe("SELECT COUNT(*) FROM pedido_detalle d JOIN producto_modelo m ON m.id_modelo=d.id_modelo JOIN orden_produccion_modelo om ON om.id_modelo=m.id_modelo JOIN orden_produccion op ON op.id_op=om.id_op WHERE d.id_pedido=? AND op.estado<>'CANCELADA'",id)) throw new ConflictoNegocioException("No se puede eliminar un pedido que ya fue programado en una OP.");
        db.ejecutar("UPDATE pedido_detalle SET activo=0 WHERE id_pedido=?",id); db.ejecutar("UPDATE pedido SET activo=0,estado='CANCELADO' WHERE id_pedido=?",id);
    }

    private void insertarLinea(Long idPedido,LineaEntrada l) {
        BigDecimal precio=l.precioUnitario();
        // El catálogo de producto no guarda precios. El campo histórico de pedido_detalle
        // se conserva por compatibilidad, pero una línea nueva sin precio se registra en cero.
        if(precio==null) precio=BigDecimal.ZERO;
        db.ejecutar("INSERT INTO pedido_detalle(id_pedido,id_producto,id_modelo,cantidad,precio_unitario,observacion,activo) VALUES(?,?,?,?,?,?,1)",idPedido,l.idProducto(),l.idModelo(),l.cantidad(),precio,limpiar(l.observacion()));
    }
    private void validarLineas(List<LineaEntrada> lineas) {
        if(lineas==null||lineas.isEmpty()) throw new IllegalArgumentException("El pedido debe incluir al menos una línea.");
        for(LineaEntrada l:lineas) {
            if(l==null||l.idProducto()==null||l.idModelo()==null||l.cantidad()==null||l.cantidad().signum()<=0||l.cantidad().stripTrailingZeros().scale()>0) throw new IllegalArgumentException("Cada línea requiere producto, modelo y cantidad entera positiva.");
            if(l.precioUnitario()!=null&&l.precioUnitario().signum()<0) throw new IllegalArgumentException("El precio no puede ser negativo.");
            exigir("SELECT COUNT(*) FROM producto p JOIN producto_modelo m ON m.id_producto=p.id_producto WHERE p.id_producto=? AND m.id_modelo=? AND p.activo=1 AND m.activo=1",new Object[]{l.idProducto(),l.idModelo()},"El modelo no pertenece al producto o está inactivo.");
        }
    }
    private void validar(Comando c) {
        if(c==null||c.codigo()==null||c.codigo().isBlank()||c.codigo().trim().length()>60||c.idCliente()==null||c.fechaEmision()==null) throw new IllegalArgumentException("Código, cliente y fecha de emisión son obligatorios.");
        if(c.fechaRequerimiento()!=null&&c.fechaRequerimiento().isBefore(c.fechaEmision())) throw new IllegalArgumentException("La fecha requerida no puede preceder a la emisión.");
    }
    private PedidoCabecera cabecera(Long id) {
        PedidoCabecera h=db.consultarUno("SELECT p.id_pedido,p.codigo_pedido,p.id_cliente,c.razon_social,p.fecha_emision,p.fecha_requerimiento,p.estado,p.observacion FROM pedido p JOIN cliente c ON c.id_cliente=p.id_cliente WHERE p.id_pedido=? AND p.activo=1",(r,n)->new PedidoCabecera(r.getLong("id_pedido"),r.getString("codigo_pedido"),r.getLong("id_cliente"),r.getString("razon_social"),r.getObject("fecha_emision",LocalDate.class),r.getObject("fecha_requerimiento",LocalDate.class),r.getString("estado"),r.getString("observacion")),id);
        if(h==null) throw new RecursoNoEncontradoException("No existe el pedido activo indicado."); return h;
    }
    private boolean existe(String sql,Object...p) { Long n=db.escalar(sql,Long.class,p); return n!=null&&n>0; }
    private void exigir(String sql,Object valor,String error) { exigir(sql,new Object[]{valor},error); }
    private void exigir(String sql,Object[] valores,String error) { Long n=db.escalar(sql,Long.class,valores); if(n==null||n==0) throw new RecursoNoEncontradoException(error); }
    private static String limpiar(String s) { return s==null||s.isBlank()?null:s.trim(); }
    private static String celda(List<String> row,Map<String,Integer> columns,String name) { int i=columns.get(name);return i<row.size()?Objects.toString(row.get(i),""):""; }
    private static String celdaOpcional(List<String> row,Map<String,Integer> columns,String name) { return columns.containsKey(name)?celda(row,columns,name).trim():""; }
    private static LocalDate parseFecha(String text,int fila,String columna) { try{return LocalDate.parse(text.trim());}catch(DateTimeParseException ex){throw new IllegalArgumentException("Fila "+fila+": "+columna+" debe tener formato AAAA-MM-DD.");} }
    private static String normalizarEncabezado(String text) { return text.trim().toLowerCase(Locale.ROOT).replace("á","a").replace("é","e").replace("í","i").replace("ó","o").replace("ú","u").replaceAll("[\\s-]+","_"); }
    @Transactional public ImportacionVista importarExcel(byte[] contenido) {
        return importarCsv(excelComoCsv(contenido));
    }

    static List<List<String>> parseExcel(byte[] contenido) {
        if (contenido == null || contenido.length == 0) throw new IllegalArgumentException("El Excel estÃ¡ vacÃ­o.");
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(contenido))) {
            if (workbook.getNumberOfSheets() == 0) throw new IllegalArgumentException("El Excel no contiene hojas.");
            var sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            if (sheet.getLastRowNum() > 10_000) throw new IllegalArgumentException("El Excel supera el maximo de 10,000 filas.");
            int maxColumns = 0;
            for (Row row : sheet) maxColumns = Math.max(maxColumns, row.getLastCellNum());
            if (maxColumns > 64) throw new IllegalArgumentException("El Excel supera el maximo de 64 columnas.");
            List<List<String>> rows = new ArrayList<>();
            for (Row row : sheet) {
                List<String> values = new ArrayList<>(maxColumns);
                for (int column = 0; column < maxColumns; column++) values.add(valorExcel(row.getCell(column), formatter, evaluator));
                rows.add(values);
            }
            return rows;
        } catch (IOException ex) {
            throw new IllegalArgumentException("No se pudo leer el Excel. Usa un archivo .xlsx vÃ¡lido.", ex);
        }
    }

    private static String excelComoCsv(byte[] contenido) {
        return parseExcel(contenido).stream()
                .map(row -> row.stream().map(value -> "\"" + value.replace("\"", "\"\"") + "\"").collect(java.util.stream.Collectors.joining(";")))
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private static String valorExcel(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null || cell.getCellType() == CellType.BLANK) return "";
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return LocalDateTime.of(1899, 12, 30, 0, 0)
                    .plusSeconds(Math.round(cell.getNumericCellValue() * 86400d)).toLocalDate().toString();
        }
        return formatter.formatCellValue(cell, evaluator).trim();
    }

    static List<List<String>> parseCsv(String text) {
        String primera=text.split("\\r?\\n",2)[0]; char delimiter=';';
        for(char candidate:new char[]{';',',','\t'}) if(countOutsideQuotes(primera,candidate)>countOutsideQuotes(primera,delimiter)) delimiter=candidate;
        List<List<String>> rows=new ArrayList<>();List<String> row=new ArrayList<>();StringBuilder value=new StringBuilder();boolean quoted=false;
        for(int i=0;i<text.length();i++) { char ch=text.charAt(i);
            if(ch=='"'&&quoted&&i+1<text.length()&&text.charAt(i+1)=='"'){value.append('"');i++;}
            else if(ch=='"')quoted=!quoted;
            else if(ch==delimiter&&!quoted){row.add(value.toString());value.setLength(0);}
            else if((ch=='\n'||ch=='\r')&&!quoted){if(ch=='\r'&&i+1<text.length()&&text.charAt(i+1)=='\n')i++;row.add(value.toString());rows.add(row);row=new ArrayList<>();value.setLength(0);}
            else value.append(ch);
        }
        if(value.length()>0||!row.isEmpty()){row.add(value.toString());rows.add(row);}
        return rows;
    }
    private static int countOutsideQuotes(String line,char target){int count=0;boolean quoted=false;for(int i=0;i<line.length();i++){char ch=line.charAt(i);if(ch=='"'){if(quoted&&i+1<line.length()&&line.charAt(i+1)=='"')i++;else quoted=!quoted;}else if(ch==target&&!quoted)count++;}return count;}
    private record PedidoCabecera(Long id,String codigo,Long idCliente,String cliente,LocalDate fechaEmision,LocalDate fechaRequerimiento,String estado,String observacion){}
    private record ImportacionCabecera(String codigo,String ruc,LocalDate emision,LocalDate requerimiento,String observacion){}
    private record ImportacionLinea(String sku,String codigoModelo,BigDecimal cantidad,int fila){}
    private record PedidoImportado(ImportacionCabecera cabecera,List<ImportacionLinea> lineas){}
    public record Comando(String codigo,Long idCliente,LocalDate fechaEmision,LocalDate fechaRequerimiento,String observacion,List<LineaEntrada> lineas){}
    public record LineaEntrada(Long idProducto,Long idModelo,BigDecimal cantidad,BigDecimal precioUnitario,String observacion){}
    public record PedidoVista(Long id,String codigo,Long idCliente,String cliente,LocalDate fechaEmision,LocalDate fechaRequerimiento,String estado,String observacion,List<LineaVista> detalles){}
    public record ImportacionVista(int pedidosImportados,List<String> codigos){ }
    public record LineaVista(Long idDetalle,Long idProducto,String codigoSku,String producto,Long idModelo,String codigoModelo,String nombreModelo,BigDecimal cantidad,BigDecimal cantidadAtendida,BigDecimal precioUnitario,String observacion,String descripcionConfiguracion,boolean llevaComponentesEnsamblaje,boolean configuracionEnsamblajeDefinida,List<Object> componentesEnsamblaje){}
}
