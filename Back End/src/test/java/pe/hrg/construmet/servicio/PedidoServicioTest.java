package pe.hrg.construmet.servicio;
import pe.hrg.construmet.entidad.ClienteEntidad;
import pe.hrg.construmet.repositorio.ClienteJpaRepositorio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import pe.hrg.construmet.entidad.PedidoDetalleEntidad;
import pe.hrg.construmet.repositorio.PedidoDetalleJpaRepositorio;
import pe.hrg.construmet.entidad.PedidoEntidad;
import pe.hrg.construmet.repositorio.PedidoJpaRepositorio;
import pe.hrg.construmet.entidad.ProductoEntidad;
import pe.hrg.construmet.repositorio.ProductoJpaRepositorio;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PedidoServicioTest {
    private final PedidoJpaRepositorio pedidos = mock(PedidoJpaRepositorio.class);
    private final PedidoDetalleJpaRepositorio detalles = mock(PedidoDetalleJpaRepositorio.class);
    private final ClienteJpaRepositorio clientes = mock(ClienteJpaRepositorio.class);
    private final ProductoJpaRepositorio productos = mock(ProductoJpaRepositorio.class);
    private final ConsultaJpa consulta = mock(ConsultaJpa.class);
    private final PedidoServicio servicio = new PedidoServicio(pedidos, detalles, clientes, productos, consulta);

    @Test
    void creaPedidoConDatosYLineasSeleccionadas() {
        Long idPedido = 44L;
        LocalDate emision = LocalDate.of(2026, 10, 12);
        ClienteEntidad cliente = mock(ClienteEntidad.class);
        ProductoEntidad producto = mock(ProductoEntidad.class);
        PedidoEntidad persistido = mock(PedidoEntidad.class);
        PedidoEntidad recargado = mock(PedidoEntidad.class);
        PedidoDetalleEntidad lineaVista = mock(PedidoDetalleEntidad.class);

        when(pedidos.existsByCodigo("PED-TEST-44")).thenReturn(false);
        when(clientes.findById(7L)).thenReturn(Optional.of(cliente));
        when(cliente.isActivo()).thenReturn(true);
        when(productos.buscarPorId(9L)).thenReturn(Optional.of(producto));
        when(producto.isActivo()).thenReturn(true);
        when(producto.getId()).thenReturn(9L);
        when(producto.getSku()).thenReturn("SKU-9");
        when(producto.getNombre()).thenReturn("Producto prueba");
        when(producto.getPrecioUnitario()).thenReturn(new BigDecimal("125.50"));
        when(pedidos.save(any(PedidoEntidad.class))).thenReturn(persistido);
        when(persistido.getId()).thenReturn(idPedido);
        when(pedidos.findByIdAndActivoTrue(idPedido)).thenReturn(Optional.of(recargado));
        when(recargado.getId()).thenReturn(idPedido);
        when(recargado.getCodigo()).thenReturn("PED-TEST-44");
        when(recargado.getCliente()).thenReturn(cliente);
        when(recargado.getFechaEmision()).thenReturn(emision);
        when(recargado.getEstado()).thenReturn("REGISTRADO");
        when(recargado.getDetalles()).thenReturn(List.of(lineaVista));
        when(cliente.getId()).thenReturn(7L);
        when(cliente.getRazonSocial()).thenReturn("Cliente de prueba");
        when(lineaVista.isActivo()).thenReturn(true);
        when(lineaVista.getProducto()).thenReturn(producto);
        when(lineaVista.getId()).thenReturn(90L);
        when(lineaVista.getCantidad()).thenReturn(new BigDecimal("3"));
        when(lineaVista.getCantidadAtendida()).thenReturn(BigDecimal.ZERO);
        when(lineaVista.getPrecioUnitario()).thenReturn(new BigDecimal("125.50"));

        var comando = new PedidoServicio.CrearPedido(" PED-TEST-44 ", 7L, emision, null,
                "Pedido de verificación", List.of(new PedidoServicio.LineaPedido(9L,
                new BigDecimal("3"), null)));

        var resultado = servicio.crear(comando);

        assertEquals(idPedido, resultado.id());
        assertEquals("PED-TEST-44", resultado.codigo());
        assertEquals(1, resultado.detalles().size());
        assertEquals(new BigDecimal("3"), resultado.detalles().get(0).cantidad());
        ArgumentCaptor<PedidoEntidad> pedidoGuardado = ArgumentCaptor.forClass(PedidoEntidad.class);
        verify(pedidos).save(pedidoGuardado.capture());
        assertEquals("PED-TEST-44", pedidoGuardado.getValue().getCodigo());
        ArgumentCaptor<PedidoDetalleEntidad> detalleGuardado = ArgumentCaptor.forClass(PedidoDetalleEntidad.class);
        verify(detalles).save(detalleGuardado.capture());
        assertEquals(new BigDecimal("3"), detalleGuardado.getValue().getCantidad());
        assertEquals(new BigDecimal("125.50"), detalleGuardado.getValue().getPrecioUnitario());
    }

    @Test
    void rechazaPedidoSinLineasAntesDeAccederABd() {
        var comando = new PedidoServicio.CrearPedido("PED-1", 1L, LocalDate.now(), null, null, List.of());
        assertThrows(IllegalArgumentException.class, () -> servicio.crear(comando));
        verifyNoInteractions(pedidos, detalles, clientes, productos);
    }

    @Test
    void rechazaPedidoSinClienteActivo() {
        when(clientes.findById(9L)).thenReturn(Optional.empty());
        var linea = new PedidoServicio.LineaPedido(1L, java.math.BigDecimal.ONE, null);
        var comando = new PedidoServicio.CrearPedido("PED-1", 9L, LocalDate.now(), null, null, List.of(linea));
        assertThrows(pe.hrg.construmet.comun.RecursoNoEncontradoException.class, () -> servicio.crear(comando));
        verify(pedidos).existsByCodigo("PED-1");
        verifyNoInteractions(detalles, productos);
    }

    @Test
    void impideEditarUnPedidoQueYaEstaEnProduccion() {
        PedidoEntidad pedido = mock(PedidoEntidad.class);
        when(pedidos.findByIdAndActivoTrue(33L)).thenReturn(Optional.of(pedido));
        when(pedido.getEstado()).thenReturn("EN_PRODUCCION");
        var linea = new PedidoServicio.LineaPedido(1L, java.math.BigDecimal.ONE, null);
        var comando = new PedidoServicio.CrearPedido("PED-33", 1L, LocalDate.now(), null, null, List.of(linea));

        assertThrows(pe.hrg.construmet.comun.ConflictoNegocioException.class,
                () -> servicio.actualizar(33L, comando));
        verifyNoInteractions(consulta, clientes, productos, detalles);
    }

    @Test
    void actualizaLosDatosYReemplazaLasLineasDeUnPedidoRegistrado() {
        Long id = 33L;
        LocalDate emision = LocalDate.of(2026, 10, 7);
        PedidoEntidad pedido = mock(PedidoEntidad.class);
        ClienteEntidad cliente = mock(ClienteEntidad.class);
        ProductoEntidad producto = mock(ProductoEntidad.class);
        PedidoDetalleEntidad anterior = PedidoDetalleEntidad.crear(pedido, producto, BigDecimal.ONE, BigDecimal.ZERO);
        List<PedidoDetalleEntidad> lineasActuales = new ArrayList<>(List.of(anterior));

        when(pedidos.findByIdAndActivoTrue(id)).thenReturn(Optional.of(pedido));
        when(pedido.getEstado()).thenReturn("REGISTRADO");
        when(pedido.getDetalles()).thenReturn(lineasActuales);
        when(pedido.getId()).thenReturn(id);
        when(pedido.getCliente()).thenReturn(cliente);
        when(pedido.getCodigo()).thenReturn("PED-33-ACTUALIZADO");
        when(pedido.getFechaEmision()).thenReturn(emision);
        when(pedido.getObservacion()).thenReturn("Actualizado");
        when(cliente.isActivo()).thenReturn(true);
        when(cliente.getId()).thenReturn(8L);
        when(cliente.getRazonSocial()).thenReturn("Cliente de prueba");
        when(producto.isActivo()).thenReturn(true);
        when(producto.getId()).thenReturn(5L);
        when(producto.getSku()).thenReturn("SKU-5");
        when(producto.getNombre()).thenReturn("Producto de prueba");
        when(producto.getPrecioUnitario()).thenReturn(new BigDecimal("12.50"));
        when(clientes.findById(8L)).thenReturn(Optional.of(cliente));
        when(productos.buscarPorId(5L)).thenReturn(Optional.of(producto));
        when(pedidos.existsByCodigoAndIdNot("PED-33-ACTUALIZADO", id)).thenReturn(false);
        when(consulta.escalar(anyString(), eq(Long.class), any(), any(), any())).thenReturn(0L);
        when(detalles.save(any(PedidoDetalleEntidad.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        var comando = new PedidoServicio.CrearPedido("PED-33-ACTUALIZADO", 8L, emision, null,
                "Actualizado", List.of(new PedidoServicio.LineaPedido(5L, new BigDecimal("4"), null)));
        var actual = servicio.actualizar(id, comando);

        verify(pedido).actualizar("PED-33-ACTUALIZADO", cliente, emision, null, "Actualizado");
        assertFalse(anterior.isActivo());
        assertEquals(1, actual.detalles().size());
        assertEquals(new BigDecimal("4"), actual.detalles().get(0).cantidad());
        verify(detalles).save(any(PedidoDetalleEntidad.class));
    }
}
