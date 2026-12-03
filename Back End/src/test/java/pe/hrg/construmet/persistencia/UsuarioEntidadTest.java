package pe.hrg.construmet.persistencia;


import pe.hrg.construmet.entidad.UsuarioEntidad;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class UsuarioEntidadTest {
    @Test
    void bloqueaQuinceMinutosLuegoDeCincoCredencialesIncorrectas() {
        var usuario = UsuarioEntidad.crear(null, "operador", "hash", "OPERADOR", false);
        var ahora = LocalDateTime.of(2026, 10, 13, 10, 0);
        for (int intento = 0; intento < 5; intento++) usuario.accesoFallido(ahora);

        assertTrue(usuario.estaBloqueado(ahora.plusMinutes(1)));
        assertFalse(usuario.estaBloqueado(ahora.plusMinutes(16)));
        usuario.accesoCorrecto(ahora.plusMinutes(16));
        assertFalse(usuario.estaBloqueado(ahora.plusMinutes(17)));
    }
}
