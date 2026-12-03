package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import java.time.LocalDateTime;
import pe.hrg.construmet.persistencia.ConsultaJpa;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Inicia OP descontando BOM y registra avances con traspasos auditables de PH.
 */
public class EjecucionProduccionServicio {
    private static final ZoneId ZONA = ZoneId.of("America/Lima");
    private static final List<String> ETAPAS = List.of("HABILITADO", "MECANIZADO", "SOLDADURA", "PINTURA", "ENSAMBLAJE", "DESPACHO");
    private final ConsultaJpa persistencia;
    private final InventarioEnsamblajeServicio inventarioEnsamblaje;

    @Autowired
    public EjecucionProduccionServicio(ConsultaJpa persistencia, InventarioEnsamblajeServicio inventarioEnsamblaje) {
        this.persistencia = persistencia;
        this.inventarioEnsamblaje = inventarioEnsamblaje;
    }

    public EjecucionProduccionServicio(ConsultaJpa persistencia) {
        this(persistencia, null);
    }

    static String estadoPedido(int total, int lineasIniciadas, int lineasCompletas) {
        if (total <= 0 || lineasIniciadas <= 0) return "REGISTRADO";
        return lineasCompletas >= total ? "COMPLETADA" : "EN_PRODUCCION";
    }

    static List<String> origenes(String etapa) {
        return switch (etapa) {
            case "HABILITADO", "MECANIZADO", "PINTURA" -> List.of();
            case "SOLDADURA" -> List.of("HABILITADO");
            case "ENSAMBLAJE", "DESPACHO" -> List.of();
            default -> throw new IllegalArgumentException("Etapa no reconocida.");
        };
    }

    static void validar(Avance c) {
        if (c.etapa() == null || !ETAPAS.contains(c.etapa().trim().toUpperCase(Locale.ROOT)))
            throw new IllegalArgumentException("Etapa invÃ¡lida.");
        if (c.cantidad() == null || c.cantidad().signum() <= 0)
            throw new IllegalArgumentException("La cantidad procesada debe ser positiva.");
        if (c.horas() != null && c.horas().signum() < 0)
            throw new IllegalArgumentException("Las horas no pueden ser negativas.");
        if (c.claveIdempotencia() == null || c.claveIdempotencia().isBlank() || c.claveIdempotencia().trim().length() > 60)
            throw new IllegalArgumentException("La clave de idempotencia es obligatoria (mÃ¡ximo 60 caracteres).");
    }

    @Transactional
    public InicioVista iniciar(Long idOrden) {
        Orden op = ordenBloqueada(idOrden);
        if (!"PROGRAMADA".equals(op.estado())) {
            if (Set.of("EN_PROCESO", "COMPLETADA").contains(op.estado()))
                return new InicioVista(idOrden, true, List.of());
            throw new ConflictoNegocioException("La OP no estÃ¡ en estado PROGRAMADA.");
        }
        var bom = persistencia.consultar("SELECT d.id_inventario,d.Cantidad_Usada,i.Codigo_Inv,i.Nombre FROM producto_detalle d JOIN inventario i ON i.id_inventario=d.id_inventario WHERE d.id_producto=? AND d.activo=TRUE AND UPPER(i.TIP_INV) IN ('ALMACEN','ALMACÃ‰N','MATERIA PRIMA') ORDER BY d.id_inventario FOR UPDATE",
                (rs, n) -> new Requisito(rs.getLong("id_inventario"), rs.getBigDecimal("Cantidad_Usada"), rs.getString("Codigo_Inv"), rs.getString("Nombre")), op.idProducto());
        Map<Long, Requisito> porUnidad = new TreeMap<>();
        bom.forEach(r -> porUnidad.merge(r.idInventario(), r,
                (anterior, actual) -> new Requisito(anterior.idInventario(), anterior.cantidad().add(actual.cantidad()),
                        anterior.codigo(), anterior.nombre())));
        var lotes = persistencia.consultar("SELECT id_lote,cantidad_programada,estado FROM lote_produccion WHERE id_orden=? AND estado<>'CANCELADO' ORDER BY secuencia_lote,id_lote FOR UPDATE",
                (rs, n) -> new Lote(rs.getLong("id_lote"), rs.getBigDecimal("cantidad_programada"), rs.getString("estado")), idOrden);
        List<Lote> segmentos = lotes.isEmpty() ? List.of(new Lote(null, op.programada(), "PROGRAMADO")) : lotes;
        Map<Long, InventarioStock> stockPorMaterial = new TreeMap<>();
        List<String> faltantes = new ArrayList<>();
        for (var material : porUnidad.entrySet()) {
            Requisito requisito = material.getValue();
            BigDecimal requeridoTotal = segmentos.stream()
                    .map(lote -> requisito.cantidad().multiply(lote.cantidad()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            InventarioStock stock = persistencia.consultar("SELECT StockActual,activo FROM inventario WHERE id_inventario=? FOR UPDATE",
                    (rs, n) -> new InventarioStock(rs.getBigDecimal("StockActual"), rs.getBoolean("activo")), material.getKey())
                    .stream().findFirst().orElse(null);
            if (stock == null) {
                faltantes.add("? " + nombreMaterial(requisito) + ": no existe en el inventario.");
            } else if (!stock.activo()) {
                faltantes.add("? " + nombreMaterial(requisito) + ": art?culo inactivo.");
            } else {
                stockPorMaterial.put(material.getKey(), stock);
                if (stock.cantidad().compareTo(requeridoTotal) < 0) {
                    BigDecimal faltante = requeridoTotal.subtract(stock.cantidad());
                    faltantes.add("? " + nombreMaterial(requisito) + ": disponible " + stock.cantidad()
                            + ", requerido " + requeridoTotal + ", faltan " + faltante + ".");
                }
            }
        }
        if (!faltantes.isEmpty()) {
            throw new ConflictoNegocioException("No se puede iniciar la OP " + idOrden
                    + ". Revisa estos materiales:\n" + String.join("\n", faltantes));
        }

        List<MaterialConsumido> resumen = new ArrayList<>();
        for (Lote lote : segmentos)
            for (var material : porUnidad.entrySet()) {
                Requisito requisito = material.getValue();
                BigDecimal solicitado = requisito.cantidad().multiply(lote.cantidad());
                InventarioStock stock = stockPorMaterial.get(material.getKey());
                BigDecimal saldo = stock.cantidad().subtract(solicitado);
                persistencia.ejecutar("UPDATE inventario SET StockActual=?,version=version+1 WHERE id_inventario=?", saldo, material.getKey());
                stockPorMaterial.put(material.getKey(), new InventarioStock(saldo, true));
                String clave = "OP:" + idOrden + ":LOTE:" + (lote.id() == null ? "0" : lote.id()) + ":INV:" + material.getKey();
                persistencia.ejecutar("INSERT INTO registro_inv(id_inventario,id_lote,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_orden_produccion,referencia,clave_idempotencia,observacion) VALUES(?,?,'SALIDA_PRODUCCION',?,?,?,?,?,?,?)",
                        material.getKey(), lote.id(), solicitado, solicitado, saldo, idOrden, "OP-" + idOrden, clave, "Consumo de materiales al iniciar producci?n.");
                resumen.add(new MaterialConsumido(material.getKey(), lote.id(), solicitado, saldo));
            }
        persistencia.ejecutar("UPDATE orden_produccion SET estado='EN_PROCESO',fecha_inicio=COALESCE(fecha_inicio,?) WHERE id_orden=?", LocalDate.now(ZONA), idOrden);
        persistencia.ejecutar("UPDATE pedido SET estado='EN_PRODUCCION' WHERE estado='REGISTRADO' AND id_pedido IN (SELECT pd.id_pedido FROM asignacion_op_pedido a JOIN pedido_detalle pd ON pd.id_detalle=a.id_detalle WHERE a.id_orden=?)", idOrden);
        if (op.idMaestra() != null)
            persistencia.ejecutar("UPDATE orden_maestra_produccion SET estado='EN_PROCESO' WHERE id_orden_maestra=? AND estado='PROGRAMADA'", op.idMaestra());
        if (!lotes.isEmpty())
            persistencia.ejecutar("UPDATE lote_produccion SET estado='EN_PROCESO',fecha_inicio=COALESCE(fecha_inicio,?) WHERE id_orden=? AND estado='PROGRAMADO'", LocalDateTime.now(ZONA), idOrden);
        return new InicioVista(idOrden, false, List.copyOf(resumen));
    }

    @Transactional
    public AvanceVista registrar(Long idOrden, Avance comando) {
        validar(comando);
        String etapa = comando.etapa().trim().toUpperCase(Locale.ROOT);
        Orden op = ordenBloqueada(idOrden);
        if (!"EN_PROCESO".equals(op.estado()))
            throw new ConflictoNegocioException("Primero inicia la OP y descuenta sus materiales.");
        Integer lotesProgramados = persistencia.escalar("SELECT COUNT(*) FROM lote_produccion WHERE id_orden=?", Integer.class, idOrden);
        if (lotesProgramados != null && lotesProgramados > 0 && comando.idLote() == null)
            throw new ConflictoNegocioException("Esta OP estÃ¡ dividida en lotes; cada avance debe indicar el lote correspondiente.");
        Lote lote = null;
        if (comando.idLote() != null) {
            lote = persistencia.consultar("SELECT id_lote,cantidad_programada,estado FROM lote_produccion WHERE id_lote=? AND id_orden=? FOR UPDATE", (rs, n) -> new Lote(rs.getLong("id_lote"), rs.getBigDecimal("cantidad_programada"), rs.getString("estado")), comando.idLote(), idOrden).stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("El lote no pertenece a esta OP."));
            if ("CANCELADO".equalsIgnoreCase(lote.estado())) throw new ConflictoNegocioException("El lote fue liberado al retirar su PMP y no admite nuevos avances.");
        }
        if (comando.idTrabajador() != null && !existe("SELECT COUNT(*) FROM trabajador WHERE id_trabajador=? AND activo=TRUE", comando.idTrabajador()))
            throw new RecursoNoEncontradoException("No existe un trabajador activo con ese id.");
        var repetido = persistencia.consultar("SELECT id_registro_prod_hab,id_orden,id_lote,etapa,cantidad_procesada,id_detalle_pedido FROM registro_prod_hab WHERE clave_idempotencia=?",
                (rs, n) -> new AvancePrevio(rs.getLong("id_registro_prod_hab"), rs.getLong("id_orden"), rs.getObject("id_lote", Long.class), rs.getString("etapa"), rs.getBigDecimal("cantidad_procesada"), rs.getObject("id_detalle_pedido", Long.class)), comando.claveIdempotencia().trim()).stream().findFirst();
        if (repetido.isPresent()) {
            AvancePrevio r = repetido.get();
            if (r.idOrden() == idOrden && Objects.equals(r.idLote(), comando.idLote()) && r.etapa().equals(etapa) && Objects.equals(r.idDetallePedido(), comando.idDetallePedido()) && r.cantidad().compareTo(comando.cantidad()) == 0)
                return new AvanceVista(r.id(), idOrden, comando.idLote(), etapa, comando.cantidad(), true);
            throw new ConflictoNegocioException("La clave de idempotencia ya identifica otro avance.");
        }
        BigDecimal limite = lote == null ? op.programada() : lote.cantidad();
        BigDecimal acumulado = persistencia.escalar("SELECT COALESCE(SUM(cantidad_procesada),0) FROM registro_prod_hab WHERE id_orden=? AND etapa=? AND activo=TRUE AND " + (comando.idLote() == null ? "id_lote IS NULL" : "id_lote=?"), BigDecimal.class, comando.idLote() == null ? new Object[]{idOrden, etapa} : new Object[]{idOrden, etapa, comando.idLote()});
        if (acumulado.add(comando.cantidad()).compareTo(limite) > 0)
            throw new ConflictoNegocioException("El avance supera la cantidad programada para esta etapa/lote.");
        if ("SOLDADURA".equals(etapa)) {
            BigDecimal mecanizado = avanceAcumulado(idOrden, comando.idLote(), "MECANIZADO");
            if (mecanizado.subtract(avanceAcumulado(idOrden, comando.idLote(), "SOLDADURA")).compareTo(comando.cantidad()) < 0)
                throw new ConflictoNegocioException("Mecanizado aÃºn no ha entregado suficientes piezas para este avance de soldadura.");
        }
        if ("PINTURA".equals(etapa)) {
            BigDecimal soldadoPendiente = avanceAcumulado(idOrden, comando.idLote(), "SOLDADURA").subtract(avanceAcumulado(idOrden, comando.idLote(), "PINTURA"));
            if (soldadoPendiente.compareTo(comando.cantidad()) < 0)
                throw new ConflictoNegocioException("Soldadura aÃºn no ha entregado suficientes piezas para este avance de pintura.");
        }
        if ("ENSAMBLAJE".equals(etapa)) validarLineaEnsamblaje(idOrden, comando);
        List<String> origenes = origenes(etapa);
        for (String origen : origenes) {
            BigDecimal disponible = saldo(op.idProducto(), idOrden, comando.idLote(), origen, true);
            if (disponible.compareTo(comando.cantidad()) < 0)
                throw new ConflictoNegocioException("No hay suficiente producto en proceso en " + origen + " para avanzar a " + etapa + ". Disponible: " + disponible + ".");
        }
        long idRegistro = insertarRegistroAvance(idOrden, comando.idLote(), etapa, comando);
        int indice = 0;
        for (String origen : origenes) {
            BigDecimal nuevo = saldo(op.idProducto(), idOrden, comando.idLote(), origen, false).subtract(comando.cantidad());
            actualizarSaldo(op.idProducto(), idOrden, comando.idLote(), origen, nuevo);
            movimientoPh(op, idOrden, comando.idLote(), idRegistro, origen, etapa, "SALIDA", comando.cantidad(), nuevo, comando.idTrabajador(), clave(comando.claveIdempotencia(), "S" + (indice++)), comando.observacion());
        }
        switch (etapa) {
            case "HABILITADO" -> {
                BigDecimal saldoHabilitado = saldo(op.idProducto(), idOrden, comando.idLote(), "HABILITADO", false).add(comando.cantidad());
                actualizarSaldo(op.idProducto(), idOrden, comando.idLote(), "HABILITADO", saldoHabilitado);
                movimientoPh(op, idOrden, comando.idLote(), idRegistro, null, "HABILITADO", "ENTRADA", comando.cantidad(), saldoHabilitado, comando.idTrabajador(), clave(comando.claveIdempotencia(), "E"), comando.observacion());
            }
            case "PINTURA" -> {
                consumirMaterialesPintura(op, idOrden, idRegistro, comando);
                registrarEntradaEt(op, idOrden, comando.idLote(), idRegistro, comando);
            }
            case "ENSAMBLAJE" -> {
                retirarEt(op, idOrden, comando.idLote(), idRegistro, comando);
                consumirComponentesEnsamblaje(op, idOrden, idRegistro, comando);
                registrarEntradaPt(op, idOrden, comando.idLote(), idRegistro, comando);
                if (cantidadAsignada(op.id(), null).signum() == 0 && avanceTotalOrden(idOrden, "ENSAMBLAJE").compareTo(op.programada()) >= 0) {
                    persistencia.ejecutar("UPDATE orden_produccion SET estado='COMPLETADA' WHERE id_orden=?", idOrden);
                    completarMaestraSiCorresponde(op.idMaestra());
                }
            }
            case "DESPACHO" -> {
                retirarPtPedido(op, idOrden, comando.idLote(), idRegistro, comando);
                actualizarDetallePedido(idRegistro);
                BigDecimal entregada = op.entregada().add(comando.cantidad());
                BigDecimal demanda = cantidadAsignada(op.id(), null);
                String estado = entregada.compareTo(demanda) >= 0 ? "COMPLETADA" : "EN_PROCESO";
                persistencia.ejecutar("UPDATE orden_produccion SET cantidad_entregada=?,estado=? WHERE id_orden=?", entregada, estado, idOrden);
                if ("COMPLETADA".equals(estado)) completarMaestraSiCorresponde(op.idMaestra());
            }
            case "MECANIZADO", "SOLDADURA" -> { /* Flujo directo entre Ã¡reas; no genera saldo de inventario. */ }
        }
        if ("ENSAMBLAJE".equals(etapa) && comando.idLote() != null) {
            BigDecimal producida = persistencia.escalar("SELECT COALESCE(SUM(cantidad_procesada),0) FROM registro_prod_hab WHERE id_lote=? AND etapa='ENSAMBLAJE' AND activo=TRUE", BigDecimal.class, comando.idLote());
            persistencia.ejecutar("UPDATE lote_produccion SET cantidad_producida=?,estado=? WHERE id_lote=?", producida, producida.compareTo(lote.cantidad()) >= 0 ? "COMPLETADO" : "EN_PROCESO", comando.idLote());
        }
        return new AvanceVista(idRegistro, idOrden, comando.idLote(), etapa, comando.cantidad(), false);
    }

    @Transactional(readOnly = true)
    public List<AvanceVista> listar(Long idOrden) {
        if (!existe("SELECT COUNT(*) FROM orden_produccion WHERE id_orden=?", idOrden))
            throw new RecursoNoEncontradoException("No existe OP con id " + idOrden + ".");
        return persistencia.consultar("SELECT id_registro_prod_hab,id_orden,id_lote,etapa,cantidad_procesada FROM registro_prod_hab WHERE id_orden=? AND activo=TRUE ORDER BY fecha,id_registro_prod_hab", (rs, n) -> new AvanceVista(rs.getLong("id_registro_prod_hab"), rs.getLong("id_orden"), rs.getObject("id_lote", Long.class), rs.getString("etapa"), rs.getBigDecimal("cantidad_procesada"), false), idOrden);
    }

    private void actualizarDetallePedido(long idRegistro) {
        List<Asignacion> despachos = persistencia.consultar("SELECT id_detalle_pedido,cantidad_aplicada FROM registro_inv_pt WHERE id_registro_prod_hab=? AND tipo='SALIDA_DESPACHO' ORDER BY id_detalle_pedido", (rs, n) -> new Asignacion(rs.getLong("id_detalle_pedido"), rs.getBigDecimal("cantidad_aplicada")), idRegistro);
        Set<Long> pedidosTocados = new HashSet<>();
        if (despachos.isEmpty())
            throw new ConflictoNegocioException("El despacho no generÃ³ movimientos de salida vinculados a lÃ­neas del pedido.");
        for (var despacho : despachos) {
            int actualizados = persistencia.ejecutar("UPDATE pedido_detalle SET cantidad_atendida=cantidad_atendida+? WHERE id_detalle=? AND activo=TRUE AND cantidad_atendida+?<=cantidad", despacho.cantidad(), despacho.idDetalle(), despacho.cantidad());
            if (actualizados != 1)
                throw new ConflictoNegocioException("La entrega excederÃ­a la cantidad pendiente de la lÃ­nea de pedido " + despacho.idDetalle() + ".");
            Long idPedido = persistencia.escalar("SELECT id_pedido FROM pedido_detalle WHERE id_detalle=?", Long.class, despacho.idDetalle());
            if (idPedido != null) pedidosTocados.add(idPedido);
        }
        for (Long idPedido : pedidosTocados) actualizarEstadoPedido(idPedido);
    }

    private void actualizarEstadoPedido(Long idPedido) {
        EstadoLineas estado = persistencia.consultar("SELECT COUNT(*) total,SUM(CASE WHEN cantidad_atendida>0 THEN 1 ELSE 0 END) iniciadas,SUM(CASE WHEN cantidad_atendida>=cantidad THEN 1 ELSE 0 END) completas FROM pedido_detalle WHERE id_pedido=? AND activo=TRUE",
                (rs, n) -> new EstadoLineas(rs.getInt("total"), rs.getInt("iniciadas"), rs.getInt("completas")), idPedido).stream().findFirst().orElse(new EstadoLineas(0, 0, 0));
        String nuevo = estadoPedido(estado.total(), estado.iniciadas(), estado.completas());
        persistencia.ejecutar("UPDATE pedido SET estado=? WHERE id_pedido=?", nuevo, idPedido);
    }

    private void registrarEntradaEt(Orden op, Long idOrden, Long idLote, long idRegistro, Avance c) {
        BigDecimal saldo = saldoEt(op.idProducto(), idOrden, idLote, true).add(c.cantidad());
        persistencia.ejecutar("INSERT INTO inventario_et(id_producto,id_orden,id_lote,cantidad) VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE cantidad=cantidad+VALUES(cantidad)", op.idProducto(), idOrden, idLote, c.cantidad());
        persistencia.ejecutar("INSERT INTO registro_inv_et(id_producto,id_orden,id_lote,id_registro_prod_hab,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_trabajador,clave_idempotencia,referencia,observacion) VALUES(?,?,?,?,'ENTRADA_PINTURA',?,?,?,?,?,?,?)",
                op.idProducto(), idOrden, idLote, idRegistro, c.cantidad(), c.cantidad(), saldo, c.idTrabajador(), clave(c.claveIdempotencia(), "ET-IN"), "OP-" + idOrden, c.observacion());
    }

    private void retirarEt(Orden op, Long idOrden, Long idLote, long idRegistro, Avance c) {
        BigDecimal anterior = saldoEt(op.idProducto(), idOrden, idLote, true);
        if (anterior.compareTo(c.cantidad()) < 0) throw new ConflictoNegocioException("La estructura terminada disponible en E.T. no alcanza para este ensamblaje.");
        BigDecimal saldo = anterior.subtract(c.cantidad());
        actualizarEt(op.idProducto(), idOrden, idLote, saldo);
        persistencia.ejecutar("INSERT INTO registro_inv_et(id_producto,id_orden,id_lote,id_registro_prod_hab,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_trabajador,clave_idempotencia,referencia,observacion) VALUES(?,?,?,?,'SALIDA_ENSAMBLE',?,?,?,?,?,?,?)",
                op.idProducto(), idOrden, idLote, idRegistro, c.cantidad(), c.cantidad(), saldo, c.idTrabajador(), clave(c.claveIdempotencia(), "ET-OUT"), "OP-" + idOrden, c.observacion());
    }

    private BigDecimal saldoEt(Long producto, Long orden, Long lote, boolean bloquear) {
        String sql = "SELECT cantidad FROM inventario_et WHERE id_producto=? AND id_orden=? AND " + (lote == null ? "id_lote IS NULL" : "id_lote=?") + (bloquear ? " FOR UPDATE" : "");
        Object[] args = lote == null ? new Object[]{producto, orden} : new Object[]{producto, orden, lote};
        return persistencia.consultar(sql, (rs, n) -> rs.getBigDecimal(1), args).stream().findFirst().orElse(BigDecimal.ZERO);
    }

    private void actualizarEt(Long producto, Long orden, Long lote, BigDecimal cantidad) {
        int n = persistencia.ejecutar("UPDATE inventario_et SET cantidad=? WHERE id_producto=? AND id_orden=? AND " + (lote == null ? "id_lote IS NULL" : "id_lote=?"), lote == null ? new Object[]{cantidad, producto, orden} : new Object[]{cantidad, producto, orden, lote});
        if (n == 0) persistencia.ejecutar("INSERT INTO inventario_et(id_producto,id_orden,id_lote,cantidad) VALUES(?,?,?,?)", producto, orden, lote, cantidad);
    }

    private void consumirComponentesEnsamblaje(Orden op, Long idOrden, long idRegistro, Avance c) {
        boolean configurado = c.idDetallePedido() != null && Boolean.TRUE.equals(persistencia.escalar("SELECT configuracion_ensamblaje_definida FROM pedido_detalle WHERE id_detalle=?", Boolean.class, c.idDetallePedido()));
        boolean llevaComponentes = c.idDetallePedido() != null && Boolean.TRUE.equals(persistencia.escalar("SELECT lleva_componentes_ensamblaje FROM pedido_detalle WHERE id_detalle=?", Boolean.class, c.idDetallePedido()));
        List<RequisitoEnsamblaje> componentes = configurado
                ? (llevaComponentes ? persistencia.consultar("SELECT id_inventario,cantidad_por_unidad FROM pedido_detalle_componente_ensamblaje WHERE id_detalle_pedido=? ORDER BY id_inventario FOR UPDATE",
                    (rs, n) -> new RequisitoEnsamblaje(rs.getLong("id_inventario"), rs.getBigDecimal("cantidad_por_unidad")), c.idDetallePedido()) : List.of())
                : persistencia.consultar("SELECT id_inventario,cantidad_por_unidad FROM producto_ensamblaje_detalle WHERE id_producto=? AND activo=TRUE ORDER BY id_inventario FOR UPDATE",
                    (rs, n) -> new RequisitoEnsamblaje(rs.getLong("id_inventario"), rs.getBigDecimal("cantidad_por_unidad")), op.idProducto());
        Map<Long, BigDecimal> cantidadesPorComponente = new TreeMap<>();
        componentes.forEach(componente -> cantidadesPorComponente.merge(componente.id(), componente.cantidad(), BigDecimal::add));
        for (var componente : cantidadesPorComponente.entrySet()) {
            BigDecimal cantidad = componente.getValue().multiply(c.cantidad());
            inventarioEnsamblaje.consumirPorProduccion(componente.getKey(), idOrden, c.idLote(), cantidad, clave(c.claveIdempotencia(), "ENS:" + componente.getKey()), idRegistro);
        }
    }

    private void consumirMaterialesPintura(Orden op, Long idOrden, long idRegistro, Avance c) {
        var insumos = persistencia.consultar("SELECT d.id_inventario,d.Cantidad_Usada,i.Codigo_Inv,i.Nombre FROM producto_detalle d JOIN inventario i ON i.id_inventario=d.id_inventario WHERE d.id_producto=? AND d.activo=TRUE AND UPPER(i.TIP_INV)='PINTURA' ORDER BY d.id_inventario FOR UPDATE",
                (rs,n)->new Requisito(rs.getLong("id_inventario"),rs.getBigDecimal("Cantidad_Usada"),rs.getString("Codigo_Inv"),rs.getString("Nombre")),op.idProducto());
        Map<Long, Requisito> agrupados = new TreeMap<>();
        insumos.forEach(r->agrupados.merge(r.idInventario(),r,(a,b)->new Requisito(a.idInventario(),a.cantidad().add(b.cantidad()),a.codigo(),a.nombre())));
        for (Requisito insumo : agrupados.values()) {
            BigDecimal solicitada=insumo.cantidad().multiply(c.cantidad());
            consumirInventarioPorEtapa(insumo,idOrden,c.idLote(),idRegistro,solicitada,clave(c.claveIdempotencia(),"PINT:"+insumo.idInventario()),"CONSUMO_PINTURA",c.observacion());
        }
    }

    private void consumirInventarioPorEtapa(Requisito item, Long idOrden, Long idLote, Long idRegistro,
                                             BigDecimal cantidad, String clave, String tipo, String observacion) {
        var stock=persistencia.consultar("SELECT StockActual,activo FROM inventario WHERE id_inventario=? FOR UPDATE",
                (rs,n)->new InventarioStock(rs.getBigDecimal("StockActual"),rs.getBoolean("activo")),item.idInventario()).stream().findFirst()
                .orElseThrow(()->new RecursoNoEncontradoException("No existe insumo de producciÃƒÂ³n " + item.codigo() + "."));
        if(!stock.activo()) throw new ConflictoNegocioException("El insumo " + item.codigo() + " estÃƒÂ¡ inactivo.");
        if(stock.cantidad().compareTo(cantidad)<0) throw new ConflictoNegocioException("Stock insuficiente de " + item.codigo() + " (" + item.nombre() + "). Disponible: " + stock.cantidad() + ", requerido: " + cantidad + ".");
        BigDecimal saldo=stock.cantidad().subtract(cantidad);
        persistencia.ejecutar("UPDATE inventario SET StockActual=?,version=version+1 WHERE id_inventario=?",saldo,item.idInventario());
        persistencia.ejecutar("INSERT INTO registro_inv(id_inventario,id_lote,id_registro_prod_hab,fecha_movimiento,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_orden_produccion,referencia,clave_idempotencia,observacion) VALUES(?,?,?, ?,?,?,?,?,?,?,?,?)",
                item.idInventario(),idLote,idRegistro,LocalDateTime.now(ZONA),tipo,cantidad,cantidad,saldo,idOrden,"OP-"+idOrden,clave,observacion);
    }

    private void validarLineaEnsamblaje(Long idOrden, Avance c) {
        List<Asignacion> asignadas = c.idLote() == null
                ? persistencia.consultar("SELECT id_detalle,cantidad_asignada FROM asignacion_op_pedido WHERE id_orden=? ORDER BY id_detalle", (r,n)->new Asignacion(r.getLong("id_detalle"),r.getBigDecimal("cantidad_asignada")), idOrden)
                : persistencia.consultar("SELECT id_detalle,cantidad_asignada FROM asignacion_lote_pedido WHERE id_lote=? ORDER BY id_detalle", (r,n)->new Asignacion(r.getLong("id_detalle"),r.getBigDecimal("cantidad_asignada")), c.idLote());
        if (asignadas.isEmpty()) { if (c.idDetallePedido()!=null) throw new ConflictoNegocioException("Esta OP no tiene lÃ­neas de pedido asignadas."); return; }
        if (c.idDetallePedido()==null) throw new ConflictoNegocioException("Selecciona la configuraciÃ³n de pedido que estÃ¡s ensamblando.");
        Asignacion destino=asignadas.stream().filter(a->a.idDetalle().equals(c.idDetallePedido())).findFirst().orElseThrow(()->new ConflictoNegocioException("La configuraciÃ³n seleccionada no estÃ¡ asignada a esta OP/lote."));
        String loteFiltro=c.idLote()==null?"id_lote IS NULL":"id_lote=?";
        BigDecimal ya=persistencia.escalar("SELECT COALESCE(SUM(cantidad_procesada),0) FROM registro_prod_hab WHERE id_orden=? AND id_detalle_pedido=? AND etapa='ENSAMBLAJE' AND activo=TRUE AND "+loteFiltro,BigDecimal.class,c.idLote()==null?new Object[]{idOrden,c.idDetallePedido()}:new Object[]{idOrden,c.idDetallePedido(),c.idLote()});
        if(ya.add(c.cantidad()).compareTo(destino.cantidad())>0) throw new ConflictoNegocioException("El avance supera la cantidad asignada a esta configuraciÃ³n.");
    }

    private void registrarEntradaPt(Orden op, Long idOrden, Long idLote, long idRegistro, Avance c) {
        if (c.idDetallePedido()!=null) {
            registrarMovimientoPt(op.idProducto(),idOrden,idLote,c.idDetallePedido(),idRegistro,"ENTRADA_ENSAMBLE",c.cantidad(),c,"PT-DET:"+c.idDetallePedido());
            return;
        }
        List<Asignacion> destinos = idLote == null
                ? persistencia.consultar("SELECT id_detalle,cantidad_asignada FROM asignacion_op_pedido WHERE id_orden=? ORDER BY id_detalle", (rs, n) -> new Asignacion(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), idOrden)
                : persistencia.consultar("SELECT id_detalle,cantidad_asignada FROM asignacion_lote_pedido WHERE id_lote=? ORDER BY id_detalle", (rs, n) -> new Asignacion(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), idLote);
        BigDecimal totalProcesado = avanceAcumulado(idOrden, idLote, "ENSAMBLAJE");
        BigDecimal inicio = totalProcesado.subtract(c.cantidad()).max(BigDecimal.ZERO), fin = totalProcesado;
        BigDecimal cursor = BigDecimal.ZERO, reservado = BigDecimal.ZERO;
        for (Asignacion destino : destinos) {
            BigDecimal techo = cursor.add(destino.cantidad());
            BigDecimal parte = fin.min(techo).subtract(inicio.max(cursor)).max(BigDecimal.ZERO);
            if (parte.signum() > 0) {
                registrarMovimientoPt(op.idProducto(), idOrden, idLote, destino.idDetalle(), idRegistro, "ENTRADA_ENSAMBLE", parte, c, "PT-DET:" + destino.idDetalle());
                reservado = reservado.add(parte);
            }
            cursor = techo;
        }
        BigDecimal entradaStock = c.cantidad().subtract(reservado);
        if (entradaStock.signum() > 0) registrarMovimientoPt(op.idProducto(), idOrden, idLote, null, idRegistro, "ENTRADA_ENSAMBLE", entradaStock, c, "PT-STOCK");
    }

    private BigDecimal avanceAcumulado(Long idOrden, Long idLote, String etapa) {
        String sql = "SELECT COALESCE(SUM(cantidad_procesada),0) FROM registro_prod_hab WHERE id_orden=? AND etapa=? AND activo=TRUE AND " + (idLote == null ? "id_lote IS NULL" : "id_lote=?");
        return persistencia.escalar(sql, BigDecimal.class, idLote == null ? new Object[]{idOrden, etapa} : new Object[]{idOrden, etapa, idLote});
    }

    private BigDecimal avanceTotalOrden(Long idOrden, String etapa) {
        return persistencia.escalar("SELECT COALESCE(SUM(cantidad_procesada),0) FROM registro_prod_hab WHERE id_orden=? AND etapa=? AND activo=TRUE", BigDecimal.class, idOrden, etapa);
    }

    private void registrarMovimientoPt(Long producto, Long orden, Long lote, Long detalle, long idRegistro, String tipo, BigDecimal cantidad, Avance c, String sufijo) {
        persistencia.ejecutar("INSERT INTO inventario_pt(id_producto,id_orden,id_lote,id_detalle_pedido,cantidad) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE cantidad=cantidad+VALUES(cantidad)", producto, orden, lote, detalle, cantidad);
        String sql = "SELECT cantidad FROM inventario_pt WHERE id_producto=? AND id_orden=? AND " + (lote == null ? "id_lote IS NULL" : "id_lote=?") + " AND " + (detalle == null ? "id_detalle_pedido IS NULL" : "id_detalle_pedido=?");
        Object[] args = detalle == null ? (lote == null ? new Object[]{producto, orden} : new Object[]{producto, orden, lote}) : (lote == null ? new Object[]{producto, orden, detalle} : new Object[]{producto, orden, lote, detalle});
        BigDecimal saldo = persistencia.escalar(sql, BigDecimal.class, args);
        persistencia.ejecutar("INSERT INTO registro_inv_pt(id_producto,id_orden,id_lote,id_detalle_pedido,id_registro_prod_hab,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_trabajador,clave_idempotencia,referencia,observacion) VALUES(?,?,?,?,?, ?,?,?,?,?,?,?,?)",
                producto, orden, lote, detalle, idRegistro, tipo, cantidad, cantidad, saldo, c.idTrabajador(), clave(c.claveIdempotencia(), sufijo), "OP-" + orden, c.observacion());
    }

    private void retirarPtPedido(Orden op, Long idOrden, Long idLote, long idRegistro, Avance c) {
        List<Asignacion> destinos = idLote == null
                ? persistencia.consultar("SELECT id_detalle,cantidad_asignada FROM asignacion_op_pedido WHERE id_orden=? ORDER BY id_detalle", (rs, n) -> new Asignacion(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), idOrden)
                : persistencia.consultar("SELECT id_detalle,cantidad_asignada FROM asignacion_lote_pedido WHERE id_lote=? ORDER BY id_detalle", (rs, n) -> new Asignacion(rs.getLong("id_detalle"), rs.getBigDecimal("cantidad_asignada")), idLote);
        String filtroDespachoLote = idLote == null ? "id_lote IS NULL" : "id_lote=?";
        BigDecimal inicio = persistencia.escalar("SELECT COALESCE(SUM(cantidad_aplicada),0) FROM registro_inv_pt WHERE id_orden=? AND tipo='SALIDA_DESPACHO' AND " + filtroDespachoLote, BigDecimal.class,
                idLote == null ? new Object[]{idOrden} : new Object[]{idOrden, idLote});
        BigDecimal fin = inicio.add(c.cantidad());
        BigDecimal cursor = BigDecimal.ZERO, aplicado = BigDecimal.ZERO;
        for (Asignacion destino : destinos) {
            BigDecimal techo = cursor.add(destino.cantidad());
            BigDecimal parte = fin.min(techo).subtract(inicio.max(cursor)).max(BigDecimal.ZERO);
            if (parte.signum() > 0) {
                String filtroLote = idLote == null ? "id_lote IS NULL" : "id_lote=?";
                String sql = "SELECT cantidad FROM inventario_pt WHERE id_producto=? AND id_orden=? AND " + filtroLote + " AND id_detalle_pedido=? FOR UPDATE";
                Object[] args = idLote == null ? new Object[]{op.idProducto(), idOrden, destino.idDetalle()} : new Object[]{op.idProducto(), idOrden, idLote, destino.idDetalle()};
                BigDecimal previo = persistencia.escalar(sql, BigDecimal.class, args);
                if (previo == null || previo.compareTo(parte) < 0) throw new ConflictoNegocioException("No hay P.T. reservado suficiente para la linea de pedido " + destino.idDetalle() + ".");
                BigDecimal saldo = previo.subtract(parte);
                persistencia.ejecutar("UPDATE inventario_pt SET cantidad=? WHERE id_producto=? AND id_orden=? AND " + filtroLote + " AND id_detalle_pedido=?", idLote == null ? new Object[]{saldo, op.idProducto(), idOrden, destino.idDetalle()} : new Object[]{saldo, op.idProducto(), idOrden, idLote, destino.idDetalle()});
                persistencia.ejecutar("INSERT INTO registro_inv_pt(id_producto,id_orden,id_lote,id_detalle_pedido,id_registro_prod_hab,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_trabajador,clave_idempotencia,referencia,observacion) VALUES(?,?,?,?,?,'SALIDA_DESPACHO',?,?,?,?,?,?,?)",
                        op.idProducto(), idOrden, idLote, destino.idDetalle(), idRegistro, parte, parte, saldo, c.idTrabajador(), clave(c.claveIdempotencia(), "PT-OUT:" + destino.idDetalle()), "OP-" + idOrden, c.observacion());
                aplicado = aplicado.add(parte);
            }
            cursor = techo;
        }
        if (aplicado.compareTo(c.cantidad()) != 0) throw new ConflictoNegocioException("El despacho supera la cantidad reservada para pedidos; el stock libre no se despacha como pedido.");
    }

    private BigDecimal cantidadAsignada(Long idOrden, Long idLote) {
        String sql = idLote == null ? "SELECT COALESCE(SUM(cantidad_asignada),0) FROM asignacion_op_pedido WHERE id_orden=?" : "SELECT COALESCE(SUM(cantidad_asignada),0) FROM asignacion_lote_pedido WHERE id_lote=?";
        return persistencia.escalar(sql, BigDecimal.class, idLote == null ? new Object[]{idOrden} : new Object[]{idLote});
    }

    private void completarMaestraSiCorresponde(Long idMaestra) {
        if (idMaestra != null && persistencia.escalar("SELECT COUNT(*) FROM orden_produccion WHERE id_orden_maestra=? AND activo=TRUE AND estado<>'COMPLETADA'", Integer.class, idMaestra) == 0)
            persistencia.ejecutar("UPDATE orden_maestra_produccion SET estado='COMPLETADA' WHERE id_orden_maestra=?", idMaestra);
    }

    private long insertarRegistroAvance(Long idOrden, Long idLote, String etapa, Avance c) {
        return persistencia.insertar("INSERT INTO registro_prod_hab(id_orden,id_lote,id_detalle_pedido,clave_idempotencia,fecha,etapa,area,cantidad_procesada,id_trabajador,horas,observacion) VALUES(?,?,?,?,?,?,?,?,?,?,?)", idOrden, idLote, "ENSAMBLAJE".equals(etapa) ? c.idDetallePedido() : null, c.claveIdempotencia().trim(), LocalDateTime.now(ZONA), etapa, etapa, c.cantidad(), c.idTrabajador(), c.horas(), c.observacion());
    }

    private void movimientoPh(Orden op, Long idOrden, Long idLote, long idRegistro, String origen, String destino, String tipo, BigDecimal cantidad, BigDecimal saldo, Long trabajador, String clave, String observacion) {
        persistencia.ejecutar("INSERT INTO registro_inv_ph(id_producto,id_orden,id_lote,id_registro_prod_hab,etapa_origen,etapa_destino,tipo,cantidad_solicitada,cantidad_aplicada,stock_resultante,id_trabajador,clave_idempotencia,observacion) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)", op.idProducto(), idOrden, idLote, idRegistro, origen, destino, tipo, cantidad, cantidad, saldo, trabajador, clave, observacion);
    }

    private BigDecimal saldo(Long producto, Long orden, Long lote, String etapa, boolean bloquear) {
        String sql = "SELECT cantidad FROM inventario_ph WHERE id_producto=? AND id_orden=? AND " + (lote == null ? "id_lote IS NULL" : "id_lote=?") + " AND etapa=?" + (bloquear ? " FOR UPDATE" : "");
        Object[] args = lote == null ? new Object[]{producto, orden, etapa} : new Object[]{producto, orden, lote, etapa};
        return persistencia.consultar(sql, (rs, n) -> rs.getBigDecimal(1), args).stream().findFirst().orElse(BigDecimal.ZERO);
    }

    private void actualizarSaldo(Long producto, Long orden, Long lote, String etapa, BigDecimal cantidad) {
        int n = persistencia.ejecutar("UPDATE inventario_ph SET cantidad=? WHERE id_producto=? AND id_orden=? AND " + (lote == null ? "id_lote IS NULL" : "id_lote=?") + " AND etapa=?", lote == null ? new Object[]{cantidad, producto, orden, etapa} : new Object[]{cantidad, producto, orden, lote, etapa});
        if (n == 0)
            persistencia.ejecutar("INSERT INTO inventario_ph(id_producto,id_orden,id_lote,etapa,cantidad) VALUES(?,?,?,?,?)", producto, orden, lote, etapa, cantidad);
    }

    private Orden ordenBloqueada(Long id) {
        return persistencia.consultar("SELECT id_orden,id_orden_maestra,id_producto,cantidad_programada,cantidad_entregada,cantidad_stock,estado FROM orden_produccion WHERE id_orden=? AND activo=TRUE FOR UPDATE", (rs, n) -> new Orden(rs.getLong("id_orden"), rs.getObject("id_orden_maestra", Long.class), rs.getLong("id_producto"), rs.getBigDecimal("cantidad_programada"), rs.getBigDecimal("cantidad_entregada"), rs.getBigDecimal("cantidad_stock"), rs.getString("estado")), id).stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("No existe OP activa con id " + id + "."));
    }

    private boolean existe(String sql, Object arg) {
        Integer n = persistencia.escalar(sql, Integer.class, arg);
        return n != null && n > 0;
    }

    private String clave(String clave, String sufijo) {
        String base = clave.trim();
        String resultado = "E".equals(sufijo) || "S0".equals(sufijo) ? base : base + ":" + sufijo;
        if (resultado.length() <= 80) return resultado;
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(resultado.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format(Locale.ROOT, "%02x", b));
            return resultado.substring(0, 15) + ":" + hex;
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String nombreMaterial(Requisito material) {
        String codigo = Objects.toString(material.codigo(), "").trim();
        String nombre = Objects.toString(material.nombre(), "").trim();
        if (codigo.isEmpty()) return nombre.isEmpty() ? "material de inventario" : nombre;
        return nombre.isEmpty() ? codigo : codigo + " â€” " + nombre;
    }

    private record Orden(Long id, Long idMaestra, Long idProducto, BigDecimal programada, BigDecimal entregada, BigDecimal cantidadStock,
                         String estado) {
    }

    private record Requisito(Long idInventario, BigDecimal cantidad, String codigo, String nombre) {
    }

    private record RequisitoEnsamblaje(Long id, BigDecimal cantidad) {
    }

    private record InventarioStock(BigDecimal cantidad, boolean activo) {
    }

    private record Lote(Long id, BigDecimal cantidad, String estado) {
    }

    private record Asignacion(Long idDetalle, BigDecimal cantidad) {
    }

    private record AvancePrevio(Long id, Long idOrden, Long idLote, String etapa, BigDecimal cantidad, Long idDetallePedido) {
    }

    private record EstadoLineas(int total, int iniciadas, int completas) {
    }

    public record Avance(String etapa, Long idLote, BigDecimal cantidad, Long idTrabajador, BigDecimal horas,
                         String claveIdempotencia, String observacion, Long idDetallePedido) {
        public Avance(String etapa, Long idLote, BigDecimal cantidad, Long idTrabajador, BigDecimal horas, String claveIdempotencia, String observacion) { this(etapa,idLote,cantidad,idTrabajador,horas,claveIdempotencia,observacion,null); }
    }

    public record MaterialConsumido(Long idInventario, Long idLote, BigDecimal cantidad, BigDecimal saldoResultante) {
    }

    public record InicioVista(Long idOrden, boolean repetida, List<MaterialConsumido> materialesConsumidos) {
    }

    public record AvanceVista(Long idRegistro, Long idOrden, Long idLote, String etapa, BigDecimal cantidad,
                              boolean repetido) {
    }
}
