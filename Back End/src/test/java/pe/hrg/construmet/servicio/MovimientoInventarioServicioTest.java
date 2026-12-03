package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.modelo.Inventario;
import pe.hrg.construmet.modelo.InventarioRepositorio;
import pe.hrg.construmet.modelo.MovimientoInventario;
import pe.hrg.construmet.modelo.MovimientoInventarioRepositorio;
import pe.hrg.construmet.modelo.TipoAjusteInventario;
import pe.hrg.construmet.modelo.TipoMovimientoInventario;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MovimientoInventarioServicioTest {
    @Mock
    InventarioRepositorio inventarioRepositorio;
    @Mock
    MovimientoInventarioRepositorio movimientoRepositorio;
    @Mock
    TrabajadorJpaRepositorio trabajadorRepositorio;
    @InjectMocks
    MovimientoInventarioServicio servicio;

    @Test
    void registraEntradaActualizandoSaldoEnElMismoFlujo() {
        Inventario articulo = articulo("10.0000");
        when(inventarioRepositorio.buscarPorIdParaActualizar(4L)).thenReturn(Optional.of(articulo));
        when(movimientoRepositorio.buscarPorClave("ajuste-001")).thenReturn(Optional.empty());
        when(inventarioRepositorio.guardar(any())).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(movimientoRepositorio.guardar(any())).thenAnswer(invocacion -> invocacion.getArgument(0));

        var resultado = servicio.registrar(4L, new RegistrarMovimientoCommand(
                TipoAjusteInventario.AJUSTE_ENTRADA, new BigDecimal("2.5"), "ajuste-001", "CONTEO", null));

        ArgumentCaptor<Inventario> inventarioGuardado = ArgumentCaptor.forClass(Inventario.class);
        verify(inventarioRepositorio).guardar(inventarioGuardado.capture());
        assertEquals(0, new BigDecimal("12.5").compareTo(inventarioGuardado.getValue().stockActual()));
        assertEquals(0, new BigDecimal("12.5").compareTo(resultado.movimiento().stockResultante()));
        assertEquals(false, resultado.repetido());
    }

    @Test
    void rechazaSalidaQueDejariaStockNegativoSinGuardarNada() {
        when(inventarioRepositorio.buscarPorIdParaActualizar(4L)).thenReturn(Optional.of(articulo("1.0000")));
        when(movimientoRepositorio.buscarPorClave("salida-001")).thenReturn(Optional.empty());

        assertThrows(ConflictoNegocioException.class, () -> servicio.registrar(4L,
                new RegistrarMovimientoCommand(TipoAjusteInventario.AJUSTE_SALIDA,
                        new BigDecimal("2"), "salida-001", null, null)));

        verify(inventarioRepositorio, never()).guardar(any());
        verify(movimientoRepositorio, never()).guardar(any());
    }

    @Test
    void repeticionDeLaMismaClaveNoAplicaElMovimientoOtraVez() {
        var comando = new RegistrarMovimientoCommand(TipoAjusteInventario.AJUSTE_ENTRADA,
                new BigDecimal("2"), "reintento-001", null, null);
        MovimientoInventario anterior = MovimientoInventario.ajuste(4L, java.time.LocalDateTime.now(),
                TipoAjusteInventario.AJUSTE_ENTRADA.comoMovimiento(), new BigDecimal("2"),
                new BigDecimal("12"), null, "reintento-001", null);
        when(inventarioRepositorio.buscarPorIdParaActualizar(4L)).thenReturn(Optional.of(articulo("12")));
        when(movimientoRepositorio.buscarPorClave("reintento-001")).thenReturn(Optional.of(anterior));

        var resultado = servicio.registrar(4L, comando);

        assertEquals(true, resultado.repetido());
        assertEquals(anterior, resultado.movimiento());
        verify(inventarioRepositorio, never()).guardar(any());
        verify(movimientoRepositorio, never()).guardar(any());
    }

    @Test
    void editarMovimientoManualRecalculaStockActualYMovimientosPosteriores() {
        var fecha1 = LocalDateTime.parse("2026-01-01T08:00:00");
        var fecha2 = fecha1.plusHours(1);
        var movimiento = MovimientoInventario.ajuste(4L, fecha1,
                TipoMovimientoInventario.AJUSTE_ENTRADA, new BigDecimal("2"), new BigDecimal("12"),
                "conteo", "ajuste-editar", null);
        movimiento = new MovimientoInventario(10L, movimiento.idInventario(), movimiento.fechaMovimiento(),
                movimiento.tipo(), movimiento.cantidadSolicitada(), movimiento.cantidadAplicada(),
                movimiento.stockResultante(), movimiento.idCompra(), movimiento.idOrdenProduccion(),
                movimiento.idTrabajador(), movimiento.referencia(), movimiento.claveIdempotencia(),
                movimiento.estado(), movimiento.idRegistroAnulado(), movimiento.observacion(), movimiento.version());
        var posterior = MovimientoInventario.ajuste(4L, fecha2,
                TipoMovimientoInventario.AJUSTE_SALIDA, new BigDecimal("3"), new BigDecimal("9"),
                "consumo", "salida-posterior", null);
        posterior = new MovimientoInventario(11L, posterior.idInventario(), posterior.fechaMovimiento(),
                posterior.tipo(), posterior.cantidadSolicitada(), posterior.cantidadAplicada(),
                posterior.stockResultante(), posterior.idCompra(), posterior.idOrdenProduccion(),
                posterior.idTrabajador(), posterior.referencia(), posterior.claveIdempotencia(),
                posterior.estado(), posterior.idRegistroAnulado(), posterior.observacion(), posterior.version());

        when(movimientoRepositorio.buscarPorId(10L)).thenReturn(Optional.of(movimiento));
        when(inventarioRepositorio.buscarPorIdParaActualizar(4L)).thenReturn(Optional.of(articulo("9")));
        when(movimientoRepositorio.buscarPorIdParaActualizar(10L)).thenReturn(Optional.of(movimiento));
        when(movimientoRepositorio.listarRegistradosPorInventarioAsc(4L)).thenReturn(List.of(movimiento, posterior));
        when(movimientoRepositorio.guardar(any())).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(inventarioRepositorio.guardar(any())).thenAnswer(invocacion -> invocacion.getArgument(0));

        var actualizado = servicio.editarMovimiento(10L, new EditarMovimientoInventarioCommand(
                new BigDecimal("4"), "conteo corregido", "corrección"));

        assertEquals(0, new BigDecimal("14").compareTo(actualizado.stockResultante()));
        ArgumentCaptor<Inventario> articuloGuardado = ArgumentCaptor.forClass(Inventario.class);
        verify(inventarioRepositorio).guardar(articuloGuardado.capture());
        assertEquals(0, new BigDecimal("11").compareTo(articuloGuardado.getValue().stockActual()));
        ArgumentCaptor<MovimientoInventario> movimientosGuardados = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepositorio, times(2)).guardar(movimientosGuardados.capture());
        assertEquals(0, new BigDecimal("11").compareTo(movimientosGuardados.getAllValues().get(0).stockResultante()));
        assertEquals(0, new BigDecimal("14").compareTo(movimientosGuardados.getAllValues().get(1).stockResultante()));
    }

    @Test
    void anularMovimientoManualConservaRegistroYRecalculaSaldo() {
        var fecha1 = LocalDateTime.parse("2026-01-01T08:00:00");
        var fecha2 = fecha1.plusHours(1);
        var movimientoBase = MovimientoInventario.ajuste(4L, fecha1,
                TipoMovimientoInventario.AJUSTE_ENTRADA, new BigDecimal("2"), new BigDecimal("12"),
                "conteo", "ajuste-anular", null);
        var movimiento = new MovimientoInventario(20L, movimientoBase.idInventario(), movimientoBase.fechaMovimiento(),
                movimientoBase.tipo(), movimientoBase.cantidadSolicitada(), movimientoBase.cantidadAplicada(),
                movimientoBase.stockResultante(), movimientoBase.idCompra(), movimientoBase.idOrdenProduccion(),
                movimientoBase.idTrabajador(), movimientoBase.referencia(), movimientoBase.claveIdempotencia(),
                movimientoBase.estado(), movimientoBase.idRegistroAnulado(), movimientoBase.observacion(), movimientoBase.version());
        var posteriorBase = MovimientoInventario.ajuste(4L, fecha2,
                TipoMovimientoInventario.AJUSTE_SALIDA, new BigDecimal("1"), new BigDecimal("11"),
                "consumo", "salida-posterior-2", null);
        var posterior = new MovimientoInventario(21L, posteriorBase.idInventario(), posteriorBase.fechaMovimiento(),
                posteriorBase.tipo(), posteriorBase.cantidadSolicitada(), posteriorBase.cantidadAplicada(),
                posteriorBase.stockResultante(), posteriorBase.idCompra(), posteriorBase.idOrdenProduccion(),
                posteriorBase.idTrabajador(), posteriorBase.referencia(), posteriorBase.claveIdempotencia(),
                posteriorBase.estado(), posteriorBase.idRegistroAnulado(), posteriorBase.observacion(), posteriorBase.version());

        when(movimientoRepositorio.buscarPorId(20L)).thenReturn(Optional.of(movimiento));
        when(inventarioRepositorio.buscarPorIdParaActualizar(4L)).thenReturn(Optional.of(articulo("11")));
        when(movimientoRepositorio.buscarPorIdParaActualizar(20L)).thenReturn(Optional.of(movimiento));
        when(movimientoRepositorio.listarRegistradosPorInventarioAsc(4L)).thenReturn(List.of(movimiento, posterior));
        when(movimientoRepositorio.guardar(any())).thenAnswer(invocacion -> invocacion.getArgument(0));
        when(inventarioRepositorio.guardar(any())).thenAnswer(invocacion -> invocacion.getArgument(0));

        var anulado = servicio.anularMovimiento(20L);

        assertEquals("ANULADO", anulado.estado());
        assertEquals(0, new BigDecimal("10").compareTo(anulado.stockResultante()));
        ArgumentCaptor<Inventario> articuloGuardado = ArgumentCaptor.forClass(Inventario.class);
        verify(inventarioRepositorio).guardar(articuloGuardado.capture());
        assertEquals(0, new BigDecimal("9").compareTo(articuloGuardado.getValue().stockActual()));
        ArgumentCaptor<MovimientoInventario> movimientosGuardados = ArgumentCaptor.forClass(MovimientoInventario.class);
        verify(movimientoRepositorio, times(2)).guardar(movimientosGuardados.capture());
        assertEquals(0, new BigDecimal("9").compareTo(movimientosGuardados.getAllValues().get(0).stockResultante()));
    }

    private Inventario articulo(String saldo) {
        return new Inventario(4L, "MAT-04", "Material", "MATERIA PRIMA", "FAMILIA", "CAT",
                null, "UND", BigDecimal.ONE, new BigDecimal(saldo), BigDecimal.ZERO,
                BigDecimal.ONE, true, 0);
    }
}
