package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PersonalProduccionServicioTest {
    @Test
    void admiteHorasOrdinariasYExtraordinariasEnEtapasValidas() {
        assertDoesNotThrow(() -> PersonalProduccionServicio.validar(new PersonalProduccionServicio.AsignacionComando(1L, null, "soldadura", "Planta", LocalDate.now(), BigDecimal.valueOf(8), "ordinarias")));
        assertDoesNotThrow(() -> PersonalProduccionServicio.validar(new PersonalProduccionServicio.AsignacionComando(1L, 2L, "pintura", null, LocalDate.now(), BigDecimal.valueOf(2), "extraordinarias")));
    }

    @Test
    void exigeHorasPositivasEtapaValidaYTipoConocido() {
        assertThrows(IllegalArgumentException.class, () -> PersonalProduccionServicio.validar(new PersonalProduccionServicio.AsignacionComando(1L, null, "SOLDADURA", "Planta", LocalDate.now(), BigDecimal.ZERO, "ORDINARIAS")));
        assertThrows(IllegalArgumentException.class, () -> PersonalProduccionServicio.validar(new PersonalProduccionServicio.AsignacionComando(1L, null, "CONTROL_CALIDAD", "Planta", LocalDate.now(), BigDecimal.ONE, "ORDINARIAS")));
        assertThrows(IllegalArgumentException.class, () -> PersonalProduccionServicio.validar(new PersonalProduccionServicio.AsignacionComando(1L, null, "PINTURA", "Planta", LocalDate.now(), BigDecimal.ONE, "OTRAS")));
    }
}
