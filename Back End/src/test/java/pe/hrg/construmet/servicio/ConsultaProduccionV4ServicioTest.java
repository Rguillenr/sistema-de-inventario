package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class ConsultaProduccionV4ServicioTest {
    @Test
    void rechazaClasificacionesFueraDelCatalogoAntesDeConsultarLaBase() {
        var db = mock(ConsultaJpa.class);
        var servicio = new ConsultaProduccionV4Servicio(db);

        assertThrows(IllegalArgumentException.class,
                () -> servicio.listarSaldosProceso("", "", "OTRA", null, 0, 20));
        verifyNoInteractions(db);
    }

    @Test
    void rechazaTiposDeMovimientoFueraDelCatalogoAntesDeConsultarLaBase() {
        var db = mock(ConsultaJpa.class);
        var servicio = new ConsultaProduccionV4Servicio(db);

        assertThrows(IllegalArgumentException.class,
                () -> servicio.listarRegistros("", null, null, null, null, null, "", "AJUSTE", 0, 50));
        verifyNoInteractions(db);
    }
}
