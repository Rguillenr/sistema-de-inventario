package pe.hrg.construmet.servicio;
import pe.hrg.construmet.persistencia.ConsultaJpa;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class EjecucionProduccionServicioTest {
    @Test
    void habilitadoYMecanizadoSonRamasParalelas() {
        assertEquals(List.of(), EjecucionProduccionServicio.origenes("HABILITADO"));
        assertEquals(List.of(), EjecucionProduccionServicio.origenes("MECANIZADO"));
    }

    @Test
    void soldaduraConsumeHabilitadoPeroValidaMecanizadoPorAvance() {
        assertEquals(List.of("HABILITADO"), EjecucionProduccionServicio.origenes("SOLDADURA"));
    }

    @Test
    void pinturaEnsamblajeYDespachoRespetanLaSecuencia() {
        assertEquals(List.of(), EjecucionProduccionServicio.origenes("PINTURA"));
        assertEquals(List.of(), EjecucionProduccionServicio.origenes("ENSAMBLAJE"));
        assertEquals(List.of(), EjecucionProduccionServicio.origenes("DESPACHO"));
    }

    @Test
    void avanceExigeCantidadClaveEtapaYHorasValidas() {
        var servicio = new EjecucionProduccionServicio(mock(ConsultaJpa.class));
        assertDoesNotThrow(() -> EjecucionProduccionServicio.validar(new EjecucionProduccionServicio.Avance("habilitado", null, BigDecimal.ONE, null, BigDecimal.ZERO, "IDEM-1", null)));
        assertThrows(IllegalArgumentException.class, () -> EjecucionProduccionServicio.validar(new EjecucionProduccionServicio.Avance("soldadura", null, BigDecimal.ZERO, null, null, "IDEM-2", null)));
        assertThrows(IllegalArgumentException.class, () -> EjecucionProduccionServicio.validar(new EjecucionProduccionServicio.Avance("pintura", null, BigDecimal.ONE, null, null, " ", null)));
        assertNotNull(servicio);
    }

    @Test
    void elPedidoCambiaDeEstadoCuandoIniciaProduccionYAlCompletarDespacho() {
        assertEquals("REGISTRADO", EjecucionProduccionServicio.estadoPedido(2, 0, 0));
        assertEquals("EN_PRODUCCION", EjecucionProduccionServicio.estadoPedido(2, 1, 0));
        assertEquals("COMPLETADA", EjecucionProduccionServicio.estadoPedido(2, 2, 2));
    }
}
