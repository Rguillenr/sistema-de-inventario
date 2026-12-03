package pe.hrg.construmet.modelo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MovimientoInventario(
        Long id,
        Long idInventario,
        LocalDateTime fechaMovimiento,
        TipoMovimientoInventario tipo,
        BigDecimal cantidadSolicitada,
        BigDecimal cantidadAplicada,
        BigDecimal stockResultante,
        Long idCompra,
        Long idOrdenProduccion,
        Long idTrabajador,
        String referencia,
        String claveIdempotencia,
        String estado,
        Long idRegistroAnulado,
        String observacion,
        long version) {

    public static MovimientoInventario ajuste(Long idInventario, LocalDateTime fecha,
                                              TipoMovimientoInventario tipo, BigDecimal cantidad,
                                              BigDecimal saldo, String referencia,
                                              String claveIdempotencia, String observacion) {
        return new MovimientoInventario(null, idInventario, fecha, tipo, cantidad, cantidad, saldo,
                null, null, null, referencia, claveIdempotencia, "REGISTRADO", null, observacion, 0);
    }

    public static MovimientoInventario entradaCompra(Long idInventario, Long idCompra, LocalDateTime fecha,
                                                     BigDecimal cantidad, BigDecimal saldo,
                                                     String referencia, String observacion) {
        return new MovimientoInventario(null, idInventario, fecha, TipoMovimientoInventario.ENTRADA_COMPRA,
                cantidad, cantidad, saldo, idCompra, null, null, referencia,
                "COMPRA:" + idCompra, "REGISTRADO", null, observacion, 0);
    }

    public static MovimientoInventario salidaConsumible(Long idInventario, Long idTrabajador, LocalDateTime fecha,
                                                        BigDecimal cantidad, BigDecimal saldo,
                                                        String claveIdempotencia, String descripcion) {
        return new MovimientoInventario(null, idInventario, fecha, TipoMovimientoInventario.SALIDA_EPP,
                cantidad, cantidad, saldo, null, null, idTrabajador, "ENTREGA_CONSUMIBLE",
                claveIdempotencia, "REGISTRADO", null, descripcion, 0);
    }

    public MovimientoInventario editar(BigDecimal cantidad, BigDecimal saldo, String nuevaReferencia,
                                       String nuevaObservacion) {
        return new MovimientoInventario(id, idInventario, fechaMovimiento, tipo, cantidad, cantidad, saldo,
                idCompra, idOrdenProduccion, idTrabajador, nuevaReferencia, claveIdempotencia,
                estado, idRegistroAnulado, nuevaObservacion, version);
    }

    public MovimientoInventario actualizarSaldo(BigDecimal saldo) {
        return new MovimientoInventario(id, idInventario, fechaMovimiento, tipo, cantidadSolicitada,
                cantidadAplicada, saldo, idCompra, idOrdenProduccion, idTrabajador, referencia,
                claveIdempotencia, estado, idRegistroAnulado, observacion, version);
    }

    public MovimientoInventario anular(BigDecimal saldoAnterior) {
        return new MovimientoInventario(id, idInventario, fechaMovimiento, tipo, cantidadSolicitada,
                cantidadAplicada, saldoAnterior, idCompra, idOrdenProduccion, idTrabajador, referencia,
                claveIdempotencia, "ANULADO", idRegistroAnulado, observacion, version);
    }
}
