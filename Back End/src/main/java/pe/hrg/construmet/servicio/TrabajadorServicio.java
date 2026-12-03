package pe.hrg.construmet.servicio;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.entidad.TrabajadorEntidad;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Casos de uso del padrón de trabajadores; la persistencia se delega al repositorio JPA tipado. */
@Service
@Transactional(readOnly = true)
public class TrabajadorServicio {
    private final TrabajadorJpaRepositorio trabajadores;

    public TrabajadorServicio(TrabajadorJpaRepositorio trabajadores) {
        this.trabajadores = trabajadores;
    }

    public List<TrabajadorVista> listar(String buscar, Boolean activo) {
        String filtro = buscar == null || buscar.isBlank() ? null : buscar.trim();
        return trabajadores.buscar(filtro, activo).stream().map(this::vista).toList();
    }

    public TrabajadorVista obtener(Long id) {
        return trabajadores.findById(id).map(this::vista)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el trabajador indicado."));
    }

    @Transactional
    public TrabajadorVista crear(TrabajadorComando c) {
        validar(c);
        String codigo = c.codigo().trim().toUpperCase(Locale.ROOT);
        String dni = limpiar(c.dni());
        if (trabajadores.existsByCodigo(codigo))
            throw new ConflictoNegocioException("Ya existe ese código de trabajador.");
        if (dni != null && trabajadores.existsByDni(dni))
            throw new ConflictoNegocioException("Ya existe ese DNI.");

        TrabajadorEntidad entidad = TrabajadorEntidad.crear(codigo, dni, c.nombres().trim(), c.apellidos().trim(),
                null, area(c.area()), estado(c.estadoLaboral()), limpiar(c.correo()), limpiar(c.telefono()), c.fechaIngreso());
        return vista(trabajadores.save(entidad));
    }

    @Transactional
    public TrabajadorVista actualizar(Long id, TrabajadorComando c) {
        validar(c);
        TrabajadorEntidad entidad = trabajadores.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el trabajador indicado."));
        String codigo = c.codigo().trim().toUpperCase(Locale.ROOT);
        String dni = limpiar(c.dni());
        if (trabajadores.existsByCodigoAndIdNot(codigo, id))
            throw new ConflictoNegocioException("Ese código ya pertenece a otro trabajador.");
        if (dni != null && trabajadores.existsByDniAndIdNot(dni, id))
            throw new ConflictoNegocioException("Ese DNI ya pertenece a otro trabajador.");

        entidad.actualizar(codigo, dni, c.nombres().trim(), c.apellidos().trim(), null, area(c.area()),
                estado(c.estadoLaboral()), limpiar(c.correo()), limpiar(c.telefono()), c.fechaIngreso());
        return vista(trabajadores.save(entidad));
    }

    @Transactional
    public void desactivar(Long id) {
        TrabajadorEntidad entidad = trabajadores.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el trabajador indicado."));
        entidad.desactivar();
        trabajadores.save(entidad);
    }

    private TrabajadorVista vista(TrabajadorEntidad t) {
        return new TrabajadorVista(t.getId(), t.getCodigo(), t.getDni(), t.getNombres(), t.getApellidos(),
                t.getCargo(), t.getArea(), t.getEstadoLaboral(), t.getCorreo(), t.getTelefono(),
                t.getFechaIngreso(), t.isActivo(), t.getVersion());
    }

    private static void validar(TrabajadorComando c) {
        if (c == null || vacio(c.codigo()) || vacio(c.nombres()) || vacio(c.apellidos()) || vacio(c.area()))
            throw new IllegalArgumentException("Código, nombres, apellidos y área son obligatorios.");
        if (c.codigo().trim().length() > 30 || c.nombres().trim().length() > 120 || c.apellidos().trim().length() > 120)
            throw new IllegalArgumentException("Revisa las longitudes de los campos.");
        if (c.dni() != null && c.dni().length() > 20)
            throw new IllegalArgumentException("El DNI no puede superar 20 caracteres.");
        area(c.area());
        estado(c.estadoLaboral());
    }

    private static boolean vacio(String x) { return x == null || x.isBlank(); }

    private static String area(String x) {
        String a = x.trim().toUpperCase(Locale.ROOT);
        if (!List.of("HABILITACION", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO", "ADMINISTRACION").contains(a))
            throw new IllegalArgumentException("Área no válida.");
        return a;
    }

    private static String estado(String x) {
        String e = x == null || x.isBlank() ? "ACTIVO" : x.trim().toUpperCase(Locale.ROOT);
        if (!List.of("ACTIVO", "INACTIVO", "LICENCIA", "SUSPENDIDO").contains(e))
            throw new IllegalArgumentException("Estado laboral no válido.");
        return e;
    }

    private static String limpiar(String x) { return x == null || x.isBlank() ? null : x.trim(); }

    public record TrabajadorComando(String codigo, String dni, String nombres, String apellidos, String cargo,
                                    String area, String estadoLaboral, String correo, String telefono,
                                    LocalDate fechaIngreso) { }

    public record TrabajadorVista(Long id, String codigo, String dni, String nombres, String apellidos, String cargo,
                                  String area, String estadoLaboral, String correo, String telefono,
                                  LocalDate fechaIngreso, boolean activo, long version) { }
}
