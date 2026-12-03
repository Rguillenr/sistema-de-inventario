package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Calcula faltantes de compra sin reservar ni modificar saldos. */
@Service
@Transactional(readOnly = true)
public class CalculadoraComprasV4Servicio {
    private static final List<String> AREAS = List.of("HABILITACION", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE");
    private final ConsultaJpa db;

    public CalculadoraComprasV4Servicio(ConsultaJpa db) { this.db = db; }

    public Resultado calcular(List<Long> idsPmp) {
        if (idsPmp == null || idsPmp.isEmpty() || idsPmp.stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("Selecciona al menos un PMP.");
        List<Long> ids = idsPmp.stream().distinct().toList();
        String marks = String.join(",", Collections.nCopies(ids.size(), "?"));
        long encontrados = nvl(db.escalar("SELECT COUNT(*) FROM orden_maestra_produccion WHERE id_pmp IN (" + marks + ") AND estado<>'CANCELADA'", Long.class, ids.toArray()));
        if (encontrados != ids.size()) throw new RecursoNoEncontradoException("Uno o más PMP no existen o están cancelados.");

        List<Programa> programa = db.consultar("SELECT o.id_producto,om.id_modelo,om.destino,om.fase_objetivo_stock,om.cantidad_programada,p.sku,p.nombre,pm.codigo_modelo " +
                        "FROM orden_produccion o JOIN orden_produccion_modelo om ON om.id_op=o.id_op " +
                        "JOIN producto p ON p.id_producto=o.id_producto JOIN producto_modelo pm ON pm.id_modelo=om.id_modelo " +
                        "WHERE o.id_pmp IN (" + marks + ") AND o.estado<>'CANCELADA' ORDER BY o.id_pmp,o.secuencia_pmp,om.id_op_modelo",
                (r,n)->new Programa(r.getLong("id_producto"),r.getLong("id_modelo"),r.getString("destino"),r.getString("fase_objetivo_stock"),r.getBigDecimal("cantidad_programada"),r.getString("sku"),r.getString("nombre"),r.getString("codigo_modelo")),ids.toArray());
        if (programa.isEmpty()) throw new IllegalArgumentException("Los PMP seleccionados no tienen cantidades programadas.");

        Map<String,GrupoModelo> grupos = new LinkedHashMap<>();
        for (Programa p : programa) {
            if (p.cantidad() == null || p.cantidad().signum() <= 0) continue;
            String key = p.idProducto() + ":" + p.idModelo();
            GrupoModelo g = grupos.computeIfAbsent(key, ignored -> new GrupoModelo(p));
            g.demanda = g.demanda.add(p.cantidad());
            g.cantidadPorObjetivo.merge(Objects.toString(p.destino(), "PEDIDO") + ":" + Objects.toString(p.fase(), ""), p.cantidad(), BigDecimal::add);
        }

        Map<String,Requerimiento> requerimientos = new LinkedHashMap<>();
        for (GrupoModelo g : grupos.values()) {
            List<Componente> bom = db.consultar("SELECT d.id_inventario,d.id_modelo,d.area,d.cantidad_por_unidad,i.codigo,i.nombre,i.unidad,i.tipo_inventario,i.stock_actual,i.costo_unitario " +
                            "FROM producto_detalle d JOIN inventario i ON i.id_inventario=d.id_inventario " +
                            "WHERE d.id_producto=? AND d.activo=1 AND (d.id_modelo IS NULL OR (d.id_modelo=? AND d.area='ENSAMBLAJE')) " +
                            "ORDER BY FIELD(d.area,'HABILITACION','MECANIZADO','SOLDADURA','PINTURA','ENSAMBLAJE'),d.id_producto_detalle",
                    (r,n)->new Componente(r.getLong("id_inventario"),r.getObject("id_modelo",Long.class),r.getString("area"),r.getBigDecimal("cantidad_por_unidad"),r.getString("codigo"),r.getString("nombre"),r.getString("unidad"),r.getString("tipo_inventario"),r.getBigDecimal("stock_actual"),r.getBigDecimal("costo_unitario")),g.programa.idProducto(),g.programa.idModelo());
            List<String> ruta = bom.stream().map(Componente::area).filter(Objects::nonNull).distinct().sorted(Comparator.comparingInt(a -> { int i=AREAS.indexOf(a); return i<0?Integer.MAX_VALUE:i; })).toList();
            if (ruta.isEmpty()) continue;
            Map<Integer,BigDecimal> stockPorFase = saldosProduccion(g.programa.idProducto(),g.programa.idModelo(),ruta);
            Map<Integer,BigDecimal> demandaPorObjetivo = new TreeMap<>(Comparator.reverseOrder());
            for (var objetivo : g.cantidadPorObjetivo.entrySet()) {
                int idx = indiceObjetivo(objetivo.getKey(), ruta);
                if (idx >= 0) demandaPorObjetivo.merge(idx, objetivo.getValue(), BigDecimal::add);
            }
            List<AsignacionWip> wipAplicado = asignarWip(stockPorFase, demandaPorObjetivo);
            for (Componente c : bom) {
                if (!ruta.contains(c.area()) || c.cantidad() == null) continue;
                int areaIndex = ruta.indexOf(c.area());
                BigDecimal unidadesPendientes = unidadesPendientes(areaIndex, demandaPorObjetivo, wipAplicado);
                BigDecimal total = c.cantidad().multiply(unidadesPendientes);
                String llave = g.programa.idProducto()+":"+g.programa.idModelo()+":"+c.idInventario();
                Requerimiento req = requerimientos.computeIfAbsent(llave, ignored -> new Requerimiento(c,g.programa));
                req.cantidad = req.cantidad.add(total);
                req.areas.add(c.area());
            }
        }

        Map<Long,BigDecimal> stockRestante = new HashMap<>();
        List<LineaCompra> lineas = new ArrayList<>();
        for (Requerimiento r : requerimientos.values()) {
            BigDecimal stock = stockRestante.computeIfAbsent(r.componente.idInventario(), ignored -> Optional.ofNullable(r.componente.stock()).orElse(BigDecimal.ZERO));
            BigDecimal aplicado = stock.min(r.cantidad);
            stockRestante.put(r.componente.idInventario(),stock.subtract(aplicado));
            BigDecimal faltante = r.cantidad.subtract(aplicado).max(BigDecimal.ZERO);
            BigDecimal costo = Optional.ofNullable(r.componente.costo()).orElse(BigDecimal.ZERO);
            lineas.add(new LineaCompra(r.programa.sku(),r.programa.producto(),r.programa.codigoModelo(),r.componente.idInventario(),r.componente.codigo(),r.componente.nombre(),r.componente.tipo(),r.componente.unidad(),String.join(", ",r.areas),r.cantidad,aplicado,faltante,costo,faltante.multiply(costo).setScale(4,RoundingMode.HALF_UP)));
        }
        lineas.sort(Comparator.comparing(LineaCompra::sku,Comparator.nullsLast(String::compareToIgnoreCase)).thenComparing(LineaCompra::codigo,Comparator.nullsLast(String::compareToIgnoreCase)));
        return new Resultado(ids,programa.stream().map(Programa::sku).distinct().toList(),lineas,
                lineas.stream().map(LineaCompra::costoFaltante).reduce(BigDecimal.ZERO,BigDecimal::add));
    }

    private Map<Integer,BigDecimal> saldosProduccion(long producto,long modelo,List<String> ruta) {
        List<Saldo> saldos = db.consultar("SELECT i.fase,SUM(i.cantidad) cantidad FROM inv_produccion i JOIN producto_modelo m ON m.id_modelo=i.id_modelo " +
                        "WHERE m.id_producto=? AND i.id_modelo=? AND i.clasificacion='STOCK' AND i.cantidad>0 GROUP BY i.fase",
                (r,n)->new Saldo(r.getString("fase"),r.getBigDecimal("cantidad")),producto,modelo);
        Map<Integer,BigDecimal> porArea = new HashMap<>();
        for (Saldo saldo : saldos) {
            String area = switch (saldo.fase()) {
                case "HABILITADO" -> "HABILITACION";
                case "PINTADO" -> "PINTURA";
                case "ENSAMBLADO" -> ruta.contains("ENSAMBLAJE") ? "ENSAMBLAJE" : "PINTURA";
                default -> null;
            };
            int index = area == null ? -1 : ruta.indexOf(area);
            if (index < 0) continue;
            porArea.merge(index,saldo.cantidad(),BigDecimal::add);
        }
        return porArea;
    }

    static List<AsignacionWip> asignarWip(Map<Integer,BigDecimal> stock, Map<Integer,BigDecimal> demanda) {
        Map<Integer,BigDecimal> restante = new TreeMap<>(Comparator.reverseOrder());
        restante.putAll(demanda);
        List<AsignacionWip> resultado = new ArrayList<>();
        for (var fase : new TreeMap<>(stock).descendingMap().entrySet()) {
            BigDecimal disponible = fase.getValue();
            for (var objetivo : restante.entrySet()) {
                if (disponible.signum() <= 0) break;
                BigDecimal cantidad = disponible.min(objetivo.getValue());
                if (cantidad.signum() <= 0) continue;
                resultado.add(new AsignacionWip(objetivo.getKey(), fase.getKey(), cantidad));
                disponible = disponible.subtract(cantidad);
                restante.put(objetivo.getKey(), objetivo.getValue().subtract(cantidad));
            }
        }
        return resultado;
    }

    static BigDecimal unidadesPendientes(int area, Map<Integer,BigDecimal> demanda, List<AsignacionWip> wip) {
        BigDecimal total = demanda.entrySet().stream().filter(e -> e.getKey() >= area).map(Map.Entry::getValue).reduce(BigDecimal.ZERO,BigDecimal::add);
        BigDecimal procesado = wip.stream().filter(a -> a.objetivo() >= area && a.fase() >= area).map(AsignacionWip::cantidad).reduce(BigDecimal.ZERO,BigDecimal::add);
        return total.subtract(procesado).max(BigDecimal.ZERO);
    }

    private static int indiceObjetivo(String valor, List<String> ruta) {
        String[] partes = valor.split(":", 2);
        if (partes.length > 1 && "STOCK".equalsIgnoreCase(partes[0])) {
            String area = switch (partes[1]) {
                case "HABILITADO" -> "HABILITACION";
                case "PINTADO" -> "PINTURA";
                case "ENSAMBLADO" -> ruta.contains("ENSAMBLAJE") ? "ENSAMBLAJE" : "PINTURA";
                default -> "";
            };
            return ruta.indexOf(area);
        }
        return ruta.size() - 1;
    }
    private static long nvl(Long value) { return value==null?0:value; }
    private static final class GrupoModelo {
        private final Programa programa; private BigDecimal demanda=BigDecimal.ZERO; private final Map<String,BigDecimal> cantidadPorObjetivo=new LinkedHashMap<>();
        private GrupoModelo(Programa programa){this.programa=programa;}
    }
    private static final class Requerimiento {
        private final Componente componente; private final Programa programa; private BigDecimal cantidad=BigDecimal.ZERO; private final Set<String> areas=new LinkedHashSet<>();
        private Requerimiento(Componente componente,Programa programa){this.componente=componente;this.programa=programa;}
    }
    private record Programa(long idProducto,long idModelo,String destino,String fase,BigDecimal cantidad,String sku,String producto,String codigoModelo){}
    private record Componente(long idInventario,Long idModelo,String area,BigDecimal cantidad,String codigo,String nombre,String unidad,String tipo,BigDecimal stock,BigDecimal costo){}
    private record Saldo(String fase,BigDecimal cantidad){}
    record AsignacionWip(int objetivo,int fase,BigDecimal cantidad){}
    public record LineaCompra(String sku,String producto,String codigoModelo,Long idInventario,String codigo,String material,String tipoInventario,String unidad,String areas,BigDecimal requerido,BigDecimal disponible,BigDecimal faltante,BigDecimal costoUnitario,BigDecimal costoFaltante){}
    public record Resultado(List<Long> idsPmp,List<String> productos,List<LineaCompra> lineas,BigDecimal costoTotalFaltante){}
}
