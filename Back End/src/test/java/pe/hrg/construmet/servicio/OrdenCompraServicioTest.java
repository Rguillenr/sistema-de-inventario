package pe.hrg.construmet.servicio;
import pe.hrg.construmet.modelo.CompraRecibida;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.modelo.DetalleOrdenCompra;
import pe.hrg.construmet.modelo.OrdenCompra;
import pe.hrg.construmet.modelo.OrdenCompraRepositorio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrdenCompraServicioTest {
    @Mock
    OrdenCompraRepositorio repositorio;
    @Mock
    CatalogoCompras catalogo;
    @Mock
    MovimientoInventarioServicio movimientos;
    @Mock
    InventarioEnsamblajeServicio movimientosEnsamblaje;
    @InjectMocks
    OrdenCompraServicio servicio;

    @Test
    void recepcionParcialRegistraLaEntradaYConservaElPendiente() {
        var ordenEnviada = new OrdenCompra(10L, 2L, 7L, "OC-10", LocalDate.of(2026, 10, 1),
                "ENVIADA", null, true, 0);
        var linea = new DetalleOrdenCompra(30L, 10L, 55L, new BigDecimal("10"),
                new BigDecimal("8"), null);
        var recibo = new CompraRecibida(90L, 30L, 7L, LocalDate.of(2026, 10, 6), "F-100", "rx-100",
                new BigDecimal("4"), new BigDecimal("9.5"), new BigDecimal("38.00"), null, true, 0);
        AtomicReference<OrdenCompra> estado = new AtomicReference<>(ordenEnviada);
        when(repositorio.bloquearOrdenActiva(10L)).thenReturn(Optional.of(ordenEnviada));
        when(repositorio.buscarRecepcionPorClave("rx-100")).thenReturn(Optional.empty());
        when(repositorio.bloquearDetalle(30L, 10L)).thenReturn(Optional.of(linea));
        when(repositorio.cantidadRecibida(30L)).thenReturn(BigDecimal.ZERO, new BigDecimal("4"));
        when(repositorio.guardarRecepcion(any())).thenReturn(recibo);
        when(repositorio.buscarDetalles(10L)).thenReturn(List.of(linea));
        when(repositorio.guardarOrden(any())).thenAnswer(inv -> {
            estado.set(inv.getArgument(0));
            return estado.get();
        });
        when(repositorio.buscarOrden(10L)).thenAnswer(inv -> Optional.of(estado.get()));
        when(repositorio.buscarRecepciones(List.of(30L))).thenReturn(List.of(recibo));
        when(catalogo.nombreProveedor(7L)).thenReturn("Proveedor Demo");

        var resultado = servicio.recibir(10L, 30L, new RegistrarRecepcionCommand(
                LocalDate.of(2026, 10, 6), "F-100", "rx-100", new BigDecimal("4"), new BigDecimal("9.5"), null));

        assertEquals("PARCIAL", resultado.orden().estado());
        assertEquals(0, new BigDecimal("6").compareTo(resultado.orden().detalles().getFirst().pendiente()));
        assertEquals("Proveedor Demo", resultado.orden().proveedor());
        verify(movimientos).registrarEntradaCompra(55L, 90L, new BigDecimal("4"), "OC:OC-10", null);
    }

    @Test
    void noPermiteRecibirMasDeLoSolicitado() {
        var orden = new OrdenCompra(10L, 2L, 7L, "OC-10", LocalDate.now(), "ENVIADA", null, true, 0);
        var linea = new DetalleOrdenCompra(30L, 10L, 55L, new BigDecimal("5"),
                BigDecimal.ONE, null);
        when(repositorio.bloquearOrdenActiva(10L)).thenReturn(Optional.of(orden));
        when(repositorio.buscarRecepcionPorClave("rx-101")).thenReturn(Optional.empty());
        when(repositorio.bloquearDetalle(30L, 10L)).thenReturn(Optional.of(linea));
        when(repositorio.cantidadRecibida(30L)).thenReturn(new BigDecimal("4"));

        assertThrows(ConflictoNegocioException.class, () -> servicio.recibir(10L, 30L,
                new RegistrarRecepcionCommand(LocalDate.now(), "F-101", "rx-101", new BigDecimal("2"),
                        BigDecimal.ONE, null)));

        verify(repositorio, never()).guardarRecepcion(any());
        verify(movimientos, never()).registrarEntradaCompra(any(), any(), any(), any(), any());
    }

    @Test
    void claveRepetidaDevuelveRecepcionAnteriorSinDuplicarStock() {
        var ordenCompletada = new OrdenCompra(10L, 2L, 7L, "OC-10", LocalDate.now(), "COMPLETADA", null, true, 1);
        var recibo = new CompraRecibida(90L, 30L, 7L, LocalDate.of(2026, 10, 6), "F-100", "rx-100",
                new BigDecimal("4"), new BigDecimal("9.5"), new BigDecimal("38.00"), null, true, 0);
        when(repositorio.bloquearOrdenActiva(10L)).thenReturn(Optional.of(ordenCompletada));
        when(repositorio.buscarRecepcionPorClave("rx-100")).thenReturn(Optional.of(recibo));
        when(repositorio.buscarDetalles(10L)).thenReturn(List.of());
        when(repositorio.buscarRecepciones(List.of())).thenReturn(List.of());
        when(catalogo.nombreProveedor(7L)).thenReturn("Proveedor Demo");

        var resultado = servicio.recibir(10L, 30L, new RegistrarRecepcionCommand(
                LocalDate.of(2026, 10, 6), "F-100", "rx-100", new BigDecimal("4"), new BigDecimal("9.5"), null));

        assertEquals(true, resultado.repetida());
        assertEquals("COMPLETADA", resultado.orden().estado());
        verify(repositorio, never()).guardarRecepcion(any());
        verify(movimientos, never()).registrarEntradaCompra(any(), any(), any(), any(), any());
    }

    @Test
    void permiteEditarUnaOrdenMientrasSigueEnBorrador() {
        var borrador = new OrdenCompra(10L, 2L, 7L, "OC-10", LocalDate.now(), "BORRADOR", null, true, 0);
        var actualizada = new OrdenCompra(10L, 2L, 7L, "OC-10-A", LocalDate.now(), "BORRADOR", "Actualizada", true, 1);
        var linea = new DetalleOrdenCompra(50L, 10L, 55L, new BigDecimal("3"), new BigDecimal("8"), "Chapa");
        when(repositorio.bloquearOrdenActiva(10L)).thenReturn(Optional.of(borrador));
        when(catalogo.pedidoActivo(2L)).thenReturn(true);
        when(catalogo.proveedorActivo(7L)).thenReturn(true);
        when(catalogo.articuloActivo(55L)).thenReturn(true);
        when(repositorio.existeCodigo("OC-10-A", 10L)).thenReturn(false);
        when(repositorio.guardarOrden(any())).thenReturn(actualizada);
        when(repositorio.buscarDetalles(10L)).thenReturn(List.of(), List.of(linea));
        when(repositorio.guardarDetalle(any())).thenReturn(linea);
        when(repositorio.buscarOrden(10L)).thenReturn(Optional.of(actualizada));
        when(repositorio.buscarRecepciones(List.of(50L))).thenReturn(List.of());
        when(catalogo.nombreProveedor(7L)).thenReturn("Proveedor Demo");

        var resultado = servicio.actualizarBorrador(10L, new CrearOrdenCompraCommand(2L, 7L, "OC-10-A", LocalDate.now(), "Actualizada",
                List.of(new CrearOrdenCompraCommand.LineaCommand(55L, new BigDecimal("3"), new BigDecimal("8"), "Chapa"))));

        assertEquals("OC-10-A", resultado.codigo());
        assertEquals(BigDecimal.ZERO, resultado.detalles().getFirst().cantidadRecibida());
        verify(repositorio).eliminarDetalles(10L);
    }

    @Test
    void bloqueaEditarUnaOrdenDespuesDeEnviarla() {
        var enviada = new OrdenCompra(10L, 2L, 7L, "OC-10", LocalDate.now(), "ENVIADA", null, true, 0);
        when(repositorio.bloquearOrdenActiva(10L)).thenReturn(Optional.of(enviada));

        assertThrows(ConflictoNegocioException.class, () -> servicio.actualizarBorrador(10L,
                new CrearOrdenCompraCommand(2L, 7L, "OC-10", LocalDate.now(), null,
                        List.of(new CrearOrdenCompraCommand.LineaCommand(55L, BigDecimal.ONE, BigDecimal.ONE, null)))));

        verify(repositorio, never()).eliminarDetalles(10L);
    }
}
