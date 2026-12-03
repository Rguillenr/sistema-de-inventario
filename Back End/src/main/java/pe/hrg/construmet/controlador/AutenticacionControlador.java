package pe.hrg.construmet.controlador;

import pe.hrg.construmet.dto.AutenticacionBootstrapRequest;
import pe.hrg.construmet.dto.AutenticacionLoginRequest;
import pe.hrg.construmet.dto.AutenticacionSesionRespuesta;
import pe.hrg.construmet.servicio.AutenticacionServicio;
import pe.hrg.construmet.configuracion.SesionAplicacion;
import pe.hrg.construmet.servicio.UsuarioAdministracionServicio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.security.SecureRandom;
import java.util.Base64;

@RestController
@RequestMapping("/api/auth")
public class AutenticacionControlador {
    private final AutenticacionServicio servicio;
    private final UsuarioAdministracionServicio usuarios;
    private final String bootstrapToken;
    private final SecureRandom random = new SecureRandom();

    public AutenticacionControlador(AutenticacionServicio servicio, UsuarioAdministracionServicio usuarios,
                                    @Value("${hrg.bootstrap-token:}") String bootstrapToken) {
        this.servicio = servicio;
        this.usuarios = usuarios;
        this.bootstrapToken = bootstrapToken;
    }

    @PostMapping("/login")
    public AutenticacionSesionRespuesta iniciarSesion(@Valid @RequestBody AutenticacionLoginRequest request, HttpServletRequest httpRequest) {
        var user = servicio.iniciarSesion(new AutenticacionServicio.Credenciales(request.nombreUsuario(), request.password()));
        HttpSession anterior = httpRequest.getSession(false);
        if (anterior != null) anterior.invalidate();
        HttpSession session = httpRequest.getSession(true);
        String csrf = nuevoToken();
        session.setAttribute(SesionAplicacion.PRINCIPAL, new SesionAplicacion.Principal(user.idUsuario(),
                user.nombreUsuario(), user.rol(), user.idTrabajador(), user.trabajador(), user.debeCambiarPassword()));
        session.setAttribute(SesionAplicacion.CSRF, csrf);
        return new AutenticacionSesionRespuesta(user, csrf);
    }

    @GetMapping("/session")
    public AutenticacionSesionRespuesta sesion(HttpServletRequest request) {
        var principal = (SesionAplicacion.Principal) request.getSession(false).getAttribute(SesionAplicacion.PRINCIPAL);
        var user = new AutenticacionServicio.SesionVista(principal.idUsuario(), principal.nombreUsuario(), principal.rol(),
                principal.idTrabajador(), principal.trabajador(), principal.debeCambiarPassword());
        return new AutenticacionSesionRespuesta(user, (String) request.getSession(false).getAttribute(SesionAplicacion.CSRF));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cerrarSesion(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    @PostMapping("/bootstrap")
    @ResponseStatus(HttpStatus.CREATED)
    public AutenticacionServicio.SesionVista configurarAdministradorInicial(
            @RequestHeader(value = "X-HRG-BOOTSTRAP-TOKEN", required = false) String provided,
            @Valid @RequestBody AutenticacionBootstrapRequest request) {
        if (bootstrapToken.isBlank() || provided == null || !java.security.MessageDigest.isEqual(
                bootstrapToken.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                provided.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Configuración inicial no autorizada.");
        var user = usuarios.crearAdministradorInicial(new UsuarioAdministracionServicio.CrearUsuario(
                request.idTrabajador(), request.nombreUsuario(), request.password(), "ADMIN", true));
        return new AutenticacionServicio.SesionVista(user.id(), user.nombreUsuario(), user.rol(), user.idTrabajador(),
                user.trabajador(), user.debeCambiarPassword());
    }

    private String nuevoToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
