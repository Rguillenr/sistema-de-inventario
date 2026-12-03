package pe.hrg.construmet.servicio;
import pe.hrg.construmet.entidad.UsuarioEntidad;
import pe.hrg.construmet.repositorio.UsuarioJpaRepositorio;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AutenticacionServicioTest {
    private final UsuarioJpaRepositorio usuarios = mock(UsuarioJpaRepositorio.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final AutenticacionServicio servicio = new AutenticacionServicio(usuarios, encoder);

    @Test
    void rechazaEntradaIncompletaSinConsultarLaBase() {
        assertThrows(IllegalArgumentException.class, () -> servicio.iniciarSesion(new AutenticacionServicio.Credenciales(" ", "secreto")));
        verifyNoInteractions(usuarios, encoder);
    }

    @Test
    void devuelveSesionSinExponerElHashAlValidarPassword() {
        UsuarioEntidad usuario = mock(UsuarioEntidad.class);
        when(usuarios.findByNombreUsuarioIgnoreCase("jamir")).thenReturn(Optional.of(usuario));
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.estaBloqueado(any())).thenReturn(false);
        when(usuario.getPasswordHash()).thenReturn("$2a$hash");
        when(usuario.getId()).thenReturn(7L);
        when(usuario.getNombreUsuario()).thenReturn("jamir");
        when(usuario.getRol()).thenReturn("ADMIN");
        when(usuario.isDebeCambiarPassword()).thenReturn(false);
        when(encoder.matches("clave", "$2a$hash")).thenReturn(true);
        var respuesta = servicio.iniciarSesion(new AutenticacionServicio.Credenciales(" jamir ", "clave"));
        assertEquals(7L, respuesta.idUsuario());
        assertEquals("ADMIN", respuesta.rol());
        assertNull(respuesta.idTrabajador());
        verify(usuario).accesoCorrecto(any());
    }

    @Test
    void respuestaDePasswordIncorrectaNoRevelaElUsuario() {
        UsuarioEntidad usuario = mock(UsuarioEntidad.class);
        when(usuarios.findByNombreUsuarioIgnoreCase("jamir")).thenReturn(Optional.of(usuario));
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.estaBloqueado(any())).thenReturn(false);
        when(usuario.getPasswordHash()).thenReturn("hash");
        when(encoder.matches("mal", "hash")).thenReturn(false);
        var error = assertThrows(ResponseStatusException.class, () -> servicio.iniciarSesion(new AutenticacionServicio.Credenciales("jamir", "mal")));
        assertEquals(401, error.getStatusCode().value());
        verify(usuario).accesoFallido(any());
    }

    @Test
    void informaBloqueoTemporalAntesDeComprobarPassword() {
        UsuarioEntidad usuario = mock(UsuarioEntidad.class);
        when(usuarios.findByNombreUsuarioIgnoreCase("jamir")).thenReturn(Optional.of(usuario));
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.estaBloqueado(any())).thenReturn(true);

        var error = assertThrows(ResponseStatusException.class, () ->
                servicio.iniciarSesion(new AutenticacionServicio.Credenciales("jamir", "clave")));

        assertEquals(423, error.getStatusCode().value());
        verifyNoInteractions(encoder);
    }
}
