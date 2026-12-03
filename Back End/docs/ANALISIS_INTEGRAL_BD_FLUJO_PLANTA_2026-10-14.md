# Análisis integral de base de datos y flujo de planta

**Fecha del análisis:** 14 de octubre de 2026  
**Fuente:** exportación por tabla `C:\Users\Jamir\Documents\dumps\Dump20261014` y código actual de `Back End/src/main`.  
**Tipo de revisión:** lectura estática. No se conectó ni modificó la base activa.

## Resumen

La base tiene una estructura razonablemente sólida para el flujo actual: InnoDB/MySQL 8.4, relaciones explícitas, índices únicos para códigos e idempotencia de varios kardex, restricciones de cantidades no negativas, y tablas separadas para saldo actual y movimientos. El backend coordina pedidos, planes maestros (PMP), órdenes de producción (OP), lotes, avances, saldos de proceso y despacho mediante transacciones.

La mejora de mayor prioridad es concreta: **los avances de producción no tienen una clave idempotente propia en `registro_prod_hab`**. El servicio detecta reintentos buscando una clave en los kardex PH/ET/PT. Mecanizado no crea movimiento de kardex, así que repetir un avance de Mecanizado con la misma clave puede registrar el avance de nuevo. La protección contra reintentos debería estar en el propio evento productivo con una columna de clave única y un manejo de conflicto transaccional.

El respaldo contiene **33 tablas, 423 columnas y 4.777 filas insertadas**. Es una instantánea pequeña y parcial del flujo: `inventario_et`, `inventario_pt` y sus dos kardex están vacíos; `inventario_ph` tiene 2 filas y `registro_inv_ph`, 3. Hay 19 OP, 18 lotes, 40 detalles de pedido y solo 4 registros de avance. Las tablas de compras, asignaciones de personal y recepciones no contienen filas. El diseño incluye esas áreas, pero este dump no permite validar cómo se comportan con carga operativa real.

## Flujo observado en el código

```text
Pedido / detalle
  → PMP
    → OP de un producto
      → lote(s) y asignación de cantidad a pedido o stock
        → inicio: consumo de BOM de inventario y componentes
        → Habilitado → saldo PH
        → Mecanizado ─┐
        → Soldadura ←┘
        → Pintura → saldo ET
        → Ensamblaje → consume ET/componentes → saldo PT
        → Despacho → consume PT reservado → cantidad atendida del pedido
```

- El PMP organiza OP. La OP está vinculada a un producto; `asignacion_op_pedido` permite servir varias líneas de pedidos y `asignacion_lote_pedido` distribuye lo comprometido entre lotes.
- Al iniciar una OP, el backend bloquea la orden y las existencias de materiales, calcula el BOM activo, valida el stock total y descuenta materiales junto con movimientos de `registro_inv` en una transacción.
- Los avances se almacenan en `registro_prod_hab`. El saldo PH/ET/PT se guarda en tablas separadas y cada movimiento queda en su kardex correspondiente. Mecanizado y Soldadura son transferencias de proceso sin almacén virtual.
- Soldadura valida la disponibilidad de Habilitado y Mecanizado; Pintura valida Soldadura; Ensamblaje descuenta ET y genera PT; Despacho descuenta PT asignado y actualiza la cantidad atendida de las líneas de pedido.
- Las cantidades de lotes y de asignación se validan en servicios Spring; varias de estas reglas cruzan filas y no pueden expresarse con un `CHECK` sencillo.

## Hallazgos priorizados

### Alta prioridad: idempotencia incompleta de avances

`registro_prod_hab` no contiene `clave_idempotencia` ni índice único equivalente. `EjecucionProduccionServicio.registrar` busca reintentos inspeccionando `registro_inv_ph`, `registro_inv_et` y `registro_inv_pt`. Para Mecanizado el flujo no genera esos movimientos, así que la búsqueda no encuentra el primer evento. Una retransmisión de la petición puede duplicar cantidad y horas; los topes de avance solo detienen el caso si el duplicado supera el máximo programado.

**Recomendación:** agregar a `registro_prod_hab` una `clave_idempotencia` no nula para escrituras de API, con restricción `UNIQUE`. Conservar compatibilidad para históricos mediante una migración que permita valores nulos antiguos o rellene claves técnicas únicas. El servicio debe insertar primero o manejar la colisión única y devolver el resultado original. No depender de que haya un movimiento de inventario para identificar un evento productivo. Incluir OP, lote, etapa y cantidad en la comparación de reintentos.

### Media prioridad: reglas que solo garantiza el backend

La base garantiza que las asignaciones apunten a filas existentes, pero no que `asignacion_lote_pedido.id_detalle` sea un producto compatible con el producto de la OP a la que pertenece el lote. Tampoco puede comprobar por una restricción simple que la suma de asignaciones por lote sea igual a la asignación OP, que el total de lotes iguale la cantidad programada o que el kardex concuerde con el saldo actual.

El servicio de planificación sí valida que el producto de la línea coincida y que las asignaciones por lote distribuyan exactamente la cantidad asignada. Mantener todas las escrituras por esos servicios y en una transacción es esencial. Si se permite editar la BD directamente o se agregan otras integraciones, conviene reforzar esas invariantes con claves compuestas donde el modelo lo permita, y/o procedimientos de escritura controlados. No añadir triggers duplicando la lógica del servicio sin definir primero una única fuente de verdad.

### Media prioridad: consumo de materiales al iniciar la OP

El inicio de la OP descuenta de una vez el BOM multiplicado por la producción programada total de sus lotes. Esto es coherente si “iniciar” significa que almacén entregó físicamente todos esos materiales al proceso. Si iniciar solo significa que la orden entró a planta, el stock contable se reduce antes de su consumo físico y no existe una separación de reserva, vale de entrega y consumo real.

**Decisión de proceso recomendada:** confirmar qué significa el botón “Iniciar”. Si el retiro ocurre por lotes, modelar reserva/entrega por lote y descargar el saldo cuando se registre la entrega física. Esto requiere rediseño de negocio y no conviene cambiarlo solo por rendimiento.

### Media prioridad: auditoría incompleta del actor

Las tablas conservan campos como `creado_por`, `actualizado_por` y `registrado_por`, pero el código no los referencia textualmente de forma general y el alta de avance utiliza trabajador opcional. Las columnas `creado_en` suelen llenarse por default. El sistema puede conservar qué trabajador produjo, pero no necesariamente qué cuenta autenticada registró o corrigió cada operación.

**Recomendación:** propagar el ID de usuario autenticado al evento de negocio y guardar actor/fecha para altas y correcciones, en especial avances, anulaciones, ajustes de stock y entregas. Separar actor de sistema de `id_trabajador`, que identifica quién trabajó físicamente.

### Baja prioridad: dimensiones de etapa/área como texto

`etapa`, `area`, estados y tipos aparecen como `VARCHAR`. Hay restricciones `CHECK` en algunas tablas (por ejemplo capacidad), pero no un catálogo central único para todas. Esto deja espacio a diferencias ortográficas si una ruta de escritura evita el backend.

**Recomendación:** centralizar enumeraciones en el dominio del backend y completar `CHECK` en tablas críticas. Para áreas que deban configurarse en tiempo de ejecución, usar tabla catálogo y FK. No hace falta normalizar todos los estados en tablas si son conjuntos cerrados y estables.

## Optimización de índices

El dump ya tiene índices útiles para el flujo: códigos únicos, filtros de inventario, OP por PMP/producto/pedido, lotes por OP, kardex por fecha/origen, existencias por producto/orden/lote y asignaciones por detalle. También existen índices compuestos creados para FKs e índices únicos para idempotencia de recepciones y movimientos de inventario.

No recomiendo borrar índices ni añadir índices a ciegas. La base tiene pocos datos en muchas tablas y un dump no permite medir selectividad, latencia, buffer pool ni planes reales. Antes de una optimización física:

1. Medir las consultas frecuentes del backend con `EXPLAIN ANALYZE` en una copia de staging con datos representativos.
2. Revisar `performance_schema`/slow query log por consultas costosas y frecuencia.
3. Comparar esos predicados con los índices existentes, evitando duplicar prefijos equivalentes.
4. Probar índices nuevos en staging, comparar lecturas y escrituras, y recién después programar la migración.

Índices candidatos a medir, no a crear automáticamente: consultas del reporte de pedido que agregan producción/despacho por `id_detalle`; consulta del flujo de avance por `(id_orden, etapa, activo, id_lote)`; y movimientos por `(id_orden_produccion, fecha_movimiento)` si la pantalla filtra por OP y rango de fecha. El optimizador debe confirmar que hacen falta; más índices ralentizan inserciones de kardex y consumen espacio.

## Campos sin referencia textual en el backend/frontend

Comparé los 423 nombres de columnas del dump con archivos Java, JavaScript, HTML y propiedades bajo `Back End/src/main`. Los candidatos que no aparecen textualmente se agrupan así:

- **Auditoría/defaults:** `creado_en`, `creado_por`, `actualizado_por` y `registrado_por` en varias tablas. Los defaults/ORM/triggers o SQL indirecto pueden escribirlos; no son evidencia de que sobren.
- **Claves auxiliares generadas para `NULL` en índices únicos:** `inventario_ph.id_lote_key`, `inventario_et.id_lote_key`, y `inventario_pt.id_orden_key`, `id_lote_key`, `id_detalle_key`. Se usan para mantener unicidad cuando una FK opcional es nula; no eliminarlas.
- **Identificadores técnicos:** `asignacion_op_pedido.id_asignacion`, `inventario_et.id_inventario_et` e `inventario_pt.id_inventario_pt` pueden no leerse directamente por nombre, pero son PK y no son prescindibles.
- **Candidatos funcionales para revisar con negocio:** `lote_produccion.fecha_fin` y `orden_maestra_produccion.id_responsable` no tuvieron referencia textual detectada. Confirmar uso operativo, reportes externos y mapeo ORM antes de proponer retiro.

La búsqueda textual no detecta aliases, reflexión, serialización, SQL dinámico, herramientas externas ni uso directo por reportes. Por eso no se debe borrar ninguna columna con base solo en esta auditoría.

## Cobertura del dump y datos

El respaldo es del 14/10/2026, está exportado por tabla e incluye estructuras y filas de las 33 tablas. Conteos relevantes, calculados sobre los `INSERT` incluidos:

| Tabla | Filas | Comentario |
|---|---:|---|
| `inventario` | 738 | Catálogo/stock principal |
| `producto` | 110 | Productos fabricables |
| `producto_detalle` | 2.499 | Materiales/BOM |
| `registro_inv` | 1.042 | Kardex general |
| `tiempo_producto` | 92 | Tiempos estándar |
| `pedido_detalle` | 40 | Líneas solicitadas |
| `orden_produccion` | 19 | Órdenes de producción |
| `lote_produccion` | 18 | Lotes |
| `registro_prod_hab` | 4 | Eventos de avance visibles en el snapshot |
| `inventario_ph` / `registro_inv_ph` | 2 / 3 | Saldos y movimientos PH visibles |
| `inventario_et` / `registro_inv_et` | 0 / 0 | Sin datos en este snapshot |
| `inventario_pt` / `registro_inv_pt` | 0 / 0 | Sin datos en este snapshot |
| `orden_compra`, `detalle_orden_compra`, `compras` | 0 / 0 / 0 | Sin datos de abastecimiento en este snapshot |
| `asignacion_produccion` | 0 | Sin asignaciones de personal en este snapshot |

El cero puede significar que el módulo no se ha usado, que el respaldo se tomó antes de la operación o que la exportación no incluyó los datos esperados. Hay que contrastarlo con `COUNT(*)` de la instancia activa antes de concluir que esas funciones no están en uso.

## Límites y próximos pasos seguros

- No se abrió conexión a MySQL, no se importó el dump y no se ejecutaron cambios de esquema/datos.
- El respaldo trae tablas, no evidencia suficiente de consultas reales, triggers/eventos externos, integraciones ni uso por reportes.
- No se pueden asegurar tiempos de consulta ni recomendar índices definitivos sin estadísticas y `EXPLAIN` de una instancia representativa.
- Antes de cualquier migración: respaldo restaurable, staging, comparación de `INFORMATION_SCHEMA`, validación del nuevo índice de idempotencia y prueba del flujo repetido/concurrente.

## Siguiente secuencia recomendada

1. Corregir idempotencia de avances y comprobar reintentos para las seis etapas, especialmente Mecanizado.
2. Restaurar este dump en una base local/staging aislada y validar que las reglas y FKs se aplican al cargar todos los datos.
3. Contrastar conteos y definiciones con `INFORMATION_SCHEMA` de la instancia actual; confirmar si ET/PT/compras vacíos son esperados.
4. Medir consultas de uso diario antes de proponer índices.
5. Acordar si el consumo de BOM sucede al inicio de OP o al entregar físicamente cada lote; modelar reservas si el proceso real requiere esa distinción.
