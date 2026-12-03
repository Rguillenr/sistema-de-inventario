# Análisis estático de uso de columnas de la base de datos

Fecha: 13 de octubre de 2026

## Alcance y método

Se compararon los nombres de columnas declarados por el SQL consolidado local con referencias textuales encontradas en
`src/main/java`, `src/main/resources/static` y recursos de la aplicación. El análisis no consultó MySQL ni leyó
credenciales. Por eso este documento identifica **candidatos sin referencia textual**, no demuestra que las columnas
estén sin uso en la base desplegada, en triggers, reportes externos, integraciones o scripts operativos.

Se identificaron 32 tablas y 401 columnas en el SQL de referencia; 68 nombres no tuvieron coincidencia textual en el
código consultado. El acceso nativo por SQL dinámico, aliases, nombres alternativos y auditoría automática pueden
causar falsos positivos. No borrar columnas basándose solo en esta lista.

## Candidatos sin referencia textual

| Tabla | Columnas candidatas |
|---|---|
| `trabajador` | `creado_en`, `creado_por`, `actualizado_por` |
| `usuario` | `creado_en`, `creado_por`, `actualizado_por` |
| `cliente` | `creado_en`, `creado_por`, `actualizado_por` |
| `proveedor` | `creado_en`, `creado_por`, `actualizado_por` |
| `inventario` | `creado_en`, `creado_por`, `actualizado_por` |
| `producto` | `creado_en`, `creado_por`, `actualizado_por` |
| `producto_detalle` | `Cant_Pzas`, `DimxCant`, `Costo_Completo`, `creado_en`, `creado_por`, `actualizado_por` |
| `inventario_ensamblaje` | `creado_en` |
| `producto_ensamblaje_detalle` | `creado_en` |
| `tiempo_producto` | `creado_en`, `creado_por`, `actualizado_por` |
| `pedido` | `creado_en`, `creado_por`, `actualizado_por` |
| `pedido_detalle` | `creado_en`, `creado_por`, `actualizado_por` |
| `orden_compra` | `creado_en`, `creado_por`, `actualizado_por` |
| `compras` | `creado_en`, `creado_por` |
| `orden_maestra_produccion` | `id_responsable`, `creado_en` |
| `orden_produccion` | `creado_en`, `creado_por`, `actualizado_por` |
| `asignacion_op_pedido` | `id_asignacion`, `creado_en` |
| `lote_produccion` | `fecha_fin`, `creado_en` |
| `asignacion_lote_pedido` | `creado_en` |
| `registro_prod_hab` | `creado_en`, `creado_por` |
| `registro_inv` | `creado_en`, `creado_por` |
| `inventario_ph` | `id_lote_key` |
| `registro_inv_ph` | `creado_en`, `creado_por` |
| `inventario_et` | `id_inventario_et`, `id_lote_key` |
| `registro_inv_et` | `creado_en` |
| `inventario_pt` | `id_inventario_pt`, `id_orden_key`, `id_lote_key`, `id_detalle_key` |
| `registro_inv_pt` | `creado_en` |
| `asistencia_personal` | `registrado_por`, `creado_en` |

## Interpretación y próximos pasos

- `Cant_Pzas`, `DimxCant` y `Costo_Completo` corresponden a una decisión de modelo ya aplicada en la migración
  `2026-10-12-producto-detalle-costo-linea.sql`. En el esquema desplegado se debe confirmar su estado antes de volver
  a ejecutar cualquier migración.
- `*_key`, los IDs de inventarios de proceso y `id_asignacion` pueden ser claves auxiliares/relaciones para sostener
  restricciones únicas o trazabilidad. Que no se lean desde JavaScript no los hace prescindibles.
- `creado_en`, `creado_por`, `actualizado_por` y `registrado_por` son campos de auditoría potenciales. Pueden ser
  poblados por defaults, triggers, usuarios SQL o reportes externos aunque la aplicación no los escriba.
- `orden_maestra_produccion.id_responsable` y `lote_produccion.fecha_fin` parecen candidatos legados frente a las
  reglas actuales, pero requieren confirmar FKs, datos existentes, consumidores externos y decisión de negocio.
- El siguiente análisis seguro debe consultar `INFORMATION_SCHEMA` y dependencias del servidor, comparar con el
  esquema desplegado y medir lecturas/escrituras durante el período acordado. Solo después se prepara una migración
  reversible, respaldada y validada en staging. No se ejecutó ninguna modificación de base de datos en esta revisión.
