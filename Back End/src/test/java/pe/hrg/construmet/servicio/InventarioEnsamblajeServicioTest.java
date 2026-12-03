package pe.hrg.construmet.servicio;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class InventarioEnsamblajeServicioTest {
    @Test
    void elCatalogoExigeCodigoNombreTipoUnidadYValoresNoNegativos() {
        assertDoesNotThrow(() -> InventarioEnsamblajeServicio.validar(new InventarioEnsamblajeServicio.ItemComando("MTR-001", "Motor demo", "MOTOR", "2 HP", "UND", BigDecimal.ZERO, BigDecimal.ZERO)));
        assertThrows(IllegalArgumentException.class, () -> InventarioEnsamblajeServicio.validar(new InventarioEnsamblajeServicio.ItemComando(" ", "Motor demo", "MOTOR", null, "UND", BigDecimal.ZERO, BigDecimal.ZERO)));
        assertThrows(IllegalArgumentException.class, () -> InventarioEnsamblajeServicio.validar(new InventarioEnsamblajeServicio.ItemComando("MTR-001", "Motor demo", "MOTOR", null, "UND", BigDecimal.ONE.negate(), BigDecimal.ZERO)));
    }

    @Test
    void ajustesSoloAceptanTiposManualesConCantidadYClave() {
        assertEquals("AJUSTE_ENTRADA", InventarioEnsamblajeServicio.validarMovimiento(new InventarioEnsamblajeServicio.MovimientoComando("ajuste_entrada", BigDecimal.ONE, "AJ-1", null)));
        assertThrows(IllegalArgumentException.class, () -> InventarioEnsamblajeServicio.validarMovimiento(new InventarioEnsamblajeServicio.MovimientoComando("SALIDA_PRODUCCION", BigDecimal.ONE, "AJ-2", null)));
        assertThrows(IllegalArgumentException.class, () -> InventarioEnsamblajeServicio.validarMovimiento(new InventarioEnsamblajeServicio.MovimientoComando("AJUSTE_SALIDA", BigDecimal.ZERO, "AJ-3", null)));
    }
}
