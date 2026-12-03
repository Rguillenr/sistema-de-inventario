package pe.hrg.construmet.servicio;
import pe.hrg.construmet.entidad.UsuarioEntidad;
import pe.hrg.construmet.repositorio.UsuarioJpaRepositorio;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
public class AutenticacionServicio {
    private static final ZoneId ZONA = ZoneId.of("America/Lima");
    private final UsuarioJpaRepositorio usuarios;
    private final PasswordEncoder codificador;

    public AutenticacionServicio(UsuarioJpaRepositorio usuarios, PasswordEncoder codificador) {
        this.usuarios = usuarios;
        this.codificador = codificador;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public SesionVista iniciarSesion(Credenciales credenciales) {
        if (credenciales == null || credenciales.nombreUsuario() == null || credenciales.nombreUsuario().isBlank() || credenciales.password() == null || credenciales.password().isEmpty())
            throw new IllegalArgumentException("Usuario y contraseña son obligatorios.");
        UsuarioEntidad usuario = usuarios.findByNombreUsuarioIgnoreCase(credenciales.nombreUsuario().trim()).orElseThrow(this::credencialesInvalidas);
        LocalDateTime ahora = LocalDateTime.now(ZONA);
        if (!usuario.isActivo()) throw credencialesInvalidas();
        if (usuario.estaBloqueado(ahora))
            throw new ResponseStatusException(HttpStatus.LOCKED,
                    "La cuenta está bloqueada temporalmente. Espera 15 minutos o solicita al administrador restablecer la contraseña.");
        boolean correcta;
        try {
            correcta = codificador.matches(credenciales.password(), usuario.getPasswordHash());
        } catch (IllegalArgumentException invalido) {
            correcta = false;
        }
        if (!correcta) {
            usuario.accesoFallido(ahora);
            throw credencialesInvalidas();
        }
        var trabajador = usuario.getTrabajador();
        if (trabajador != null && !trabajador.isActivo()) throw credencialesInvalidas();
        usuario.accesoCorrecto(ahora);
        return new SesionVista(usuario.getId(), usuario.getNombreUsuario(), usuario.getRol(), trabajador == null ? null : trabajador.getId(), trabajador == null ? null : (trabajador.getNombres() + " " + trabajador.getApellidos()).trim(), usuario.isDebeCambiarPassword());
    }

    private ResponseStatusException credencialesInvalidas() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario o contraseña incorrectos.");
    }

    public record Credenciales(String nombreUsuario, String password) {
    }

    public record SesionVista(Long idUsuario, String nombreUsuario, String rol, Long idTrabajador, String trabajador,
                              boolean debeCambiarPassword) {
    }
}
