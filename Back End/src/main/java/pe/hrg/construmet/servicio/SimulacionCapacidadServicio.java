package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Simulación de una semana de capacidad; no persiste resultados ni crea fechas estimadas. */
@Service
public class SimulacionCapacidadServicio {
    private static final List<String> AREAS = List.of("HABILITACION", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO");
    private static final Set<String> OBLIGATORIAS = Set.of("HABILITACION", "SOLDADURA", "PINTURA", "DESPACHO");
    private static final BigDecimal HORAS_SEMANA_DEFECTO = BigDecimal.valueOf(48);
    private final ConsultaJpa db;
    private final PlanProduccionServicio planes;

    @Autowired public SimulacionCapacidadServicio(ConsultaJpa db) { this.db = db; this.planes = null; }

    /** Compatibilidad de constructor; la simulación ya no depende de snapshots del PMP. */
    public SimulacionCapacidadServicio(PlanProduccionServicio ignorado) {
        this.db = null; this.planes = ignorado;
    }

    @Transactional(readOnly = true)
    public SimulacionVista simular(Long idPmp, SimulacionComando comando) {
        if (db == null) return simularLegadoParaPruebas(idPmp, comando);
        if (idPmp == null || db.escalar("SELECT COUNT(*) FROM orden_maestra_produccion WHERE id_pmp=?", Long.class, idPmp) == 0)
            throw new RecursoNoEncontradoException("No existe el PMP indicado.");
        BigDecimal horasSemana = comando == null || comando.horasSemana() == null
                ? HORAS_SEMANA_DEFECTO : comando.horasSemana();
        if (horasSemana.signum() <= 0) throw new IllegalArgumentException("Las horas semanales deben ser mayores a cero.");

        Map<String, Integer> personal = AREAS.stream().collect(java.util.stream.Collectors.toMap(
                a -> a, a -> 0, (a, b) -> a, LinkedHashMap::new));
        String areaPlaceholders = placeholders(AREAS.size());
        db.consultar("SELECT UPPER(area) area,COUNT(*) cantidad FROM trabajador WHERE activo=1 AND UPPER(area) IN ("
                        + areaPlaceholders + ") GROUP BY UPPER(area)",
                (r, n) -> {
                    personal.put(normalizar(r.getString("area")), r.getInt("cantidad"));
                    return 1;
                }, AREAS.toArray());
        if (comando != null && comando.capacidades() != null) {
            for (CapacidadEtapa c : comando.capacidades()) {
                String area = normalizar(c.etapa());
                if (!AREAS.contains(area) || c.trabajadoresDisponibles() == null || c.trabajadoresDisponibles() < 0)
                    throw new IllegalArgumentException("Área o cantidad de personal no válida.");
                personal.put(area, c.trabajadoresDisponibles());
            }
        }
        // Despacho tiene una dotación fija, no depende de la tabla de trabajadores.
        personal.put("DESPACHO", 1);

        Map<String, BigDecimal> pendientes = AREAS.stream().collect(java.util.stream.Collectors.toMap(a -> a, a -> BigDecimal.ZERO,
                (a,b) -> a, LinkedHashMap::new));
        List<ModeloPlan> modelos = db.consultar("SELECT op.id_op,om.id_modelo,p.id_producto,om.cantidad_programada,om.destino,om.fase_objetivo_stock " +
                        "FROM orden_produccion op JOIN orden_produccion_modelo om ON om.id_op=op.id_op " +
                        "JOIN producto_modelo m ON m.id_modelo=om.id_modelo JOIN producto p ON p.id_producto=m.id_producto " +
                        "WHERE op.id_pmp=? AND op.estado<>'CANCELADA' ORDER BY op.secuencia_pmp,om.id_op_modelo",
                (r,n) -> new ModeloPlan(r.getLong("id_op"), r.getLong("id_modelo"), r.getLong("id_producto"), r.getBigDecimal("cantidad_programada"),r.getString("destino"),r.getString("fase_objetivo_stock")), idPmp);
        if (modelos.isEmpty()) {
            return new SimulacionVista(idPmp, horasSemana, false, AREAS.stream()
                    .map(area -> new EtapaCapacidadVista(area, BigDecimal.ZERO.setScale(2), personal.get(area), BigDecimal.ZERO.setScale(2), 0))
                    .toList());
        }

        List<Long> modelIds = modelos.stream().map(ModeloPlan::idModelo).distinct().toList();
        List<Long> opIds = modelos.stream().map(ModeloPlan::idOp).distinct().toList();
        List<Long> productIds = modelos.stream().map(ModeloPlan::idProducto).distinct().toList();
        Map<Long, Set<String>> areasPorModelo = new HashMap<>();
        db.consultar("SELECT DISTINCT id_modelo,area FROM producto_detalle WHERE id_modelo IN (" + placeholders(modelIds.size()) + ") AND activo=1",
                (r, n) -> {
                    areasPorModelo.computeIfAbsent(r.getLong("id_modelo"), ignored -> new HashSet<>())
                            .add(normalizar(r.getString("area")));
                    return 1;
                }, modelIds.toArray());

        Map<Long, Map<String, BigDecimal>> horasPorProducto = new HashMap<>();
        db.consultar("SELECT id_producto,horas_hombre_habilitacion,horas_hombre_mecanizado,horas_hombre_soldadura,"
                        + "horas_hombre_pintura,horas_hombre_ensamblaje,horas_hombre_despacho FROM producto "
                        + "WHERE id_producto IN (" + placeholders(productIds.size()) + ") AND activo=1",
                (r, n) -> {
                    Map<String, BigDecimal> horas = new HashMap<>();
                    for (String area : AREAS) horas.put(area, Optional.ofNullable(r.getBigDecimal(columnaHoras(area))).orElse(BigDecimal.ZERO));
                    horasPorProducto.put(r.getLong("id_producto"), horas);
                    return 1;
                }, productIds.toArray());

        Map<CargaKey, Map<String, BigDecimal>> cargasProgramadas = new LinkedHashMap<>();
        for (ModeloPlan modelo : modelos) {
            String clase="STOCK".equals(modelo.destino())?"STOCK":"PENDIENTE_PEDIDO";
            Set<String> areasConBOM = areasPorModelo.getOrDefault(modelo.idModelo(), Set.of());
            Set<String> ruta = new HashSet<>(areasConBOM);
            ruta.addAll(OBLIGATORIAS);
            if("STOCK".equals(modelo.destino())) {
                int hasta=switch(modelo.fase()==null?"":modelo.fase()) { case "HABILITADO" -> AREAS.indexOf("HABILITACION"); case "PINTADO" -> AREAS.indexOf("PINTURA"); case "ENSAMBLADO" -> AREAS.indexOf(ruta.contains("ENSAMBLAJE")?"ENSAMBLAJE":"PINTURA"); default -> AREAS.size()-1; };
                for(int i=hasta+1;i<AREAS.size();i++) ruta.remove(AREAS.get(i));
            }
            for (String area : AREAS) {
                if (ruta.contains(area)) cargasProgramadas.computeIfAbsent(new CargaKey(modelo.idOp(),modelo.idModelo(),modelo.idProducto(),clase),k->new LinkedHashMap<>()).merge(area,modelo.cantidad(),BigDecimal::add);
            }
        }

        Map<AdvanceKey, BigDecimal> avancesRegistrados = new HashMap<>();
        db.consultar("SELECT id_op,id_modelo,clasificacion,area,COALESCE(SUM(cantidad),0) cantidad "
                        + "FROM registro_inv_produccion WHERE id_op IN (" + placeholders(opIds.size()) + ") "
                        + "AND id_modelo IN (" + placeholders(modelIds.size()) + ") AND tipo='AVANCE_AREA' "
                        + "GROUP BY id_op,id_modelo,clasificacion,area",
                (r, n) -> {
                    avancesRegistrados.put(new AdvanceKey(r.getLong("id_op"), r.getLong("id_modelo"),
                            r.getString("clasificacion"), normalizar(r.getString("area"))), r.getBigDecimal("cantidad"));
                    return 1;
                }, concat(opIds, modelIds));

        for(var carga:cargasProgramadas.entrySet()) {
            for(var areaCarga:carga.getValue().entrySet()) {
                String area=areaCarga.getKey();
                BigDecimal tiempo=horasPorProducto.getOrDefault(carga.getKey().idProducto(), Map.of()).getOrDefault(area, BigDecimal.ZERO);
                BigDecimal avanzado=avancesRegistrados.getOrDefault(new AdvanceKey(carga.getKey().idOp(),carga.getKey().idModelo(),carga.getKey().clase(),area),BigDecimal.ZERO);
                pendientes.merge(area,tiempo.multiply(areaCarga.getValue().subtract(avanzado).max(BigDecimal.ZERO)),BigDecimal::add);
            }
        }
        List<EtapaCapacidadVista> resultados = new ArrayList<>();
        boolean ajuste = false;
        for (String area : AREAS) {
            BigDecimal requerido = pendientes.get(area);
            int personas = personal.getOrDefault(area, 0);
            BigDecimal disponible = horasSemana.multiply(BigDecimal.valueOf(personas));
            BigDecimal extra = requerido.subtract(disponible).max(BigDecimal.ZERO);
            int adicionales = requerido.signum() == 0 ? 0 : Math.max(0,
                    requerido.divide(horasSemana, 0, RoundingMode.CEILING).intValue() - personas);
            ajuste |= extra.signum() > 0 || adicionales > 0;
            resultados.add(new EtapaCapacidadVista(area, redondear(requerido), personas, redondear(extra), adicionales));
        }
        return new SimulacionVista(idPmp, horasSemana, ajuste, List.copyOf(resultados));
    }

    private SimulacionVista simularLegadoParaPruebas(Long idPmp, SimulacionComando comando) {
        if (comando == null || comando.horasSemana() == null || comando.horasSemana().signum() <= 0)
            throw new IllegalArgumentException("Las horas semanales deben ser mayores a cero.");
        Map<String, Integer> personal = new HashMap<>();
        for (CapacidadEtapa capacidad : Optional.ofNullable(comando.capacidades()).orElse(List.of()))
            personal.put(normalizar(capacidad.etapa()), capacidad.trabajadoresDisponibles());
        var plan = planes.obtener(idPmp);
        Map<String, BigDecimal> totales = new HashMap<>();
        for (var orden : plan.ordenes()) {
            Map<String, BigDecimal> avanzados = new HashMap<>();
            for (var a : orden.avancesPorLote()) avanzados.merge(normalizar(a.etapa()), a.cantidadProcesada(), BigDecimal::add);
            Map<String, BigDecimal> tiempos = planes.tiemposActualesProducto(orden.idProducto());
            for (String area : AREAS) totales.merge(area, Optional.ofNullable(tiempos.get(area)).orElse(BigDecimal.ZERO)
                    .multiply(orden.cantidadProgramada().subtract(avanzados.getOrDefault(area, BigDecimal.ZERO)).max(BigDecimal.ZERO)), BigDecimal::add);
        }
        List<EtapaCapacidadVista> rows = new ArrayList<>(); boolean requiere = false;
        for (String area : AREAS) {
            int n = personal.getOrDefault(area, 0); BigDecimal hh = totales.getOrDefault(area, BigDecimal.ZERO);
            BigDecimal extra = hh.subtract(comando.horasSemana().multiply(BigDecimal.valueOf(n))).max(BigDecimal.ZERO);
            int adicionales = hh.signum() == 0 ? 0 : Math.max(0, hh.divide(comando.horasSemana(), 0, RoundingMode.CEILING).intValue() - n);
            requiere |= extra.signum() > 0 || adicionales > 0;
            rows.add(new EtapaCapacidadVista(area, redondear(hh), n, redondear(extra), adicionales));
        }
        return new SimulacionVista(idPmp, comando.horasSemana(), requiere, rows);
    }

    static SimulacionVista calcular(Long idPmp, Map<String, BigDecimal> cargas,
                                    Map<String, CapacidadEtapa> capacidades, BigDecimal horasSemana) {
        List<String> etiquetasLegadas = List.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO");
        List<EtapaCapacidadVista> filas = new ArrayList<>();
        boolean requiere = false;
        for (String area : etiquetasLegadas) {
            BigDecimal requerido = Optional.ofNullable(cargas.get(area)).orElse(BigDecimal.ZERO);
            CapacidadEtapa c = capacidades.get(area);
            int personas = c == null || c.trabajadoresDisponibles() == null ? 0 : c.trabajadoresDisponibles();
            BigDecimal extra = requerido.subtract(horasSemana.multiply(BigDecimal.valueOf(personas))).max(BigDecimal.ZERO);
            int adicionales = requerido.signum() == 0 ? 0 : Math.max(0, requerido.divide(horasSemana, 0, RoundingMode.CEILING).intValue() - personas);
            requiere |= extra.signum() > 0 || adicionales > 0;
            filas.add(new EtapaCapacidadVista(area, redondear(requerido), personas, redondear(extra), adicionales));
        }
        return new SimulacionVista(idPmp, horasSemana, requiere, List.copyOf(filas));
    }

    private static String normalizar(String valor) { return valor == null ? "" : valor.trim().toUpperCase(Locale.ROOT); }
    private static String placeholders(int cantidad) {
        if (cantidad < 1) throw new IllegalArgumentException("Se requiere al menos un parámetro SQL.");
        return String.join(",", Collections.nCopies(cantidad, "?"));
    }
    private static Object[] concat(List<Long> primero, List<Long> segundo) {
        List<Object> parametros = new ArrayList<>(primero.size() + segundo.size());
        parametros.addAll(primero);
        parametros.addAll(segundo);
        return parametros.toArray();
    }
    private static String columnaHoras(String area) {
        return switch (area) {
            case "HABILITACION" -> "horas_hombre_habilitacion";
            case "MECANIZADO" -> "horas_hombre_mecanizado";
            case "SOLDADURA" -> "horas_hombre_soldadura";
            case "PINTURA" -> "horas_hombre_pintura";
            case "ENSAMBLAJE" -> "horas_hombre_ensamblaje";
            case "DESPACHO" -> "horas_hombre_despacho";
            default -> throw new IllegalArgumentException("Área no reconocida.");
        };
    }
    private static BigDecimal redondear(BigDecimal valor) { return valor.setScale(2, RoundingMode.HALF_UP); }
    private record ModeloPlan(Long idOp, Long idModelo, Long idProducto, BigDecimal cantidad,String destino,String fase) { }
    private record CargaKey(Long idOp,Long idModelo,Long idProducto,String clase) { }
    private record AdvanceKey(Long idOp,Long idModelo,String clase,String area) { }
    public record CapacidadEtapa(String etapa, Integer trabajadoresDisponibles, BigDecimal horasSemana) { }
    public record SimulacionComando(BigDecimal horasSemana, List<CapacidadEtapa> capacidades) { }
    public record EtapaCapacidadVista(String etapa, BigDecimal horasHombreEstimadas, Integer trabajadoresDisponibles,
                                      BigDecimal horasExtraTotales, Integer trabajadoresAdicionales) { }
    public record SimulacionVista(Long idOrdenMaestra, BigDecimal horasSemana,
                                  boolean requiereHorasExtraOPersonalAdicional,
                                  List<EtapaCapacidadVista> etapas) { }
}
