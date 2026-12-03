# Flujo de inventarios de producción HRG

## Regla operativa

La orden de producción mantiene el avance por área y por lote. Solo existen saldos de inventario en tres puntos físicos del flujo: P.H., E.T. y P.T. Mecanizado y Soldadura registran su avance, pero no crean almacenes virtuales.

```text
Habilitación ──► P.H. ──┐
                         ├──► Soldadura ──► Pintura ──► E.T. ──► Ensamblaje ──► P.T. ──► Despacho
Mecanizado ──────────────┘
```

- **P.H. (producto habilitado):** cada avance de Habilitación agrega cantidad a P.H. para su OP y lote. Soldadura solo puede consumir cantidad disponible en P.H. y cantidad ya procesada por Mecanizado. El consumo de P.H. queda en su kardex.
- **Mecanizado:** entrega directamente a Soldadura. Su disponibilidad se controla comparando el acumulado de Mecanizado contra el acumulado de Soldadura del mismo lote; no se crea saldo ni kardex de almacén para esta transferencia.
- **Soldadura:** recibe la rama de Mecanizado y el habilitado consumido desde P.H. El avance queda en el registro de producción. Pintura no puede procesar más unidades que las soldadas pendientes.
- **E.T. (estructura terminada):** cada avance de Pintura ingresa automáticamente a E.T. por producto, OP y lote. Ensamblaje descuenta de E.T. la cantidad procesada.
- **P.T. (producto terminado):** cada avance de Ensamblaje consume los componentes de ensamblaje y crea P.T. La parte asignada a líneas de pedido queda reservada a esas líneas. La producción excedente o planificada para stock queda libre, sin pedido asociado.
- **Despacho:** descuenta P.T. reservado a pedidos y actualiza la cantidad atendida del pedido. No genera una segunda entrada de producto terminado y no permite despachar stock libre como si estuviera asignado a un pedido.

## Plan maestro, OP y lotes

Una OP representa un producto dentro de un plan maestro. Puede consolidar líneas de distintos pedidos y, además, programar una cantidad para stock. Los lotes dividen la fabricación y cada lote distribuye de forma explícita tanto las líneas de pedido como su parte para stock.

El backend valida que:

1. El total de asignaciones de pedido más la cantidad para stock sea la cantidad programada de la OP.
2. La suma de las asignaciones de cada línea entre los lotes coincida exactamente con su asignación a la OP.
3. La suma de producción para stock en los lotes coincida con la cantidad para stock de la OP.
4. No se pueda avanzar más unidades que las programadas, ni saltarse el material/avance disponible de la etapa anterior.
5. Las modificaciones de saldo y su movimiento de kardex se ejecuten en la misma transacción que el avance.

## Tablas y función

| Tabla | Función |
|---|---|
| `inventario_ph` | Saldo P.H. por producto, OP, lote y etapa Habilitación. |
| `registro_inv_ph` | Entradas de Habilitación y salidas de P.H. consumidas al soldar. |
| `inventario_et` | Saldo de estructuras pintadas por producto, OP y lote. |
| `registro_inv_et` | Entrada automática por Pintura y salida automática por Ensamblaje. |
| `inventario_pt` | Saldo terminado por producto, OP, lote y línea de pedido; línea nula representa stock libre. |
| `registro_inv_pt` | Entradas por Ensamblaje y salidas por Despacho, conservando pedido, lote y operario. |
| `registro_prod_hab` | Historial de avance por área, cantidad, OP, lote, trabajador y horas. Se conserva para áreas sin almacén. |
| `asignacion_op_pedido` | Líneas de pedido y cantidades cubiertas por una OP. |
| `asignacion_lote_pedido` | Distribución de esas cantidades por lote. |

Los registros de kardex son históricos: las existencias actuales se consultan en las tablas `inventario_*`; las entradas y salidas, en `registro_inv_*`. Las APIs de lectura E.T./P.T. están bajo `/api/produccion/inventarios/ET` y `/api/produccion/inventarios/PT`, cada una con su ruta `/movimientos`.

## Aplicar el SQL

Para una base ya creada, ejecutar **una sola vez** el archivo `2026-10-13-inventarios-et-pt.sql` sobre `hrg_construmet_v3`, antes de iniciar esta versión del backend. El archivo agrega la cantidad para stock a OP y lotes, y crea inventarios/kardex E.T. y P.T. No se debe ejecutar sobre una base que ya tenga estas columnas y tablas.

Archivo de migración: `database/migrations/2026-10-13-inventarios-et-pt.sql`.
