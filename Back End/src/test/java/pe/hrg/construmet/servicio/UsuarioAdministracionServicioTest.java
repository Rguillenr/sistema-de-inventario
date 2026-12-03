package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;
import pe.hrg.construmet.entidad.UsuarioEntidad;
import pe.hrg.construmet.repositorio.UsuarioJpaRepositorio;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UsuarioAdministracionServicioTest {
    private final UsuarioJpaRepositorio usuarios = mock(UsuarioJpaRepositorio.class);
    private final TrabajadorJpaRepositorio trabajadores = mock(TrabajadorJpaRepositorio.class);
    private final PasswordEncoder codificador = mock(PasswordEncoder.class);
    private final UsuarioAdministracionServicio servicio = new UsuarioAdministracionServicio(usuarios, trabajadores, codificador);

    @Test
    void crearGuardaLaClaveCodificadaYDevuelveVistaSinHash() {
        when(usuarios.existsByNombreUsuarioIgnoreCase("admin.demo")).thenReturn(false);
        when(codificador.encode("ClaveDemo123")).thenReturn("{bcrypt}hash-no-visible");
        when(usuarios.save(any(UsuarioEntidad.class))).thenAnswer(inv -> inv.getArgument(0));

        var vista = servicio.crear(new UsuarioAdministracionServicio.CrearUsuario(null, " admin.demo ", "ClaveDemo123", "administrador", true));

        assertEquals("admin.demo", vista.nombreUsuario());
        assertEquals("ADMINISTRADOR", vista.rol());
        assertTrue(vista.debeCambiarPassword());
        assertFalse(vista.toString().contains("hash-no-visible"));
        verify(codificador).encode("ClaveDemo123");
        verify(usuarios).save(any(UsuarioEntidad.class));
    }

    @Test
    void rechazaNombreDuplicadoAntesDeCodificarClave() {
        when(usuarios.existsByNombreUsuarioIgnoreCase("admin.demo")).thenReturn(true);

        assertThrows(ConflictoNegocioException.class, () -> servicio.crear(
                new UsuarioAdministracionServicio.CrearUsuario(null, "admin.demo", "ClaveDemo123", "ADMIN", false)));

        verifyNoInteractions(codificador);
        verify(usuarios, never()).save(any());
    }

    @Test
    void rechazaContrasenasCortas() {
        assertThrows(IllegalArgumentException.class, () -> servicio.crear(
                new UsuarioAdministracionServicio.CrearUsuario(null, "admin.demo", "corta", "ADMIN", false)));
        verifyNoInteractions(usuarios, codificador);
    }
}
