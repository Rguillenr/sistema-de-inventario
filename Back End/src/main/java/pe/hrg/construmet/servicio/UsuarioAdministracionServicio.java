package pe.hrg.construmet.servicio;
import java.time.LocalDateTime;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.entidad.TrabajadorEntidad;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;
import pe.hrg.construmet.entidad.UsuarioEntidad;
import pe.hrg.construmet.repositorio.UsuarioJpaRepositorio;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * Operaciones administrativas de cuentas; nunca expone el hash ni la clave.
 */
@Service
public class UsuarioAdministracionServicio {
    private final UsuarioJpaRepositorio usuarios;
    private final TrabajadorJpaRepositorio trabajadores;
    private final PasswordEncoder codificador;

    public UsuarioAdministracionServicio(UsuarioJpaRepositorio usuarios,
                                         TrabajadorJpaRepositorio trabajadores, PasswordEncoder codificador) {
        this.usuarios = usuarios;
        this.trabajadores = trabajadores;
        this.codificador = codificador;
    }

    private static void validarCredenciales(String nombre, String password, String rol, boolean alta) {
        validarNombreRol(nombre, rol);
        if (alta) validarPassword(password);
    }

    private static void validarNombreRol(String nombre, String rol) {
        if (nombre == null || nombre.isBlank())
            throw new IllegalArgumentException("El nombre de usuario es obligatorio.");
        if (nombre.trim().length() > 60)
            throw new IllegalArgumentException("El nombre de usuario no puede superar 60 caracteres.");
        if (rol == null || rol.isBlank()) throw new IllegalArgumentException("El rol es obligatorio.");
        String normal = rol.trim().toUpperCase(Locale.ROOT);
        if (normal.length() > 30 || !normal.matches("[A-Z0-9_]+"))
            throw new IllegalArgumentException("El rol debe tener hasta 30 letras, números o guiones bajos.");
    }

    private static void validarPassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 200)
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 200 caracteres.");
    }

    private static String normalizarUsuario(String s) {
        return s.trim();
    }

    private static String normalizarRol(String s) {
        return s.trim().toUpperCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<UsuarioVista> listar() {
        return usuarios.findAllByOrderByNombreUsuarioAsc().stream().map(this::vista).toList();
    }

    @Transactional(readOnly = true)
    public UsuarioVista obtener(Long id) {
        return vista(encontrar(id));
    }

    @Transactional
    public UsuarioVista crear(CrearUsuario c) {
        validarCredenciales(c == null ? null : c.nombreUsuario(), c == null ? null : c.password(), c == null ? null : c.rol(), true);
        String nombre = normalizarUsuario(c.nombreUsuario());
        if (usuarios.existsByNombreUsuarioIgnoreCase(nombre))
            throw new ConflictoNegocioException("Ese nombre de usuario ya existe.");
        TrabajadorEntidad trabajador = resolverTrabajador(c.idTrabajador());
        if (trabajador != null && usuarios.existsByTrabajador_Id(trabajador.getId()))
            throw new ConflictoNegocioException("Ese trabajador ya tiene una cuenta de usuario.");
        var nuevo = UsuarioEntidad.crear(trabajador, nombre, codificador.encode(c.password()), normalizarRol(c.rol()), c.debeCambiarPassword());
        return vista(usuarios.save(nuevo));
    }

    @Transactional
    public UsuarioVista crearAdministradorInicial(CrearUsuario c) {
        if (usuarios.countByActivoTrue() != 0)
            throw new ConflictoNegocioException("La cuenta inicial ya fue configurada.");
        if (c == null || !"ADMIN".equals(normalizarRol(c.rol())))
            throw new IllegalArgumentException("La primera cuenta debe tener el rol ADMIN.");
        return crear(new CrearUsuario(c.idTrabajador(), c.nombreUsuario(), c.password(), "ADMIN", true));
    }

    @Transactional
    public UsuarioVista actualizar(Long id, ActualizarUsuario c) {
        if (c == null) throw new IllegalArgumentException("Los datos de la cuenta son obligatorios.");
        validarNombreRol(c.nombreUsuario(), c.rol());
        var actual = encontrar(id);
        String nombre = normalizarUsuario(c.nombreUsuario());
        if (usuarios.existsByNombreUsuarioIgnoreCaseAndIdNot(nombre, id))
            throw new ConflictoNegocioException("Ese nombre de usuario ya existe.");
        TrabajadorEntidad trabajador = resolverTrabajador(c.idTrabajador());
        if (trabajador != null && usuarios.existsByTrabajador_IdAndIdNot(trabajador.getId(), id))
            throw new ConflictoNegocioException("Ese trabajador ya tiene otra cuenta.");
        actual.actualizarPerfil(trabajador, nombre, normalizarRol(c.rol()), c.activo(), c.debeCambiarPassword());
        return vista(actual);
    }

    @Transactional
    public void cambiarPassword(Long id, CambioPassword c) {
        if (c == null) throw new IllegalArgumentException("La nueva contraseña es obligatoria.");
        validarPassword(c.password());
        encontrar(id).cambiarPassword(codificador.encode(c.password()), c.debeCambiarPassword());
    }

    @Transactional
    public void desactivar(Long id) {
        encontrar(id).desactivar();
    }

    private UsuarioEntidad encontrar(Long id) {
        if (id == null || id < 1) throw new IllegalArgumentException("El id de usuario debe ser positivo.");
        return usuarios.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario " + id + "."));
    }

    private TrabajadorEntidad resolverTrabajador(Long id) {
        if (id == null) return null;
        return trabajadores.findById(id).filter(TrabajadorEntidad::isActivo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un trabajador activo con ese id."));
    }

    private UsuarioVista vista(UsuarioEntidad u) {
        var t = u.getTrabajador();
        return new UsuarioVista(u.getId(), u.getNombreUsuario(), u.getRol(), t == null ? null : t.getId(),
                t == null ? null : t.getCodigo(), t == null ? null : (t.getNombres() + " " + t.getApellidos()).trim(),
                u.isActivo(), u.isDebeCambiarPassword(), u.getUltimoAcceso());
    }

    public record CrearUsuario(Long idTrabajador, String nombreUsuario, String password, String rol,
                               boolean debeCambiarPassword) {
    }

    public record ActualizarUsuario(Long idTrabajador, String nombreUsuario, String rol, boolean activo,
                                    boolean debeCambiarPassword) {
    }

    public record CambioPassword(String password, boolean debeCambiarPassword) {
    }

    public record UsuarioVista(Long id, String nombreUsuario, String rol, Long idTrabajador, String codigoTrabajador,
                               String trabajador, boolean activo, boolean debeCambiarPassword,
                               java.time.LocalDateTime ultimoAcceso) {
    }
}
