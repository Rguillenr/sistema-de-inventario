package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;

import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class PersonalProduccionServicio {
    private static final Set<String> ETAPAS = Set.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO");
    private static final Set<String> TIPOS_HORAS = Set.of("ORDINARIAS", "EXTRAORDINARIAS");
    private static final Set<String> ESTADOS = Set.of("PLANIFICADA", "EN_PROCESO", "COMPLETADA", "CANCELADA");
    private final ConsultaJpa persistencia;
    private final TrabajadorJpaRepositorio trabajadores;

    public PersonalProduccionServicio(ConsultaJpa persistencia, TrabajadorJpaRepositorio trabajadores) {
        this.persistencia = persistencia;
        this.trabajadores = trabajadores;
    }

    static void validar(AsignacionComando c) {
        if (c == null) throw new IllegalArgumentException("La asignaciÃ³n del trabajador es obligatoria.");
        if (c.idTrabajador() == null || c.fechaTurno() == null)
            throw new IllegalArgumentException("Trabajador y fecha del turno son obligatorios.");
        String etapa = normalizar(c.etapa());
        if (!ETAPAS.contains(etapa)) throw new IllegalArgumentException("La etapa de producciÃ³n no es vÃ¡lida.");
        if (c.horasPlanificadas() == null || c.horasPlanificadas().signum() <= 0)
            throw new IllegalArgumentException("Las horas planificadas deben ser mayores que cero.");
        String tipo = valorO(c.tipoHoras(), "ORDINARIAS");
        if (!TIPOS_HORAS.contains(tipo))
            throw new IllegalArgumentException("Tipo de horas debe ser ORDINARIAS o EXTRAORDINARIAS.");
        if (c.area() != null && c.area().length() > 80)
            throw new IllegalArgumentException("El Ã¡rea no puede superar 80 caracteres.");
    }

    private static String normalizar(String s) {
        return s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
    }

    private static String valorO(String s, String def) {
        String x = normalizar(s);
        return x.isBlank() ? def : x;
    }

    private static String limpiar(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Transactional(readOnly = true)
    public List<AsignacionVista> listar(Long idOrden) {
        validarOrden(idOrden);
        return persistencia.consultar(consultaBase() + " WHERE a.id_orden=? ORDER BY a.fecha_turno,a.etapa,t.apellidos,t.nombres", this::mapear, idOrden);
    }

    @Transactional
    public AsignacionVista asignar(Long idOrden, AsignacionComando c) {
        validar(c);
        validarOrden(idOrden);
        var trabajador = trabajadores.findById(c.idTrabajador()).filter(t -> t.isActivo()).orElseThrow(() -> new RecursoNoEncontradoException("No existe trabajador activo con id " + c.idTrabajador() + "."));
        if (c.idLote() != null && !existe("SELECT COUNT(*) FROM lote_produccion WHERE id_lote=? AND id_orden=?", c.idLote(), idOrden))
            throw new ConflictoNegocioException("El lote no pertenece a la orden de producciÃ³n indicada.");
        String etapa = normalizar(c.etapa());
        String tipo = valorO(c.tipoHoras(), "ORDINARIAS");
        String sqlDuplicado = "SELECT COUNT(*) FROM asignacion_produccion WHERE id_orden=? AND id_trabajador=? AND etapa=? AND fecha_turno=? AND " + (c.idLote() == null ? "id_lote IS NULL" : "id_lote=?") + " AND estado<>'CANCELADA'";
        Object[] params = c.idLote() == null ? new Object[]{idOrden, c.idTrabajador(), etapa, c.fechaTurno()} : new Object[]{idOrden, c.idTrabajador(), etapa, c.fechaTurno(), c.idLote()};
        if (existe(sqlDuplicado, params))
            throw new ConflictoNegocioException("El trabajador ya estÃ¡ asignado a esa OP/lote, etapa y turno.");
        String area = limpiar(c.area());
        long id = persistencia.insertar("INSERT INTO asignacion_produccion(id_orden,id_lote,id_trabajador,etapa,area,fecha_turno,horas_planificadas,tipo_horas,estado) VALUES(?,?,?,?,?,?,?,?,'PLANIFICADA')", idOrden, c.idLote(), c.idTrabajador(), etapa, area, c.fechaTurno(), c.horasPlanificadas(), tipo);
        actualizarCantidadTrabajadores(idOrden, etapa);
        return new AsignacionVista(id, idOrden, c.idLote(), trabajador.getId(), trabajador.getCodigo(), trabajador.getNombres(), trabajador.getApellidos(), etapa, area, c.fechaTurno(), c.horasPlanificadas(), null, tipo, "PLANIFICADA");
    }

    @Transactional
    public AsignacionVista actualizar(Long idOrden, Long idAsignacion, ActualizacionComando c) {
        if (c == null) throw new IllegalArgumentException("Los datos de la asignaciÃ³n son obligatorios.");
        if (c.horasReales() != null && c.horasReales().signum() < 0)
            throw new IllegalArgumentException("Las horas reales no pueden ser negativas.");
        String estado = c.estado() == null ? null : normalizar(c.estado());
        if (estado != null && !ESTADOS.contains(estado))
            throw new IllegalArgumentException("Estado de asignaciÃ³n no vÃ¡lido.");
        validarOrden(idOrden);
        var actual = persistencia.consultarUno(consultaBase() + " WHERE a.id_orden=? AND a.id_asignacion_produccion=? FOR UPDATE", this::mapear, idOrden, idAsignacion);
        if (actual == null) throw new RecursoNoEncontradoException("No existe esa asignaciÃ³n para la OP indicada.");
        persistencia.ejecutar("UPDATE asignacion_produccion SET horas_reales=COALESCE(?,horas_reales),estado=COALESCE(?,estado) WHERE id_asignacion_produccion=? AND id_orden=?", c.horasReales(), estado, idAsignacion, idOrden);
        return persistencia.consultarUno(consultaBase() + " WHERE a.id_asignacion_produccion=?", this::mapear, idAsignacion);
    }

    @Transactional
    public void cancelar(Long idOrden, Long idAsignacion) {
        validarOrden(idOrden);
        var actual = persistencia.consultarUno("SELECT etapa FROM asignacion_produccion WHERE id_orden=? AND id_asignacion_produccion=? FOR UPDATE", (r, n) -> r.getString("etapa"), idOrden, idAsignacion);
        if (actual == null) throw new RecursoNoEncontradoException("No existe esa asignaciÃ³n para la OP indicada.");
        persistencia.ejecutar("UPDATE asignacion_produccion SET estado='CANCELADA' WHERE id_asignacion_produccion=?", idAsignacion);
        actualizarCantidadTrabajadores(idOrden, actual);
    }

    private String consultaBase() {
        return "SELECT a.id_asignacion_produccion,a.id_orden,a.id_lote,a.id_trabajador,t.codigo,t.nombres,t.apellidos,a.etapa,a.area,a.fecha_turno,a.horas_planificadas,a.horas_reales,a.tipo_horas,a.estado FROM asignacion_produccion a JOIN trabajador t ON t.id_trabajador=a.id_trabajador";
    }

    private AsignacionVista mapear(ConsultaJpa.FilaJpa r, int n) {
        return new AsignacionVista(r.getLong("id_asignacion_produccion"), r.getLong("id_orden"), r.getObject("id_lote", Long.class), r.getLong("id_trabajador"), r.getString("codigo"), r.getString("nombres"), r.getString("apellidos"), r.getString("etapa"), r.getString("area"), r.getDate("fecha_turno"), r.getBigDecimal("horas_planificadas"), r.getObject("horas_reales", BigDecimal.class), r.getString("tipo_horas"), r.getString("estado"));
    }

    private void validarOrden(Long id) {
        if (id == null || !existe("SELECT COUNT(*) FROM orden_produccion WHERE id_orden=? AND activo=TRUE", id))
            throw new RecursoNoEncontradoException("No existe una orden de producciÃ³n activa con id " + id + ".");
    }

    private boolean existe(String sql, Object... args) {
        Long cantidad = persistencia.escalar(sql, Long.class, args);
        return cantidad != null && cantidad > 0;
    }

    private void actualizarCantidadTrabajadores(Long idOrden, String etapa) {
        Long cantidad = persistencia.escalar("SELECT COUNT(DISTINCT id_trabajador) FROM asignacion_produccion WHERE id_orden=? AND etapa=? AND estado<>'CANCELADA'", Long.class, idOrden, etapa);
        persistencia.ejecutar("UPDATE orden_produccion_tiempo_plan SET trabajadores_planeados=? WHERE id_orden=? AND etapa=?", cantidad == null ? 0 : cantidad.intValue(), idOrden, etapa);
    }

    public record AsignacionComando(Long idTrabajador, Long idLote, String etapa, String area, LocalDate fechaTurno,
                                    BigDecimal horasPlanificadas, String tipoHoras) {
    }

    public record ActualizacionComando(BigDecimal horasReales, String estado) {
    }

    public record AsignacionVista(Long id, Long idOrden, Long idLote, Long idTrabajador, String codigoTrabajador,
                                  String nombres, String apellidos, String etapa, String area, LocalDate fechaTurno,
                                  BigDecimal horasPlanificadas, BigDecimal horasReales, String tipoHoras,
                                  String estado) {
    }
}
