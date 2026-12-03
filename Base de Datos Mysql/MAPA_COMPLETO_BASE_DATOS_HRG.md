# Mapa completo de la base de datos HRG Construmet

## 1. Fuente y alcance

Este documento describe el modelo definido en `hrg_construmet_consolidada.sql`, ubicado en esta misma carpeta. La base declarada en el SQL es `hrg_construmet_v3`, para MySQL 8, InnoDB, `utf8mb4_spanish_ci`.

El archivo SQL define **28 tablas**. Los IDs principales son `BIGINT UNSIGNED AUTO_INCREMENT`; muchas tablas incluyen `activo`, `version` y marcas de auditoría. Las relaciones declaradas usan `ON DELETE RESTRICT`: MySQL no borra en cascada por sí solo.

Este mapa explica el esquema fuente y las reglas implementadas o previstas por el backend. No certifica que el esquema que está actualmente en Aiven sea idéntico: para certificarlo hay que comparar el SQL con `INFORMATION_SCHEMA` de esa instancia.

## 2. Mapa general de relaciones

Las flechas van desde el registro principal hacia los registros que dependen de él. `1:N` significa un padre con muchos hijos; `N:M` significa muchos a muchos mediante una tabla intermedia.

### Comercial y compras

```mermaid
erDiagram
  CLIENTE ||--o{ PEDIDO : realiza
  PEDIDO ||--o{ PEDIDO_DETALLE : contiene
  PRODUCTO ||--o{ PEDIDO_DETALLE : se_vende_en
  PEDIDO ||--o{ ORDEN_COMPRA : puede_abastecer
  PROVEEDOR ||--o{ ORDEN_COMPRA : recibe
  ORDEN_COMPRA ||--o{ DETALLE_ORDEN_COMPRA : solicita
  INVENTARIO ||--o{ DETALLE_ORDEN_COMPRA : material
  INVENTARIO_ENSAMBLAJE ||--o{ DETALLE_ORDEN_COMPRA : componente
  DETALLE_ORDEN_COMPRA ||--o{ COMPRAS : recibe_en_entregas
  PROVEEDOR ||--o{ COMPRAS : proveedor_de_recepcion
  COMPRAS ||--o{ REGISTRO_INV : movimiento_de_almacen
  COMPRAS ||--o{ REGISTRO_INV_ENSAMBLAJE : movimiento_de_ensamblaje
```

`orden_compra.id_pedido` puede ser `NULL`: así se representa una compra para reponer stock sin pedido de cliente. Un pedido admite varias órdenes de compra y cada orden de compra pertenece a un proveedor. Las recepciones parciales se guardan como filas separadas de `compras` relacionadas con la línea solicitada.

### Catálogo y existencias

```mermaid
erDiagram
  INVENTARIO o|--o| PRODUCTO : stock_producto_terminado
  PRODUCTO ||--o{ PRODUCTO_DETALLE : BOM_materiales
  INVENTARIO ||--o{ PRODUCTO_DETALLE : material_de_BOM
  PRODUCTO ||--o{ PRODUCTO_ENSAMBLAJE_DETALLE : BOM_ensamblaje
  INVENTARIO_ENSAMBLAJE ||--o{ PRODUCTO_ENSAMBLAJE_DETALLE : motor_o_componente
  PRODUCTO ||--o| TIEMPO_PRODUCTO : tiempos_estandar
  INVENTARIO ||--o{ REGISTRO_INV : kardex
  INVENTARIO_ENSAMBLAJE ||--o{ REGISTRO_INV_ENSAMBLAJE : kardex
```

Hay dos vínculos de producto a inventario con funciones diferentes:

- `producto.id_inventario` es opcional y único: enlaza un producto terminado con el artículo donde se guarda su stock.
- `producto_detalle.id_inventario` es obligatorio: dice qué material de almacén usa una unidad fabricada. El backend lo consulta para consumir materiales de una OP.
- Los motores, motorreductores y otros componentes tienen inventario separado en `inventario_ensamblaje` y su BOM propio.

Por eso eliminar una de estas relaciones no equivale a quitar una columna visual. El backend actual utiliza el vínculo de producto terminado para registrar entradas de producción y el BOM para calcular las salidas de materia prima.

### Producción, lotes y producto en proceso

```mermaid
erDiagram
  TRABAJADOR ||--o{ ORDEN_MAESTRA_PRODUCCION : responsable
  ORDEN_MAESTRA_PRODUCCION ||--o{ ORDEN_PRODUCCION : organiza
  PRODUCTO ||--o{ ORDEN_PRODUCCION : se_fabrica
  ORDEN_PRODUCCION ||--o{ ASIGNACION_OP_PEDIDO : cubre
  PEDIDO_DETALLE ||--o{ ASIGNACION_OP_PEDIDO : se_asigna_a_OP
  ORDEN_PRODUCCION ||--o{ LOTE_PRODUCCION : se_divide_en
  LOTE_PRODUCCION ||--o{ ASIGNACION_LOTE_PEDIDO : cubre
  PEDIDO_DETALLE ||--o{ ASIGNACION_LOTE_PEDIDO : se_asigna_a_lote
  ORDEN_PRODUCCION ||--o{ ORDEN_PRODUCCION_TIEMPO_PLAN : planifica_tiempos
  ORDEN_PRODUCCION ||--o{ ASIGNACION_PRODUCCION : asigna_personal
  TRABAJADOR ||--o{ ASIGNACION_PRODUCCION : trabaja
  ORDEN_PRODUCCION ||--o{ REGISTRO_PROD_HAB : registra_avance
  LOTE_PRODUCCION ||--o{ REGISTRO_PROD_HAB : identifica_tanda
  PRODUCTO ||--o{ INVENTARIO_PH : saldo_en_proceso
  ORDEN_PRODUCCION ||--o{ INVENTARIO_PH : saldo_por_OP
  LOTE_PRODUCCION ||--o{ INVENTARIO_PH : saldo_por_lote
  REGISTRO_PROD_HAB ||--o{ REGISTRO_INV_PH : genera_movimiento_PH
```

Una orden maestra organiza varias OP. Cada OP fabrica un solo producto; `asignacion_op_pedido` permite que esa OP cubra varias líneas de pedido del mismo producto. Una OP se puede dividir en lotes y `asignacion_lote_pedido` deja rastro de qué pedido recibe lo producido en cada lote.

El proceso previsto es paralelo al inicio: **Habilitado y Mecanizado** deben completarse antes de **Soldadura**; luego siguen **Pintura → Ensamblaje → Despacho**. La BD guarda las etapas como texto; no tiene una tabla de rutas ni una restricción SQL que imponga el orden. Esa regla debe validarla el backend.

### Personal y acceso

```mermaid
erDiagram
  TRABAJADOR o|--o| USUARIO : cuenta_opcional
  TRABAJADOR ||--o{ ASISTENCIA_PERSONAL : registra_turnos
  USUARIO ||--o{ ASISTENCIA_PERSONAL : registrado_por
  TRABAJADOR ||--o{ REGISTRO_PROD_HAB : reporta_avance
  TRABAJADOR ||--o{ REGISTRO_INV : recibe_o_registra
  TRABAJADOR ||--o{ REGISTRO_INV_ENSAMBLAJE : recibe_o_registra
```

Un usuario puede enlazarse a un trabajador; el vínculo es opcional para permitir cuentas administrativas sin ficha personal. No existe una tabla de pagos/planilla de remuneraciones ni una tabla separada de entrega de EPP en este esquema.

## 3. Diccionario de las 28 tablas

Los campos de creación/actualización (`creado_en`, `actualizado_en`, `creado_por`, `actualizado_por`), `activo` y `version` se mencionan donde existen, aunque no se repiten en cada explicación de proceso.

### 3.1 Personal, acceso y terceros

#### `trabajador`

- **PK:** `id_trabajador`.
- **Datos:** `codigo`, `dni`, `nombres`, `apellidos`, `cargo`, `area`, `correo`, `telefono`, `fecha_ingreso`, `activo`.
- **Reglas:** `codigo` y `dni` son únicos.
- **Relaciones:** padre opcional de `usuario`; padre de `asistencia_personal`, `asignacion_produccion`, `registro_prod_hab`, `registro_inv` y `registro_inv_ensamblaje`; responsable opcional de `orden_maestra_produccion`.
- **Uso:** datos laborales del personal; el esquema no guarda pagos.

#### `usuario`

- **PK:** `id_usuario`; **FK:** `id_trabajador` → `trabajador.id_trabajador`, nullable.
- **Datos:** `nombre_usuario`, `password_hash`, `rol`, `ultimo_acceso`, `intentos_fallidos`, `bloqueado_hasta`, `password_actualizado_en`, `debe_cambiar_password`, `activo`.
- **Reglas:** `nombre_usuario` es único; `id_trabajador` también es único, así que un trabajador tiene como máximo una cuenta.
- **Relaciones:** utilizado por `asistencia_personal.registrado_por` para identificar quién registró/corrigió la asistencia.
- **Uso:** inicio de sesión. `password_hash` es el hash, no una contraseña que deba leerse o recuperarse.

#### `cliente`

- **PK:** `id_cliente`.
- **Datos:** `cod_cliente`, `razon_social`, `ruc`, `correo`, `telefono`, `direccion`, `activo`.
- **Reglas:** código y RUC únicos.
- **Relaciones:** un cliente tiene muchos `pedido`.

#### `proveedor`

- **PK:** `id_proveedor`.
- **Datos:** `ruc`, `razon_social`, `rubro`, `contacto`, `correo`, `telefono`, `direccion`, `activo`.
- **Reglas:** RUC único cuando se informa.
- **Relaciones:** un proveedor tiene muchas `orden_compra` y muchas recepciones en `compras`.

### 3.2 Productos, materiales e inventarios

#### `inventario`

- **PK:** `id_inventario`.
- **Datos:** `Codigo_Inv`, `Nombre`, `TIP_INV`, `FAMILIA`, `CATEGORIA`, `SUBCATEGORIA`, `Unidad`, `Mts_Und`, `StockActual`, `StockMinimo`, `Precio_Unitario`, `activo`.
- **Reglas:** código único; stock, mínimo y precio no negativos; `Mts_Und > 0`.
- **Relaciones:** materiales de `producto_detalle`, líneas de `detalle_orden_compra`, y artículos del kardex `registro_inv`. Puede representar stock de producto terminado a través del vínculo opcional de `producto`.
- **Uso:** almacén general: materia prima, consumibles y artículos clasificados por tipo/familia/categoría/subcategoría.

#### `producto`

- **PK:** `id_producto`; **FK opcional y única:** `id_inventario` → `inventario.id_inventario`.
- **Datos:** `Codigo_SKU`, `Nombre`, `Rubro`, `Tipo`, `Costo_Produccion`, `Precio_Unitario`, `Observaciones`, `COD_BOM`, `COD_Plano`, `activo`.
- **Reglas:** SKU único; costos/precios no negativos; un artículo de inventario no puede ser enlazado a varios productos por esta columna.
- **Relaciones:** padre de `producto_detalle`, `producto_ensamblaje_detalle`, `tiempo_producto`, `pedido_detalle`, `orden_produccion`, `inventario_ph` y `registro_inv_ph`.
- **Nota de alcance:** el frontend ya no muestra tipo, stock ni precio en el catálogo de producto. El precio permanece en el modelo SQL y se utiliza como precio inicial al crear líneas de pedido. `Tipo` también sigue en el SQL/backend por compatibilidad actual.

#### `producto_detalle`

- **PK:** `id_pd`.
- **FK:** `id_producto` → `producto`; `id_inventario` → `inventario`.
- **Datos BOM:** `Cantidad_Usada`, `Dimension`, `Cant_Pzas`, `m2`, `DimxCant`, `MtLineal`, `M2Plancha`, `UNDXMAT`, `Cost_Unidad`, `Costo_Completo`, `activo`.
- **Uso:** una fila por material necesario para fabricar una unidad de un producto. Permite cargar, modificar y retirar líneas del BOM.
- **Costo vigente en backend:** `Costo_Completo = ROUND(Cantidad_Usada * Cost_Unidad, 4)`; `producto.Costo_Produccion` es la suma de `Costo_Completo` de las líneas activas.
- **Producción:** `EjecucionProduccionServicio` consulta sus materiales activos para determinar el consumo por OP.
- **Precisión semántica:** las columnas de medidas históricas se mantienen. El SQL original comenta que sus unidades/formulas específicas deben validarse con el negocio.

#### `inventario_ensamblaje`

- **PK:** `id_inventario_ensamblaje`.
- **Datos:** `Codigo_Ens`, `Nombre`, `Tipo_Componente`, `Especificaciones`, `Unidad`, `StockActual`, `StockMinimo`, `Precio_Unitario`, `activo`.
- **Reglas:** código único; stock, mínimo y precio no negativos.
- **Relaciones:** BOM de ensamblaje (`producto_ensamblaje_detalle`), líneas de OC y su propio kardex (`registro_inv_ensamblaje`).
- **Uso:** motores, motorreductores, cabezales y piezas del almacén de ensamblaje.

#### `producto_ensamblaje_detalle`

- **PK:** `id_ped` (nombre heredado; no significa pedido de cliente).
- **FK:** `id_producto` → `producto`; `id_inventario_ensamblaje` → `inventario_ensamblaje`.
- **Datos:** `cantidad_por_unidad`, `observacion`, `activo`.
- **Reglas:** pareja producto/componente única; cantidad por unidad mayor a cero.
- **Uso:** piezas de ensamblaje requeridas por unidad de producto; inventario separado del BOM de materia prima.

#### `tiempo_producto`

- **PK:** `id_tp`; **FK única:** `id_producto` → `producto`.
- **Datos de horas-hombre por unidad:** `teh` Habilitado, `tem` Mecanizado, `tes` Soldadura, `tep` Pintura, `tee` Ensamblaje, `ted` Despacho; más `activo`, `version` y auditoría.
- **Reglas:** una ficha de tiempo por producto en el modelo actual; tiempos no negativos.
- **Uso:** estimación de carga y capacidad. Al planificar una OP, la tabla `orden_produccion_tiempo_plan` conserva una copia histórica de los tiempos usados.

### 3.3 Pedidos y compras

#### `pedido`

- **PK:** `id_pedido`; **FK:** `id_cliente` → `cliente`.
- **Datos:** `codigo_pedido`, `fecha_emision`, `fecha_requerimiento`, `estado`, `observacion`, `activo`.
- **Reglas:** código único.
- **Relaciones:** contiene líneas `pedido_detalle`; puede ser padre de varias `orden_compra` y se cubre por OP mediante asignaciones.

#### `pedido_detalle`

- **PK:** `id_detalle`; **FK:** `id_pedido` → `pedido`, `id_producto` → `producto`.
- **Datos:** `cantidad`, `cantidad_atendida`, `precio_unitario`, `activo`.
- **Reglas:** cantidad > 0; atendida entre 0 y cantidad; precio nullable/no negativo.
- **Claves auxiliares:** UNIQUE sobre `(id_detalle,id_pedido)` y `(id_detalle,id_pedido,id_producto)`, esta última permite una FK compuesta desde `orden_produccion`.
- **Uso:** renglón comercial: producto, cantidad pedida, cantidad despachada/atendida y precio acordado.

#### `orden_compra`

- **PK:** `id_orden_compra`; **FK:** `id_pedido` → `pedido` nullable; `id_proveedor` → `proveedor` obligatorio.
- **Datos:** `codigo`, `fecha`, `estado`, `observacion`, `activo`.
- **Reglas:** código único.
- **Uso:** solicitud al proveedor. Puede haber varias OCs para un mismo pedido, en fechas y proveedores diferentes. Si `id_pedido` es NULL, es una compra para stock.

#### `detalle_orden_compra`

- **PK:** `id_detalle_oc`; **FK:** `id_orden_compra` → `orden_compra`; FK opcional a `inventario` o a `inventario_ensamblaje`.
- **Datos:** `cantidad_solicitada`, `precio_unitario_estimado`, `observacion`.
- **Regla esencial:** se selecciona exactamente un destino: inventario general o ensamblaje, nunca ambos ni ninguno; cantidad solicitada > 0; precio estimado no negativo.
- **Uso:** producto/cantidad/precio previsto solicitado en una línea de OC.

#### `compras`

- **PK:** `id_compra`; **FK:** `id_detalle_oc` → `detalle_orden_compra`; `id_proveedor` → `proveedor`.
- **Datos de recepción real:** `fecha`, `numero_documento`, `clave_idempotencia`, `cantidad`, `precio_unitario`, `subtotal`, `observacion`, `activo`.
- **Reglas:** clave idempotente única; cantidad positiva y precio/subtotal no negativos.
- **Uso:** cada entrega real de un artículo. Recepción parcial = otra fila para la misma línea de OC. Guarda los datos reales recibidos y el costo real; no solo lo solicitado.
- **Relación con stock:** `registro_inv.id_compra` o `registro_inv_ensamblaje.id_compra` enlaza el movimiento de entrada con esta recepción.

### 3.4 Programación y ejecución de producción

#### `orden_maestra_produccion`

- **PK:** `id_orden_maestra`; **FK opcional:** `id_responsable` → `trabajador`.
- **Datos:** `codigo`, `descripcion`, `prioridad`, `fecha_planificada_inicio`, `fecha_objetivo`, `secuencia_plan`, `estado`, `observacion`.
- **Reglas:** código único.
- **Uso:** cola/programación organizada por jefatura; puede agrupar varias OP.

#### `orden_produccion`

- **PK:** `id_orden`.
- **FK:** `id_orden_maestra` → `orden_maestra_produccion` nullable para compatibilidad histórica; `id_producto` → `producto`; `id_pedido` y `id_detalle` son campos históricos nullable; `id_detalle,id_pedido,id_producto` tienen FK compuesta a una línea compatible de `pedido_detalle`.
- **Datos:** `prioridad`, `tipo_produccion`, `cantidad_programada`, `cantidad_entregada`, `fecha_inicio`, `fecha_entrega`, `estado`, `activo`.
- **Reglas:** cantidad programada positiva y entregada entre cero y la programada.
- **Uso:** orden para fabricar un solo producto; su cantidad puede consolidar demanda de múltiples pedidos del mismo producto, registrada con `asignacion_op_pedido`.

#### `asignacion_op_pedido`

- **PK:** `id_asignacion`; **FK:** `id_orden` → `orden_produccion`; `id_detalle` → `pedido_detalle`.
- **Datos:** `cantidad_asignada`.
- **Reglas:** una sola asignación por pareja OP/línea de pedido; cantidad > 0.
- **Uso:** descompone la cantidad consolidada de la OP por línea de cliente.

#### `lote_produccion`

- **PK:** `id_lote`; **FK:** `id_orden` → `orden_produccion`.
- **Datos:** `codigo_lote`, `cantidad_programada`, `cantidad_producida`, `fecha_inicio`, `fecha_fin`, `estado`, `observacion`.
- **Reglas:** código único; UNIQUE auxiliar `(id_lote,id_orden)` para FKs compuestas; cantidad producida dentro del rango programado.
- **Uso:** tanda física de producción dentro de una OP; un lote no equivale a un pedido.

#### `asignacion_lote_pedido`

- **PK:** `id_asignacion_lote`; **FK:** `id_lote` → `lote_produccion`; `id_detalle` → `pedido_detalle`.
- **Datos:** `cantidad_asignada`.
- **Reglas:** una pareja lote/línea de pedido única; cantidad > 0.
- **Uso:** distribuye lo fabricado por lote entre pedidos que esperan ese producto.

#### `orden_produccion_tiempo_plan`

- **PK compuesta:** `(id_orden, etapa)`; **FK:** `id_orden` → `orden_produccion`.
- **Datos:** `horas_por_unidad`, `horas_hombre_estimadas`, `trabajadores_planeados`.
- **Uso:** copia/estimación por etapa al planificar la OP, sin cambiar si luego se editan los tiempos estándar del catálogo.

#### `asignacion_produccion`

- **PK:** `id_asignacion_produccion`; **FK:** `id_orden` → `orden_produccion`; `id_lote,id_orden` → pareja de `lote_produccion`; `id_trabajador` → `trabajador`.
- **Datos:** `etapa`, `area`, `fecha_turno`, `horas_planificadas`, `horas_reales`, `tipo_horas`, `estado`.
- **Uso:** personal asignado por etapa y turno, previsto o real. `tipo_horas` puede distinguir ordinarias y extras.

#### `registro_prod_hab`

- **PK:** `id_registro_prod_hab`; **FK:** `id_orden` → `orden_produccion`; `id_lote,id_orden` → lote de esa OP; `id_trabajador` → `trabajador` opcional.
- **Datos:** `fecha`, `etapa`, `area`, `cantidad_procesada`, `horas`, `observacion`, `estado`, `activo`.
- **Uso:** evento de avance productivo por etapa/lote/cantidad. Aunque la tabla se llame `registro_prod_hab`, las etapas guardadas cubren el flujo productivo completo.

### 3.5 Kardex y producto en proceso

#### `registro_inv`

- **PK:** `id_registro_inv`; **FK:** `id_inventario` → `inventario`; `id_compra` → `compras` opcional; `id_orden_produccion` → `orden_produccion` opcional; `id_lote` → `lote_produccion` opcional; `id_trabajador` → `trabajador` opcional; `id_registro_anulado` → otro `registro_inv` opcional.
- **Datos:** `fecha_movimiento`, `tipo`, `cantidad_solicitada`, `cantidad_aplicada`, `stock_resultante`, `referencia`, `clave_idempotencia`, `estado`, `observacion`.
- **Tipos admitidos por CHECK:** `ENTRADA_COMPRA`, `ENTRADA_PRODUCCION`, `SALIDA_PRODUCCION`, `SALIDA_EPP`, `AJUSTE_ENTRADA`, `AJUSTE_SALIDA`, `DEVOLUCION`.
- **Reglas:** clave idempotente única; cantidades/saldo no negativos; aplicada ≤ solicitada; compra y OP no pueden ser ambas origen del mismo movimiento.
- **Uso:** historial/auditoría del stock general. El saldo actual está en `inventario.StockActual`; cada cambio debe dejar su movimiento correspondiente.

#### `registro_inv_ensamblaje`

- **PK:** `id_registro_inv_ensamblaje`; **FK:** artículo → `inventario_ensamblaje`; compra → `compras`; OP → `orden_produccion`; lote → `lote_produccion`; trabajador → `trabajador`; anulación → el mismo registro tipo kardex.
- **Datos:** fecha, tipo, cantidades, stock resultante, referencia, clave idempotente, estado y observación.
- **Tipos admitidos:** `ENTRADA_COMPRA`, `SALIDA_PRODUCCION`, `AJUSTE_ENTRADA`, `AJUSTE_SALIDA`, `DEVOLUCION`.
- **Uso:** kardex independiente para motores y componentes de ensamblaje.

#### `inventario_ph`

- **PK:** `id_inventario_ph`; **FK:** producto → `producto`; OP → `orden_produccion`; lote + OP → `lote_produccion`.
- **Datos:** `etapa`, `cantidad`, `actualizado_en`; `id_lote_key` es generado para permitir lote NULL en el índice único.
- **Regla:** saldo único por producto/OP/lote/etapa; cantidad no negativa.
- **Uso:** saldo actual de producto en proceso (PH), separado por etapa, OP y lote.

#### `registro_inv_ph`

- **PK:** `id_registro_inv_ph`; **FK:** producto → `producto`; OP → `orden_produccion`; lote + OP → `lote_produccion`; `id_registro_prod_hab` → evento de avance; trabajador → `trabajador`.
- **Datos:** fecha, `etapa_origen`, `etapa_destino`, `tipo`, cantidad solicitada/aplicada, saldo resultante, clave idempotencia, estado, observación.
- **Tipos:** `ENTRADA`, `TRASLADO`, `SALIDA`, `RECHAZO`.
- **Uso:** historial de movimientos del inventario en proceso; enlaza movimientos de etapa con el avance productivo.

### 3.6 Asistencia

#### `asistencia_personal`

- **PK:** `id_asistencia`; **FK:** `id_trabajador` → `trabajador`; `registrado_por` → `usuario` opcional.
- **Datos:** `fecha_turno`, `numero_turno`, `estado`, `fecha_hora_entrada`, `fecha_hora_salida`, `observacion`.
- **Reglas:** trabajador/fecha/turno único; salida debe ser posterior a entrada; estados permitidos: `PRESENTE`, `FALTA`, `PERMISO`, `VACACIONES`, `DESCANSO`.
- **Uso:** asistencia por turno; no es una planilla de pagos.

## 4. Todas las claves foráneas, agrupadas

| Tabla hija | FK(s) → tabla padre | Cardinalidad / función |
|---|---|---|
| `usuario` | `id_trabajador` → `trabajador` | Trabajador 1 : 0..1 cuenta |
| `pedido` | `id_cliente` → `cliente` | Cliente 1 : N pedidos |
| `producto` | `id_inventario` → `inventario` | Inventario 0..1 : 0..1 producto terminado |
| `producto_detalle` | `id_producto` → `producto`; `id_inventario` → `inventario` | BOM N:M producto/material resuelto por filas |
| `producto_ensamblaje_detalle` | `id_producto` → `producto`; `id_inventario_ensamblaje` → `inventario_ensamblaje` | BOM N:M producto/componente de ensamblaje |
| `tiempo_producto` | `id_producto` → `producto` | Producto 1 : 0..1 tiempos |
| `pedido_detalle` | `id_pedido` → `pedido`; `id_producto` → `producto` | Pedido N:M producto por renglones |
| `orden_compra` | `id_pedido` → `pedido` (nullable); `id_proveedor` → `proveedor` | Pedido 1 : N OCs; proveedor 1 : N OCs |
| `detalle_orden_compra` | `id_orden_compra` → `orden_compra`; `id_inventario` → `inventario` (nullable); `id_inventario_ensamblaje` → `inventario_ensamblaje` (nullable) | OC 1 : N líneas; cada línea apunta a un solo tipo de almacén |
| `compras` | `id_detalle_oc` → `detalle_orden_compra`; `id_proveedor` → `proveedor` | Línea de OC 1 : N recepciones; proveedor 1 : N recepciones |
| `orden_maestra_produccion` | `id_responsable` → `trabajador` (nullable) | Trabajador 1 : N maestras |
| `orden_produccion` | `id_orden_maestra` → `orden_maestra_produccion`; `id_producto` → `producto`; FK histórica simple a pedido y compuesta a pedido_detalle | Maestra 1 : N OP; OP fabrica 1 producto |
| `asignacion_op_pedido` | `id_orden` → `orden_produccion`; `id_detalle` → `pedido_detalle` | Resuelve OP N:M detalle de pedido |
| `lote_produccion` | `id_orden` → `orden_produccion` | OP 1 : N lotes |
| `asignacion_lote_pedido` | `id_lote` → `lote_produccion`; `id_detalle` → `pedido_detalle` | Resuelve lote N:M detalle de pedido |
| `orden_produccion_tiempo_plan` | `id_orden` → `orden_produccion` | OP 1 : N etapas de plan |
| `asignacion_produccion` | `id_orden` → `orden_produccion`; pareja `id_lote,id_orden` → `lote_produccion`; `id_trabajador` → `trabajador` | Personal por OP/lote/etapa |
| `registro_prod_hab` | `id_orden` → `orden_produccion`; pareja `id_lote,id_orden` → `lote_produccion`; `id_trabajador` → `trabajador` | Eventos de avance |
| `registro_inv` | artículo → `inventario`; compra → `compras`; OP → `orden_produccion`; lote → `lote_produccion`; trabajador → `trabajador`; anulación → `registro_inv` | Kardex general y reversos |
| `registro_inv_ensamblaje` | artículo → `inventario_ensamblaje`; compra → `compras`; OP → `orden_produccion`; lote → `lote_produccion`; trabajador → `trabajador`; anulación → `registro_inv_ensamblaje` | Kardex de ensamblaje y reversos |
| `inventario_ph` | `id_producto` → `producto`; `id_orden` → `orden_produccion`; pareja lote/OP → `lote_produccion` | Saldo PH por etapa y lote |
| `registro_inv_ph` | producto → `producto`; OP → `orden_produccion`; pareja lote/OP → `lote_produccion`; avance → `registro_prod_hab`; trabajador → `trabajador` | Movimientos PH |
| `asistencia_personal` | `id_trabajador` → `trabajador`; `registrado_por` → `usuario` | Turno de trabajador y usuario que lo registró |

Todas las FKs del esquema se crean con `ON DELETE RESTRICT`. Las anulaciones de kardex se representan mediante registros inversos y `id_registro_anulado`, no borrando el movimiento histórico.

## 5. Flujos funcionales de punta a punta

### 5.1 Pedido de cliente

1. Crear o seleccionar `cliente`.
2. Crear `pedido` con código, fechas y estado.
3. Agregar una o más líneas en `pedido_detalle`, cada una con producto, cantidad, precio acordado y cantidad atendida.
4. Calcular disponibilidad de materiales contra `inventario` y `inventario_ensamblaje`, usando los BOM del producto.

### 5.2 Abastecimiento

1. Crear una `orden_compra` para el pedido y un proveedor; repetir por proveedor/fecha según necesidad. Para reposición general se deja `id_pedido = NULL`.
2. Agregar `detalle_orden_compra`, indicando exactamente uno: artículo general o componente de ensamblaje.
3. Al recibir físicamente todo o parte, insertar en `compras` la fecha, cantidad, precio real y documento de esa recepción.
4. En la misma operación transaccional, insertar el movimiento de entrada en `registro_inv` o `registro_inv_ensamblaje` y actualizar el saldo del inventario correspondiente.
5. Las recepciones parciales generan movimientos parciales; no se debe esperar a que la OC completa para reflejar en el almacén lo que ya llegó.

### 5.3 Programación, producción y lotes

1. Crear `orden_maestra_produccion` y ordenar la cola usando prioridad, fechas y `secuencia_plan`.
2. Crear cada `orden_produccion` para un solo producto. Si varios pedidos solicitan el mismo producto, consolidar la cantidad planificada en una OP y relacionarla con sus líneas mediante `asignacion_op_pedido`.
3. Dividir la OP en `lote_produccion` según tandas/fechas y distribuirlos a las líneas del cliente mediante `asignacion_lote_pedido`.
4. Copiar tiempos estándar desde `tiempo_producto` a `orden_produccion_tiempo_plan`; estimar horas-hombre y personal requerido.
5. Asignar trabajadores/etapas/turnos en `asignacion_produccion`.
6. Al liberar/iniciar la producción, el backend debe comprobar stock y registrar consumos del BOM en `registro_inv` y el kardex de ensamblaje; actualizar las existencias de forma atómica. Si se registra la entrega física al taller, debe referirse al mismo movimiento para evitar un descuento duplicado.
7. Registrar avances por etapa y lote en `registro_prod_hab`; actualizar saldos por etapa en `inventario_ph` y dejar trazabilidad en `registro_inv_ph`.
8. Las etapas iniciales Habilitado y Mecanizado pueden avanzar en paralelo; Soldadura requiere ambas. Luego: Pintura, Ensamblaje y Despacho.
9. Al terminar la fabricación, registrar entrada del producto terminado en el artículo enlazado por `producto.id_inventario`, cuando aplique.
10. Despachar contra el pedido; aumentar `pedido_detalle.cantidad_atendida` sin superar lo pedido y cerrar el pedido cuando sus líneas se hayan atendido.

### 5.4 Entrega de EPP/consumibles al trabajador

El esquema vigente puede representar una salida con `registro_inv.tipo = 'SALIDA_EPP'`, artículo, cantidad, trabajador, referencia y observación. No hay tabla hija que modele una solicitud/vale con varios artículos, aprobador, entrega parcial y firma. Si se necesita ese nivel de control, se debe agregar una cabecera de entrega y un detalle, enlazados a los movimientos de inventario.

### 5.5 Asistencia

Guardar un turno en `asistencia_personal` por trabajador, fecha y número de turno; conservar el usuario que registró/corrigió el dato mediante `registrado_por`. Las horas extra se calculan con la asignación productiva/horas planificadas y reales; esta BD no guarda pagos.

## 6. Reglas e integridad que se deben respetar

- **Saldo no se edita por separado del kardex.** Compra, consumo, devolución y ajuste deben actualizar el saldo y crear su movimiento dentro de la misma transacción.
- **Compra solicitada no es compra recibida.** La existencia cambia con la recepción física (`compras` + registro de inventario), que puede ser parcial.
- **Una línea de OC no puede ser de ambos almacenes.** `detalle_orden_compra` acepta inventario general o ensamblaje, exactamente uno.
- **Una OP tiene un producto.** La consolidación de varios pedidos se realiza con la tabla de asignación, no mezclando productos en una OP.
- **Una tanda es lote.** El lote pertenece a una OP; pedidos se asignan al lote mediante `asignacion_lote_pedido`.
- **BOM separado.** `producto_detalle` controla materiales de almacén general; `producto_ensamblaje_detalle` controla motores/componentes de ensamblaje.
- **Costo del producto.** El costo unitario de cada material queda en el BOM; subtotal y costo total se recalculan a partir del BOM activo. El archivo `ajuste_costos_productos.sql` recalcula filas existentes bajo la fórmula cantidad × costo unitario.
- **No borrar historia del kardex.** Corregir un movimiento con anulación/reverso trazable.
- **Borrado con FKs.** Como el SQL usa `RESTRICT`, un borrado directo con dependencias será bloqueado por MySQL. `activo` sirve para baja lógica donde el módulo lo implemente. El borrado físico en cascada debe ser una regla explícita de servicio y advertirse al usuario; no asumir que MySQL lo hace.
- **Concurrency.** `version` permite bloqueo optimista en entidades que lo mapean. La recepción y consumo deben usar transacción e idempotencia para impedir duplicados.

## 7. Tablas/capacidades que no están en este SQL

1. **Sin tabla de planilla salarial/pagos.** Solo trabajador y asistencia; consistente con no registrar pagos por ahora.
2. **Sin tabla independiente de EPP/consumibles entregados.** Puede usarse `registro_inv` para el movimiento básico, pero falta cabecera/detalle de vale si se desea documentar una entrega con varios artículos.
3. **Sin entidad explícita `orden_entrega` para almacén → producción.** El kardex registra stock y la producción registra avance, pero una orden/vale logístico de entrega, sus líneas, responsable, receptor y estado no aparecen como tablas propias.
4. **Sin entidad de entrega a cliente.** `cantidad_atendida` y la etapa Despacho cubren un avance básico; faltan comprobante, fecha, receptor y detalle de despachos parciales si se desea esa trazabilidad.
5. **Sin FK de área/etapa a catálogos.** Las etapas y áreas son texto; los valores consistentes los debe validar el backend.
6. **La ruta entre etapas no está codificada como tabla/regla SQL.** La dependencia paralela Habilitado + Mecanizado → Soldadura debe implementarla y validar Spring.
7. **El proveedor de una recepción también se guarda en `compras`.** La FK garantiza que exista, pero el SQL no impone que coincida con el proveedor de la OC; esa consistencia debe validarla el backend o reforzarse en el modelo.
8. **Borrado físico y `RESTRICT`.** No hay `ON DELETE CASCADE` en esta definición. La política de borrado del backend debe alinearse con la retención de compras, kardex, pedidos y producción.

## 8. Datos incluidos en el SQL consolidado

El encabezado del archivo reporta 4.443 filas insertadas: `inventario` 736, `producto` 108, `producto_detalle` 2.448, `tiempo_producto` 91, `cliente` 11, `trabajador` 21 y `registro_inv` 1.028. El encabezado indica que no incluye pedidos ni órdenes de producción. Esto describe los INSERT del archivo de entrega, no el conteo actual garantizado de Aiven.

## 9. SQL asociado a la corrección de costos

El archivo `ajuste_costos_productos.sql` recalcula:

```text
producto_detalle.Costo_Completo = ROUND(Cantidad_Usada * Cost_Unidad, 4)
producto.Costo_Produccion = SUM(Costo_Completo de las líneas activas)
```

Es un script de actualización de datos; no elimina `Tipo`, `Precio_Unitario`, `id_inventario` ni otras columnas. Esos cambios estructurales requieren decidir primero cómo se reemplaza la salida de producto terminado hacia inventario y cómo se mantiene el precio usado al crear los pedidos.

## 10. Ubicación de archivos de referencia

- SQL consolidado: `C:\Users\Jamir\Documents\HRG byllama\Base de Datos Mysql\hrg_construmet_consolidada.sql`
- Corrección de costos de producto: `C:\Users\Jamir\Documents\HRG byllama\Base de Datos Mysql\ajuste_costos_productos.sql`
- Backend JPA de catálogo/BOM: `C:\Users\Jamir\Documents\HRG byllama\Back End\src\main\java\pe\hrg\construmet\logica\catalogos\CatalogoMaestroServicio.java`
- Frontend del catálogo: `C:\Users\Jamir\Documents\HRG byllama\Back End\src\main\resources\static\js\app.js`
