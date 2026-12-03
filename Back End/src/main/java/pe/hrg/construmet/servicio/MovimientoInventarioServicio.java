package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import pe.hrg.construmet.modelo.Inventario;
import pe.hrg.construmet.modelo.InventarioRepositorio;
import pe.hrg.construmet.modelo.MovimientoInventario;
import pe.hrg.construmet.modelo.MovimientoInventarioPagina;
import pe.hrg.construmet.modelo.MovimientoInventarioRepositorio;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;
import pe.hrg.construmet.modelo.RegistroInventarioPagina;
import pe.hrg.construmet.modelo.TipoMovimientoInventario;
import pe.hrg.construmet.repositorio.TrabajadorJpaRepositorio;

import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Objects;
import java.util.List;

@Service
public class MovimientoInventarioServicio {

    private static final ZoneId ZONA_EMPRESA = ZoneId.of("America/Lima");

    private final InventarioRepositorio inventarioRepositorio;
    private final MovimientoInventarioRepositorio movimientoRepositorio;
    private final TrabajadorJpaRepositorio trabajadorRepositorio;

    public MovimientoInventarioServicio(InventarioRepositorio inventarioRepositorio,
                                        MovimientoInventarioRepositorio movimientoRepositorio,
                                        TrabajadorJpaRepositorio trabajadorRepositorio) {
        this.inventarioRepositorio = inventarioRepositorio;
        this.movimientoRepositorio = movimientoRepositorio;
        this.trabajadorRepositorio = trabajadorRepositorio;
    }

    @Transactional
    public MovimientoRegistrado registrar(Long idInventario, RegistrarMovimientoCommand comando) {
        return aplicar(idInventario, comando.tipo().comoMovimiento(), comando.cantidad(),
                comando.claveIdempotencia(), comando.referencia(), comando.observacion(), null, null);
    }

    @Transactional
    public MovimientoInventario registrarEntradaCompra(Long idInventario, Long idCompra,
                                                       BigDecimal cantidad, String referencia,
                                                       String observacion) {
        String clave = "COMPRA:" + idCompra;
        MovimientoRegistrado resultado = aplicar(idInventario, TipoMovimientoInventario.ENTRADA_COMPRA,
                cantidad, clave, referencia, observacion, idCompra, null);
        return resultado.movimiento();
    }

    @Transactional
    public MovimientoRegistrado registrarEntregaConsumible(Long idInventario, Long idTrabajador,
                                                            BigDecimal cantidad, String claveIdempotencia,
                                                            String descripcion) {
        if (idTrabajador == null || trabajadorRepositorio.findById(idTrabajador)
                .filter(trabajador -> trabajador.isActivo()).isEmpty()) {
            throw new RecursoNoEncontradoException("Selecciona un trabajador activo para registrar la entrega.");
        }
        return aplicar(idInventario, TipoMovimientoInventario.SALIDA_EPP, cantidad,
                claveIdempotencia, "ENTREGA_CONSUMIBLE", descripcion, null, idTrabajador);
    }

    @Transactional
    public MovimientoInventario editarMovimiento(Long idMovimiento, EditarMovimientoInventarioCommand comando) {
        MovimientoInventario referencia = movimientoRepositorio.buscarPorId(idMovimiento)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el movimiento " + idMovimiento + "."));
        Inventario articulo = inventarioRepositorio.buscarPorIdParaActualizar(referencia.idInventario())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el artículo asociado al movimiento."));
        MovimientoInventario movimiento = movimientoRepositorio.buscarPorIdParaActualizar(idMovimiento)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el movimiento " + idMovimiento + "."));
        validarEditable(movimiento);
        if (comando.cantidad() == null || comando.cantidad().signum() <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor que cero.");
        }

        BigDecimal delta = signo(movimiento.tipo(), comando.cantidad())
                .subtract(signo(movimiento.tipo(), movimiento.cantidadAplicada()));
        BigDecimal nuevoStock = articulo.stockActual().add(delta);
        validarSaldoNoNegativo(nuevoStock);
        List<MovimientoInventario> movimientos = movimientoRepositorio
                .listarRegistradosPorInventarioAsc(movimiento.idInventario());
        BigDecimal saldoMovimiento = movimiento.stockResultante().add(delta);
        validarSaldoNoNegativo(saldoMovimiento);
        ajustarSaldosPosteriores(movimientos, movimiento.id(), delta);

        inventarioRepositorio.guardar(articulo.actualizarStock(nuevoStock));
        return movimientoRepositorio.guardar(movimiento.editar(comando.cantidad(), saldoMovimiento,
                comando.referencia(), comando.observacion()));
    }

    @Transactional
    public MovimientoInventario anularMovimiento(Long idMovimiento) {
        MovimientoInventario referencia = movimientoRepositorio.buscarPorId(idMovimiento)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el movimiento " + idMovimiento + "."));
        Inventario articulo = inventarioRepositorio.buscarPorIdParaActualizar(referencia.idInventario())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el artículo asociado al movimiento."));
        MovimientoInventario movimiento = movimientoRepositorio.buscarPorIdParaActualizar(idMovimiento)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el movimiento " + idMovimiento + "."));
        validarEditable(movimiento);

        BigDecimal delta = signo(movimiento.tipo(), movimiento.cantidadAplicada()).negate();
        BigDecimal nuevoStock = articulo.stockActual().add(delta);
        validarSaldoNoNegativo(nuevoStock);
        List<MovimientoInventario> movimientos = movimientoRepositorio
                .listarRegistradosPorInventarioAsc(movimiento.idInventario());
        BigDecimal saldoAnterior = movimiento.stockResultante().add(delta);
        ajustarSaldosPosteriores(movimientos, movimiento.id(), delta);

        inventarioRepositorio.guardar(articulo.actualizarStock(nuevoStock));
        return movimientoRepositorio.guardar(movimiento.anular(saldoAnterior));
    }

    private MovimientoRegistrado aplicar(Long idInventario, TipoMovimientoInventario tipo,
                                         BigDecimal cantidad, String claveIdempotencia,
                                         String referencia, String observacion, Long idCompra, Long idTrabajador) {
        Inventario articulo = inventarioRepositorio.buscarPorIdParaActualizar(idInventario)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el artículo " + idInventario + "."));

        var repetido = movimientoRepositorio.buscarPorClave(claveIdempotencia);
        if (repetido.isPresent()) {
            MovimientoInventario previo = repetido.get();
            if (Objects.equals(previo.idCompra(), idCompra)
                    && Objects.equals(previo.idInventario(), idInventario)
                    && Objects.equals(previo.idTrabajador(), idTrabajador)
                    && previo.tipo() == tipo
                    && previo.cantidadSolicitada().compareTo(cantidad) == 0) {
                return new MovimientoRegistrado(previo, true);
            }
            throw new ConflictoNegocioException("La clave de idempotencia ya se usó para otro movimiento.");
        }

        if (!articulo.activo()) {
            throw new ConflictoNegocioException("No se puede mover el stock de un artículo inactivo.");
        }
        BigDecimal saldoNuevo = calcularSaldo(articulo, tipo, cantidad);
        inventarioRepositorio.guardar(articulo.actualizarStock(saldoNuevo));

        LocalDateTime fecha = LocalDateTime.now(ZONA_EMPRESA);
        MovimientoInventario movimiento = idTrabajador != null
                ? MovimientoInventario.salidaConsumible(idInventario, idTrabajador, fecha, cantidad, saldoNuevo,
                claveIdempotencia, observacion)
                : idCompra == null
                ? MovimientoInventario.ajuste(idInventario, fecha, tipo, cantidad, saldoNuevo,
                referencia, claveIdempotencia, observacion)
                : MovimientoInventario.entradaCompra(idInventario, idCompra, fecha, cantidad, saldoNuevo,
                referencia, observacion);
        return new MovimientoRegistrado(movimientoRepositorio.guardar(movimiento), false);
    }

    @Transactional(readOnly = true)
    public MovimientoInventarioPagina listar(Long idInventario, int pagina, int tamanio) {
        inventarioRepositorio.buscarPorId(idInventario)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el artículo " + idInventario + "."));
        if (pagina < 0 || tamanio < 1 || tamanio > 100) {
            throw new IllegalArgumentException("Usa página desde 0 y tamaño entre 1 y 100.");
        }
        return movimientoRepositorio.listarPorInventario(idInventario, pagina, tamanio);
    }

    @Transactional(readOnly = true)
    public RegistroInventarioPagina buscarRegistros(Long idTrabajador, Long idInventario, String tipo,
            LocalDateTime desde, LocalDateTime hastaExclusivo, String buscar, int pagina, int tamanio) {
        if (pagina < 0 || tamanio < 1 || tamanio > 100) {
            throw new IllegalArgumentException("Usa página desde 0 y tamaño entre 1 y 100.");
        }
        if (desde != null && hastaExclusivo != null && !desde.isBefore(hastaExclusivo)) {
            throw new IllegalArgumentException("La fecha inicial debe ser anterior a la fecha final.");
        }
        String tipoNormalizado = tipo == null || tipo.isBlank() ? null : TipoMovimientoInventario.valueOf(tipo.trim()).name();
        return movimientoRepositorio.buscarRegistros(idTrabajador, idInventario, tipoNormalizado,
                desde, hastaExclusivo, limpiar(buscar), pagina, tamanio);
    }

    private BigDecimal calcularSaldo(Inventario articulo, TipoMovimientoInventario tipo, BigDecimal cantidad) {
        BigDecimal saldo = tipo.sumaStock()
                ? articulo.stockActual().add(cantidad)
                : articulo.stockActual().subtract(cantidad);
        if (saldo.signum() < 0) {
            throw new ConflictoNegocioException("Stock insuficiente. Disponible: " + articulo.stockActual());
        }
        return saldo;
    }

    private void validarEditable(MovimientoInventario movimiento) {
        boolean tipoManual = movimiento.tipo() == TipoMovimientoInventario.AJUSTE_ENTRADA
                || movimiento.tipo() == TipoMovimientoInventario.AJUSTE_SALIDA
                || movimiento.tipo() == TipoMovimientoInventario.DEVOLUCION
                || movimiento.tipo() == TipoMovimientoInventario.SALIDA_EPP;
        if (!"REGISTRADO".equals(movimiento.estado()) || !tipoManual
                || movimiento.idCompra() != null || movimiento.idOrdenProduccion() != null) {
            throw new ConflictoNegocioException(
                    "Solo se pueden editar o eliminar movimientos manuales. Las entradas de compra y salidas de producción se corrigen desde su proceso de origen.");
        }
    }

    private BigDecimal signo(TipoMovimientoInventario tipo, BigDecimal cantidad) {
        return tipo.sumaStock() ? cantidad : cantidad.negate();
    }

    private void validarSaldoNoNegativo(BigDecimal saldo) {
        if (saldo.signum() < 0) {
            throw new ConflictoNegocioException(
                    "No se puede aplicar el cambio: dejaría un saldo negativo en este artículo o en movimientos posteriores.");
        }
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private void ajustarSaldosPosteriores(List<MovimientoInventario> movimientos, Long idObjetivo,
                                         BigDecimal delta) {
        boolean posteriores = false;
        for (MovimientoInventario movimiento : movimientos) {
            if (posteriores) {
                BigDecimal saldo = movimiento.stockResultante().add(delta);
                validarSaldoNoNegativo(saldo);
                movimientoRepositorio.guardar(movimiento.actualizarSaldo(saldo));
            }
            if (Objects.equals(movimiento.id(), idObjetivo)) posteriores = true;
        }
    }

}
