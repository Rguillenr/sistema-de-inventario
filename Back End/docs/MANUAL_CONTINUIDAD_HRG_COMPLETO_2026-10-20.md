# HRG Construmet — manual integral de continuidad

**Corte de revisión:** 20 de octubre de 2026  
**Workspace:** `C:\Users\Jamir\Documents\HRG byllama`  
**Aplicación Spring Boot:** `Back End`  
**Base objetivo:** `hrgconstrumet` (MySQL 8.4 observado en la aplicación)  
**Propósito:** que una sesión futura pueda continuar el proyecto entendiendo las reglas vigentes, el flujo de planta, la arquitectura, la base de datos, las verificaciones realizadas y el trabajo que aún falta.

> Este archivo es el punto de continuidad más reciente, no una afirmación de que el sistema esté terminado. “Acordado” describe una regla del negocio; “observado” describe código o SQL en el workspace; “pendiente” indica una brecha o una validación que aún no está demostrada. No convertir una regla acordada en una afirmación de implementación sin revisar la sección de estado.

## Índice

1. [Cómo continuar el proyecto](#1-cómo-continuar-el-proyecto)
2. [Fuentes y decisiones vigentes](#2-fuentes-y-decisiones-vigentes)
3. [Glosario del negocio](#3-glosario-del-negocio)
4. [Reglas generales de datos](#4-reglas-generales-de-datos)
5. [Arquitectura y conexiones](#5-arquitectura-y-conexiones)
6. [Mapa de la base de datos](#6-mapa-de-la-base-de-datos)
7. [Flujo completo de planta](#7-flujo-completo-de-planta)
8. [Pedidos y pedidos por Excel](#8-pedidos-y-pedidos-por-excel)
9. [PMP, OP y lotes](#9-pmp-op-y-lotes)
10. [Avances, BOM y consumo](#10-avances-bom-y-consumo)
11. [Inventario de producción y reutilización](#11-inventario-de-producción-y-reutilización)
12. [Ensamblaje y despacho](#12-ensamblaje-y-despacho)
13. [Compras e inventario de almacén](#13-compras-e-inventario-de-almacén)
14. [Simulador y tiempos](#14-simulador-y-tiempos)
15. [Módulos del frontend](#15-módulos-del-frontend)
16. [API y mapa del código](#16-api-y-mapa-del-código)
17. [Estado comprobado y brechas](#17-estado-comprobado-y-brechas)
18. [Plan de trabajo por prioridad](#18-plan-de-trabajo-por-prioridad)
19. [Migraciones y seguridad de datos](#19-migraciones-y-seguridad-de-datos)
20. [Verificación y guía de diagnóstico](#20-verificación-y-guía-de-diagnóstico)
21. [Referencias de continuidad](#21-referencias-de-continuidad)

## 1. Cómo continuar el proyecto

Para un cambio funcional, seguir el flujo completo antes de editar: **pantalla → módulo JS → `api.js` → controlador → servicio/transacción → persistencia/JPA/SQL → tablas y efectos secundarios → pantalla de consulta e historial**. Identificar cada escritura derivada (consumo de BOM, saldo, registro productivo, despacho, estado del pedido) y mantenerlas atómicas.

Reglas de trabajo:

- La lógica del negocio, validaciones, cálculos, asignaciones, saldos y estados viven en Java. El frontend captura, presenta y valida formato de manera auxiliar; no decide el saldo real ni se conecta directamente a MySQL.
- No introducir triggers, procedimientos, funciones o eventos de base de datos. Las escrituras relacionadas deben ejecutarse en servicios Java y transacciones.
- El historial de producción, sus consumos y despachos es inmutable. No editar ni borrar avances para corregir errores; la conversación estableció que un avance aceptado es absoluto y no se revierte.
- No eliminar/reemplazar módulos o rutas por una limpieza estética sin seguir sus llamadas y probar los consumidores. El proyecto contiene código histórico y capas nuevas coexistiendo.
- Mantener las cantidades de producto fabricado como enteros. Materiales, cantidades BOM, costos y horas permiten decimales donde corresponda.
- No guardar credenciales, tokens, datos de sesión ni secretos en este documento.
- Separar claramente análisis, migración SQL preparada, migración efectivamente ejecutada y código compatible con la migración. Un archivo SQL en el workspace no demuestra que se haya aplicado a la base activa.

## 2. Fuentes y decisiones vigentes

Jerarquía para resolver contradicciones: **instrucción explícita más reciente de Jamir → comportamiento actualmente implementado (solo para describir el estado) → DDL/migraciones actuales → manuales, notas y capturas anteriores**. Las notas y capturas aportan contexto, no reemplazan el pedido actual.

Las decisiones vigentes que se consolidan aquí son:

1. El BOM común de fabricación se define por **SKU/producto** y área. El modelo se conserva para la especificación de pedido y para las operaciones que necesitan distinguirlo, sobre todo ensamblaje y despacho.
2. Una OP agrupa el mismo SKU y puede conservar cantidades separadas por modelo; un PMP agrupa OPs. La demanda puede venir de varios pedidos y el usuario la consolida al planificar.
3. Los lotes son particiones operativas temporales de una OP para separar cantidades, destinos y urgencias. En las áreas antes de ensamblaje se trabaja seleccionando lote, no escogiendo modelo en el formulario.
4. Ensamblaje se registra seleccionando modelo y Java distribuye unidades entre lotes elegibles, siguiendo la secuencia de lotes de la OP. Las horas reales se distribuyen proporcionalmente.
5. Despacho requiere asignar expresamente las unidades a los detalles de pedido que reciben la entrega. La línea solo queda atendida por unidades despachadas verificables.
6. Se pueden agregar cantidades a fabricar para stock desde el PMP y definir hasta qué fase deben recorrer su ruta.
7. También se desea seleccionar inventario productivo stock existente para reutilizarlo como avance/asignación de un PMP nuevo, descontando solo unidades disponibles y sin volver a consumir el BOM ya consumido. Esta regla está acordada, pero el flujo de reutilización completo aún requiere implementación y verificación.

### Diferencias entre notas antiguas y acuerdo posterior

| Tema | Nota/código histórico | Decisión vigente |
|---|---|---|
| BOM | La nota plantea BOM por SKU salvo motores/modelos; diseños anteriores usaban BOM por modelo para todo. | BOM común por SKU en las áreas anteriores al ensamblaje; componentes específicos de ensamblaje se distinguen por modelo. Verificar el mapeo efectivo y no asumir que las migraciones de copia ya corrieron. |
| Selector de modelo | Algunas vistas pedían modelo para todas las áreas. | El operario selecciona lote en las áreas previas; modelo se selecciona para ensamblaje. En despacho se requiere el modelo/detalle para repartir al pedido. |
| Lote | Diseños antiguos ligaban cada lote a un único modelo/destino. | Lote identifica partición de producto/destino y orden operativo. En ensamblaje se consulta el modelo y se reparte sobre lotes según su secuencia. El esquema conserva ligas históricas que no deben borrarse sin migración de trazabilidad. |
| Fases | Se usaron nombres P.H./E.T./P.T. y módulos separados. | Una sola vista de inventario de producción; saldos de negocio `HABILITADO`, `PINTADO`, `ENSAMBLADO`; mecanizado y soldadura no tienen saldo de almacén productivo. |
| Stock | Se discutió convertir producto pendiente a stock después de avanzar. | No implementar una conversión posavance por ahora; sí se acordó planificar producción adicional para stock al crear PMP. La reutilización futura de stock ya existente es un proceso distinto. |
| Archivo de notas | Pide que la lógica Java calcule compras, exportaciones y reutilización de inventario productivo. | Se conserva como backlog y se distingue lo ya disponible de lo que aún no cumple el alcance. |

## 3. Glosario del negocio

| Término | Significado operativo |
|---|---|
| **SKU / producto** | Código y ficha del artículo fabricable. La ruta común y el BOM de fabricación se definen aquí por área. |
| **Modelo** | Especificación del producto solicitada por el cliente, por ejemplo motor/cabezal. Pedido y producción conservan cantidad por modelo; el modelo es esencial al ensamblar y repartir despacho. |
| **BOM** | Lista de componentes/materiales por unidad. BOM común por SKU para Habilitación, Mecanizado, Soldadura y Pintura; componentes de Ensamblaje se determinan por modelo. |
| **Pedido** | Demanda comercial de un cliente. Cada detalle identifica SKU, modelo y cantidad. |
| **PMP** | Plan Maestro de Producción: cabecera que agrupa varias OP y fija secuencia/prioridades del plan. |
| **OP** | Orden para fabricar un SKU. Puede agrupar demanda de distintos pedidos y modelos de ese SKU y producción adicional de stock. |
| **Lote** | Segmento de cantidad de una OP para poder separar flujos (pedido/stock, urgencia y hasta dónde fabricar). Es una referencia operativa, no una fase ni un modelo. |
| **Avance** | Evento inmutable que registra unidades enteras procesadas en un área, horas reales y, cuando aplica, los movimientos de BOM y de inventario productivo resultantes. |
| **Inventario de almacén** | Materiales e insumos consumibles; su saldo cambia mediante compras, consumo y ajustes registrados. |
| **Inventario de producción** | Unidades fabricadas que esperan el siguiente proceso o despacho; las fases con saldo son HABILITADO, PINTADO y ENSAMBLADO. |
| **Stock / pendiente de pedido** | Clasificación del saldo productivo. STOCK es general; PENDIENTE_PEDIDO se mantiene asociado a demanda que aún debe despacharse. |
| **Atendido** | Estado derivado de despachos que cubren íntegramente las cantidades de todas las líneas activas del pedido. Un avance o una OP terminada no significa atendido. |

## 4. Reglas generales de datos

- Hora de registro: se acordó que la hora de registro provenga de la base de datos. El DDL usa defaults como `CURRENT_TIMESTAMP`, y los repositorios de movimientos observados omiten la columna de hora al insertar. Auditar cada nuevo camino de escritura y no usar reloj del navegador para el historial.
- Fecha/hora de negocio y hora de auditoría son cosas distintas. Fechas de emisión/requerimiento pueden ser ingresadas por el usuario; `registrado_en`/timestamps deben generarse en MySQL.
- Una operación que consume materiales debe validar disponibilidad y registrar el movimiento de producción, la salida de BOM y el saldo nuevo en una transacción. Si una parte falla, toda la operación falla.
- Idempotencia: las rutas que crean movimientos deben impedir duplicar efectos si el cliente reintenta por timeout. El usuario no debe resolver duplicados borrando historial.
- Concurrencia: la disponibilidad consultada debe ser la misma que se protege al actualizar; bloquear/serializar filas de saldo en una transacción cuando corresponda.
- Usar claves foráneas e índices del esquema; no desactivar safe updates como forma de corregir una consulta. Para updates SQL, usar condición sobre PK o preparar un script de continuación explícito.
- CRUD completo es deseable para datos maestros, pero una relación histórica/productiva usada debe bloquearse o manejarse con baja lógica. Nunca ofrecer CRUD destructivo de movimientos inmutables.

## 5. Arquitectura y conexiones

### Stack y ejecución

- Backend Java con Spring Boot, Spring MVC, Spring Data JPA/Hibernate y MySQL Connector/J; wrapper Maven en `Back End/mvnw.cmd`.
- Frontend HTML, CSS y JavaScript nativo servido por Spring desde `src/main/resources/static`.
- Puerto local configurado usualmente en `8080`; URL `http://localhost:8080/`.
- Configuración sensible por variables de entorno (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT`); no copiar secretos a SQL, manuales, consola compartida ni frontend.
- La aplicación apunta a `hrgconstrumet`. El workspace contiene varios dump/DDL y esquemas históricos; validar la URL activa antes de cualquier migración.
- Hibernate está configurado sin autoactualización de esquema (`ddl-auto=none` en el manual anterior); migraciones y estructura deben ser explícitas.
- Front usa rutas relativas `/api/...`; no conecta directamente a MySQL.
- Sesión por cookie HTTP-only y token CSRF para escrituras según configuración actual. La mayoría de APIs requieren sesión. Distinguir 401/403 de un fallo de JavaScript o de SQL.

### Capas Java

Raíz: `src/main/java/pe/hrg/construmet/`.

| Paquete | Responsabilidad prevista/actual |
|---|---|
| `controlador/` | Endpoints HTTP, binding de parámetros y conversión de request a comandos. |
| `dto/` | Contratos de entrada/salida y proyecciones transportadas a la interfaz. |
| `servicio/` | Reglas de dominio, validaciones y límites transaccionales. |
| `entidad/` | Entidades JPA y correspondencia con tablas. |
| `repositorio/` | Repositorios Spring Data para persistencia. |
| `persistencia/` | Adaptadores JPA/SQL nativo usados donde la forma actual del esquema o las consultas lo requieren. |
| `modelo/` | Tipos y estructuras compartidas/legadas; reducir su uso en contratos nuevos. |
| `comun/`, `configuracion/` | Errores comunes, sesión, seguridad, serialización y configuración. |

Ruta de petición: `Controlador → Servicio → Repositorio/Adaptador de persistencia → MySQL`. Los controladores no deben cargar reglas de saldo/consumo. La arquitectura está más separada que el diseño inicial, pero hay código de versiones anteriores y servicios SQL nativos junto con JPA. No afirmar que cada módulo está completamente migrado a JPA ni eliminar paquetes `conexiones`, `logica`, `negocio` u otros legados sin análisis de referencias.

### Conexión y diagnóstico

1. Confirmar proceso/puerto (`8080`) y el log de arranque Spring.
2. Confirmar URL/schema MySQL efectivo (`hrgconstrumet`) sin imprimir password.
3. Confirmar `SELECT DATABASE(), VERSION(), @@session.time_zone;` en la conexión de la app.
4. Para 500, leer excepción Java de servidor y sentencia/constraint implicada; la consola del navegador solo muestra el efecto HTTP.
5. Para 401/403, revisar cookie y CSRF; para 404, ruta/controlador y scripts; para 409/422, conflicto/regla validada.

## 6. Mapa de la base de datos

DDL base del workspace: `Base de Datos Mysql/hrgconstrumet.sql`. Contiene 23 tablas en el diseño inicial consolidado. El DDL base y las migraciones posteriores no necesariamente describen exactamente el servidor actual. Antes de cambiar aplicación o SQL, comparar `information_schema` con todos los DDL aplicables.

| Área | Tablas | Para qué sirven |
|---|---|---|
| Maestros | `cliente`, `proveedor`, `trabajador`, `usuario` | Catálogos, personal y autenticación. |
| Productos | `producto`, `producto_modelo`, `inventario`, `producto_detalle` | SKU, especificaciones, materiales y BOM por SKU/área o modelo/ensamblaje. |
| Comercial | `pedido`, `pedido_detalle` | Cabecera y líneas con producto/modelo. |
| Abastecimiento | `orden_compra`, `detalle_orden_compra`, `compras` | Solicitud de compra y sus recepciones parciales. |
| Planificación | `orden_maestra_produccion`, `orden_produccion`, `orden_produccion_modelo`, `lote_produccion` | PMP, OP por SKU, distribución de cantidad por modelo/destino y particiones operativas. |
| Producción | `inv_produccion`, `registro_inv_produccion` | Saldos productivos e historial de avances/cambios/despachos. |
| Materiales | `registro_inv` | Kardex y consumo de inventario de almacén. |
| Entregas | `orden_entrega`, `detalle_orden_entrega` | Documentación y detalle de entregas/despachos según el flujo implementado. |

### Relaciones y distinciones

- `cliente → pedido → pedido_detalle`; el detalle referencia SKU y modelo compatible con ese SKU.
- `producto → producto_modelo`; `producto_detalle` contiene componentes. El objetivo vigente es BOM de proceso por SKU y BOM de ensamblaje asociado a modelo. El DDL/migraciones deben preservar esa distinción, por ejemplo BOM común con `id_modelo IS NULL` e ítems de ensamblaje con modelo, además de FK `id_producto`.
- `inventario` representa artículos/insumos; `registro_inv` representa movimientos de sus saldos. No son inventario productivo.
- `orden_maestra_produccion → orden_produccion → orden_produccion_modelo → lote_produccion` representa agrupación del plan, SKU fabricado, cantidades por modelo/destino y lotes.
- `inv_produccion` representa saldo, no la historia. `registro_inv_produccion` representa hechos inmutables. Las dos tablas no son intercambiables.
- En el inventario productivo una fila debe poder identificar como mínimo OP, producto/modelo según la fase, lote, fase, clasificación y cantidad. El DDL actual y las migraciones se han ido ampliando; comprobar sus claves exactas antes de formular SQL.
- `registro_inv` (kardex de materiales) no es `registro_inv_produccion` (historial de producción).
- `orden_entrega` y `detalle_orden_entrega` son documentación de entrega; la fuente de unidades atendidas son los movimientos de despacho vinculados al detalle de pedido.
- No existe un módulo separado de tiempos; tiempos estándar se guardan en columnas de `producto`.
- No reintroducir `precio_unit` eliminada ni tablas previamente descartadas (capacidad_plan maestro, asistencia, `registro_despacho_detalle` separado) sin petición y diseño explícitos.
- No hay triggers de negocio. No asumir cascadas de borrado: varias relaciones usan `RESTRICT` y requieren baja lógica.

### Migraciones pertinentes del workspace

- `Base de Datos Mysql/2026-10-20-lote-producto-directo.sql`: agrega y llena `lote_produccion.id_producto`, manteniendo el vínculo histórico `id_op_modelo`.
- `Base de Datos Mysql/2026-10-20-bom-comun-sku-continuar.sql`: completa índice/FK de producto en `producto_detalle`, llena `id_producto`, hace opcional `id_modelo`, copia BOM común de áreas a filas sin modelo y desactiva filas repetidas preexistentes de esas áreas.
- Ambos archivos usan consultas de `information_schema` para tolerar algunas ejecuciones repetidas. **No** demuestran que se ejecutaron; verificar columna, índice, FK, conteo de NULL, datos duplicados/desactivados y versión actual del backend.
- Errores anteriores de MySQL Workbench: `1175` safe update al modificar sin condición PK; `1060` columna duplicada tras reintento; `3750` tabla temporal sin PK cuando `sql_require_primary_key=ON`; `1137` por reabrir una tabla temporal. La solución es preparar scripts continuables, validar paso previo y evitar añadir columnas/tablas temporales sin claves cuando el servidor las exige. No ejecutar a ciegas el bloque que falló desde el inicio.

## 7. Flujo completo de planta

```text
Catálogo SKU + modelo + BOM + tiempos
                │
                ▼
Pedido (detalle SKU + modelo + cantidad entera) ──► importar CSV/XLSX
                │
                ▼
PMP (consolida demanda de SKU/modelo de uno o varios pedidos)
                │
                ▼
OP por SKU (cantidades separadas por modelo + producción stock)
                │
                ▼
Lotes (partición por cantidad/destino/fase/urgencia y secuencia)
                │
                ▼
Habilitación → Mecanizado opcional → Soldadura → Pintura
                │                                           │
                │                          ┌────────────────┴────────────┐
                │                          ▼                             ▼
                │                 Ensamblaje por modelo       sin Ensamblaje:
                │                 (reparte por lotes)          queda ENSAMBLADO
                │                          └────────────┬────────────────┘
                │                                       ▼
                └──────────────────────────────► Inventario productivo
                                                        │
                                                        ▼
                                        Despacho con reparto explícito a pedido
                                                        │
                                                        ▼
                                     Detalle atendido solo según despacho real
```

Habilitación, Soldadura y Pintura forman la ruta obligatoria indicada por el usuario. Mecanizado y Ensamblaje son opcionales según la configuración/datos del producto/modelo. Mecanizado y Soldadura no crean un almacén intermedio. La existencia o ausencia de cuadro/avance debe derivarse de la configuración aplicable, no de una ruta genérica fija.

## 8. Pedidos y pedidos por Excel

### Crear y editar pedido

1. Elegir cliente, código/fechas y agregar líneas.
2. Cada detalle es SKU + modelo compatible + cantidad entera. Repetir SKU con otro modelo es válido y son líneas distintas.
3. En validación, confirmar que producto/modelo estén activos y correspondan; validar cantidad positiva, enteros y consistencia del payload.
4. Editar/eliminar solo mientras referencias/historial no lo impidan. Una OP creada puede bloquear la modificación del modelo que usa. Un pedido con despacho/historial no debe eliminarse físicamente.
5. Estado “Atendido” solo depende de despachos verificables que cubren cada línea. Un detalle parcial o totalmente pendiente no está atendido. La UI debe mostrar “En proceso” mientras su fabricación/despacho siga pendiente, pero hay una brecha de datos: se decidió asignar las unidades de una OP a líneas de pedido recién al despachar y el esquema no guarda vínculo PMP/OP↔detalle de pedido. Por eso la OP no puede demostrar por sí sola qué pedido está en producción. No inventar asignaciones para resolver la etiqueta: definir una regla de estado derivada que no reserve cantidades o mantener una etiqueta comercial distinta hasta disponer de evidencia. Esta decisión afecta visibilidad, no la regla de despacho.

### Importación CSV/XLSX

- Backend procesa la primera hoja de `.xlsx` vía Apache POI y comparte el flujo de validación/importación con CSV; hay límite de filas/columnas y tamaño de archivo en servicio/controlador. La importación debe ser atómica o reportar claramente qué se aceptó; nunca duplicar pedidos silenciosamente.
- Confirmar encabezados requeridos, fila de cabecera, fechas Excel, cantidades enteras, RUC/código de cliente, SKU, código de modelo y tratamiento de filas vacías/duplicadas.
- El formato esperado debe leerse desde `PedidoV4Servicio` y mostrarse en ayuda/plantilla descargable; el Excel no debe interpretarse de forma especulativa.
- Falta una prueba funcional completa de importación con datos representativos contra una BD descartable, incluyendo errores y doble envío.

## 9. PMP, OP y lotes

1. PMP agrupa varias OP y define secuencia/prioridad del plan.
2. Selección de demanda puede incluir el mismo producto en varios pedidos y con distintos modelos. Al consolidar, el backend agrupa por SKU en una OP y conserva subtotales por modelo, pedido de origen y destino donde aplique.
3. El reparto a pedido no queda reservado al crear el PMP; usuario indica a qué detalle se despachan unidades más adelante.
4. Producción adicional para stock se planifica en el PMP indicando producto/modelo necesario y fase objetivo. Las unidades recorren áreas aplicables de la ruta antes de convertirse en saldo stock de esa fase.
5. La cantidad de producto por OP/modelo/lote debe ser entera, positiva y conciliada: suma de lotes ≤ asignación planificada; toda unidad planificada termina como saldo, despacho o producción completada trazable.
6. Los lotes dividen OP para prioridades, urgencias, destinos, rutas/fases objetivo y reanudación parcial. Se pueden reordenar/dividir antes de avances; tras registrar historial debe protegerse la secuencia histórica.
7. Antes de ensamblaje, el formulario debe seleccionar lote, no modelo. La relación del lote con el producto debe permitir encontrar el BOM común y ruta sin pedir un modelo al operario.
8. Ensamblaje solicita modelo, y servicio identifica lotes compatibles con saldo/orden de la OP; aplica reparto FIFO por orden configurada. Capturar el orden exacto en base/API, no inferirlo por orden accidental de consulta.
9. Para modelos que no llevan ensamblaje, terminar Pintura coloca el producto como `ENSAMBLADO` listo para despacho, aunque el registro de Ensamblaje no exista.

**Invariante:** nunca sumar avance previo con saldo reutilizado de forma que duplique unidades, consumir materiales dos veces por la misma pieza, ni planificar por encima de demanda/stock objetivo sin una acción explícita.

## 10. Avances, BOM y consumo

### Áreas y elegibilidad

| Área | Requisito y efecto |
|---|---|
| HABILITACIÓN | Obligatoria. Consume BOM común de esa área; al completarse la porción, genera/actualiza saldo `HABILITADO`. |
| MECANIZADO | Opcional si el producto tiene componentes/configuración para el área. Consume BOM de mecanizado; no crea saldo de almacén propio; habilita el área posterior. |
| SOLDADURA | Obligatoria. Consume BOM de soldadura; no crea saldo de almacén propio; habilita Pintura. |
| PINTURA | Obligatoria. Consume BOM de pintura. Con ensamblaje posterior crea saldo `PINTADO`; sin ensamblaje, crea saldo `ENSAMBLADO` listo para despacho. |
| ENSAMBLAJE | Opcional por modelo. Solicita modelo; consume BOM de ensamblaje de ese modelo y crea saldo `ENSAMBLADO`. Java reparte el lote/las unidades según la secuencia de lotes elegibles. |
| DESPACHO | Acción comercial posterior, no área productiva para adelantar. Retira `ENSAMBLADO` pendiente de pedido y registra reparto de detalle. |

Mecanizado no debe aparecer para una configuración que no lo lleva. Ensamblaje solo aparece cuando aplica; su ausencia no puede dejar unidades bloqueadas tras Pintura. Las áreas y sus códigos en BD/API/UI deben normalizarse (por ejemplo `HABILITACION` sin tilde en clave y texto acentuado en pantalla).

### Cálculo y validación

- Para cada fila BOM activa correspondiente al SKU/área (o SKU+modelo para Ensamblaje), consumo = unidades enteras avanzadas × cantidad decimal por unidad.
- El avance solo consume componentes del área registrada; componentes de otras áreas no se descuentan prematuramente.
- Consultar stock libre, BOM, avance anterior y saldo del lote antes de escribir. Si faltan insumos y se piden `n`, calcular el máximo integral posible para todos los componentes; informar déficit por artículo y permitir confirmar explícitamente el máximo. No truncar/guardar automáticamente.
- Si algún material no alcanza ni para una unidad, el máximo es cero y no se registra avance.
- Validar que la cantidad no exceda lote pendiente ni salte una etapa obligatoria anterior. La transferencia desde inventario productivo existente tiene una regla separada; no se interpreta como avance nuevo ni dispara consumo.
- En una transacción, registrar avance productivo, movimiento(s) de materiales, actualización de saldo/fase, horas, referencia a OP/lote/modelo y usuario/clave idempotente requeridos. Rechazar duplicado de idempotencia sin repetir efecto.
- Avances aceptados no son editables ni eliminables. La vista de Registros de Producción es de consulta y filtros; “abrir producción” debe navegar al PMP/OP referenciado.
- Todos los timestamps de registro se asignan desde la BD. No confiar en hora local del navegador ni aceptar `registrado_en` arbitrario desde requests.

## 11. Inventario de producción y reutilización

### Saldos normales de ruta

Una unidad entra al saldo de fase al completar su área de almacenamiento: `HABILITADO`, `PINTADO` o `ENSAMBLADO`. Mecanizado y Soldadura se ven como avances en el historial, pero no mantienen saldos por área. Cada movimiento debe conservar OP, producto, lote, fase, clase y cantidad para poder rastrear procedencia. Al continuar por ruta, se mueve/descuenta el saldo anterior y aumenta el siguiente, registrando el hecho histórico en vez de sobrescribir el pasado.

La clasificación `STOCK` y `PENDIENTE_PEDIDO` no equivale a fase. Por ejemplo, saldo `PINTADO` puede ser stock o estar pendiente de pedido. Un pedido no se atiende al crear un saldo productivo.

### Cargar saldos existentes en otro PMP (función acordada, brecha pendiente)

Flujo objetivo:

1. En la preparación del PMP, buscar saldos `STOCK` realmente disponibles en `inv_produccion` y mostrar producto, modelo cuando se requiera, lote, fase, unidades, OP de origen y secuencia.
2. Usuario selecciona solo cantidades disponibles. Java vuelve a validar y bloquea los saldos durante la operación para que dos planes no tomen las mismas unidades.
3. Crear en la OP/lote destino una asignación/traslado trazable, relacionando saldo/movimiento origen con PMP/OP/lote destino, usuario y hora de BD.
4. Reducir/reclasificar el saldo origen e incrementar el avance/saldo de la ruta destino según la fase que ya alcanzó; no consumir de nuevo los componentes ya descontados.
5. Registrar evento inmutable con cantidades enteras y clave idempotente; todo el traslado debe ser transaccional. Si la nueva ruta requiere fases posteriores, continuar solo por las fases que faltan.
6. Verificar que sumar origen remanente + destino asignado conserve exactamente el saldo antes del traslado, y que el material no aparezca simultáneamente libre en dos planes.

**Estado:** está acordado seleccionar únicamente cantidades disponibles y tratarlas como avance del nuevo plan; el flujo completo de transferir/reclasificar y su trazabilidad no debe darse por terminado sin endpoint, persistencia, UI y pruebas E2E. Hace falta revisar si el esquema actual puede expresar origen/destino e idempotencia; si no, agregar una migración aditiva (tabla/evento o columnas) sin triggers y antes de adaptar el servicio.

## 12. Ensamblaje y despacho

### Ensamblaje

- UI elige modelo, área, unidades enteras y horas reales. No pide lote.
- Backend toma lotes elegibles del mismo SKU/modelo que hayan alcanzado Pintura y aún tengan unidades pendientes de ensamblar, en la secuencia de la OP acordada.
- Reparte las unidades entre lotes sin sobrepasar saldo. Calcula BOM de ensamblaje de modelo y consume componentes por cada unidad asignada.
- Horas reales se prorratean según unidades por lote. Debido al redondeo decimal, la última porción absorbe residuo para que la suma sea exactamente igual a las horas introducidas.
- Si BOM no alcanza para toda la cantidad, calcular máximo, presentar faltantes y esperar confirmación del usuario antes de registrar.
- Cada segmento debe quedar rastreable al lote y modelo, aunque la interfaz haya solicitado solo el modelo.

### Despacho

- Solo saldo disponible `ENSAMBLADO` y con clasificación elegible para cubrir el detalle (no consumir stock general como si perteneciera a un pedido).
- Usuario indica manualmente el reparto a los detalles de pedido: pedido, línea SKU/modelo y cantidad. Una OP puede cubrir múltiples pedidos/clientes, así que no inferir reparto.
- Validar compatibilidad de producto/modelo, saldo por fase/clase/lote y pendiente de la línea de pedido.
- Descontar inventario productivo, registrar movimiento de despacho ligado a detalle de pedido/entrega y actualizar resultado derivado en una transacción.
- `cantidad_atendida` se deriva de despachos registrados verificables; no es un campo que una pantalla o estado de OP pueda marcar libremente.
- Pedido pasa `ATENDIDO` solo cuando todas sus líneas activas quedaron completamente despachadas. Parcial permanece en proceso. La OP puede terminar antes de que se despache.
- Movimiento de despacho y registros de entrega son inmutables conforme al historial; ajustes requieren un flujo explícito, no edición manual del registro histórico.

## 13. Compras e inventario de almacén

### Inventario general

- Una sola vista de materiales/insumos con rubro/tipo/familia y filtros; los tipos incluyen almacén general, materia prima, pintura, ensamblaje y los valores normalizados reales del catálogo.
- CRUD de ficha de artículo no es ajuste de saldo. Las entradas, consumos, entregas de consumible y ajustes deben generar movimientos de kardex mediante Java.
- El consumo de BOM es movimiento distinto a una entrega de consumible.
- `registro_inv` es el historial de entradas/salidas/ajustes y debe permitir rastrear origen (compra, producción, usuario, referencia) según campos disponibles.

### Orden de compra

- `orden_compra` agrupa líneas `detalle_orden_compra`; selección de `comprado` (boolean) está en cada detalle.
- Permitir recepciones parciales: cada cantidad recibida suma stock inmediatamente y crea movimiento de entrada. `comprado`/estado de línea se calcula según lo recibido y cantidad pedida; el checkbox no debe incrementar inventario sin movimiento de recepción.
- Validar que recepción sea positiva y no rebase saldo pendiente; transacción de recepción + kardex + estado.
- Pruebas pendientes pedidas: creación/edición/cierre, recepción parcial y total, duplicados, stock, kardex y exportaciones.
- Las exportaciones de Excel y órdenes de entrega deben comprobar el formato real: el hecho de que un CSV abra en Excel no lo hace `.xlsx`.

### Cálculo de compras requerido

En las notas se pidió elegir uno o varios PMP; Java calcula materiales BOM requeridos según cantidades y áreas que faltan, descuenta conceptualmente saldos de inventario de materiales y fases productivas disponibles, agrupa faltantes por producto/almacén/tipo y exporta informe detallado por producto, por tipo de almacén y total. Mantener el cálculo como simulación (no mutar saldos ni crear OC automáticamente). El resultado debe indicar supuestos, BOM/fase considerada y existencias usadas. La ruta `/api/produccion/maestras/calcular-compras` existe; verificar su alcance y formato actual frente al requerimiento, que puede ser menor que lo descrito.

## 14. Simulador y tiempos

- No hay módulo separado “Tiempos”: editar tiempos estándar dentro de Productos.
- Tiempos estándar de producción están asociados al producto/área, no hay variante de tiempo por modelo.
- Horas estándar por unidad se usan en la simulación; horas reales se capturan en los avances. Estas magnitudes no deben confundirse.
- Dotación se consulta desde trabajadores activos asignados a cada área según el modelo actual. La UI puede ofrecer escenarios; los cambios de escenario no actualizan trabajadores ni guardan resultados como producción.
- La simulación es cálculo, no evento persistido ni avance. El flujo del plan permite que cada área procese la siguiente orden cuando tenga capacidad/unidades disponibles; no se debe bloquear planta esperando que toda una OP termine antes de entrar la siguiente.
- El servicio existente calcula cargas/disponibilidad por área a partir de tiempos, cantidades pendientes y personas. Verificar si implementa secuencia temporal completa o solo capacidad agregada por área; no llamarlo simulador de calendario/colas si devuelve solo suma de horas.
- Requisito anotado: cálculo de órdenes de compra por PMP debe tomar en cuenta fases de inventario productivo y BOM aún no consumido. Es funcionalidad diferente al simulador de capacidad.

## 15. Módulos del frontend

Frontend estático en `Back End/src/main/resources/static/`:

- `index.html`: login.
- `dashboard.html`: shell/navegación principal.
- `css/tokens.css`, `shell.css`, `components.css`, `forms.css`, `responsive.css`, `modules/`: estilos separados por responsabilidad; todavía puede existir `styles.css` como legado/base.
- `js/app-bootstrap.js`: inicio de aplicación.
- `js/app-navigation.js`: menú, navegación entre vistas y carga perezosa.
- `js/app.js`: composición y compatibilidad central. Sigue siendo un punto a vigilar y reducir gradualmente con pruebas, no borrarlo sin revisar dependencias globales.
- `js/api.js`: cliente común HTTP, sesión/CSRF, manejo de errores y caché.
- `js/controllers/*-screen-controller.js`: controladores de pantalla por módulo.
- `js/views/*`: renderizado/diálogos y vistas puntuales.
- `js/models/*`: formateo/modelos de dominio ligeros y cálculos de presentación no autoritativos.
- `js/shared/`: helpers de formato, feedback, modal y descarga.

Módulos que la navegación debe exponer con su flujo propio: Inicio, Pedidos, Productos (incluye modelos, BOM, costo de producción calculado desde BOM y tiempos), Clientes, Proveedores, Compras, Inventario, Registro de Inventario, PMP/OP/Producción, Inventario de Producción, Registros de Producción, Trabajadores, Usuarios y reportes. No mostrar módulo Tiempos separado ni inventarios de producción separados PH/ET/PT.

Para mejorar tiempo de carga, conservar carga por módulo y evitar descargar/renderizar funcionalidades que no se abren. Evitar globales con nombres ambiguos y ordenar responsabilidades: controlador de pantalla coordina, vista dibuja, `api.js` transporta; reglas de negocio permanecen en Java. Tras una mutación, invalidar caché de las vistas afectadas. Escapar texto del usuario al generar HTML.

## 16. API y mapa del código

Los controladores son la fuente de verdad de rutas/DTOs. Rutas principales observadas al corte:

| Dominio | Rutas representativas |
|---|---|
| Sesión | `/api/auth/login`, `/api/auth/session`, `/api/auth/logout`, `/api/auth/bootstrap` |
| Catálogos | `/api/clientes`, `/api/proveedores`, `/api/productos`, `/api/productos/{id}/modelos`, `/api/productos/{id}/tiempos` y CRUD asociado |
| Pedidos | `/api/pedidos` CRUD; `/api/pedidos/importar-csv`; `/api/pedidos/importar-excel` |
| Compras | `/api/compras/ordenes`; enviar; recepción por detalle |
| Inventario | `/api/inventario` CRUD, `/catalogos`, `/todos`, `/{id}/movimientos`, `/registros`, entregas de consumible |
| PMP | `/api/produccion/maestras` CRUD/consulta, secuencias, dividir lote, simular capacidad, calcular compras |
| OP | `/api/produccion/ordenes`; consultar; iniciar; registrar/listar avances; consultar líneas y registrar despachos |
| Inventario de producción | `/api/produccion/inventario` consulta de saldos |
| Registros de producción | `/api/produccion/registros` consulta de historial |
| Personal | `/api/trabajadores`; rutas de personal por OP existen, pero el controlador actual responde no disponible |
| Ensamblaje legado | `/api/ensamblaje/inventario` incluye endpoints de componentes/modelos; revisar si cada ruta sigue siendo consumida antes de mantener/retirar |

Respuestas de errores deben dar código/mensaje útil para reglas como máximo producible, saldo insuficiente, fase anterior faltante o modelo incompatible. No mostrar stack trace al usuario; conservar detalles internos en logs. Especificación OpenAPI no se asume completa.

## 17. Estado comprobado y brechas

### Comprobado en código/workspace al corte

- Se reorganizaron carpetas Java en `controlador`, `dto`, `entidad`, `modelo`, `persistencia`, `repositorio`, `servicio`, `comun`, `configuracion`; aún coexisten elementos legados.
- Frontend contiene bootstrap/navegación, módulos de controlador/vista/modelo y API común; `app.js` conserva compatibilidad/composición y requiere lectura antes de cambios.
- Hay controladores separados de PMP, ejecución de OP, inventario productivo e historial productivo.
- Se incorporó lectura `.xlsx` en backend y endpoint separado de CSV; esta verificación reciente mostró pruebas de Java aprobadas y pruebas JS aprobadas (ver los reportes/outputs de la sesión correspondiente; volver a correr antes de un release, no inferir por este manual).
- Se corrigió la navegación desde Registros de Producción para que resuelva el callback o `window.HRG_APP?.navigate` y valide id antes de navegar; pruebas JS añadidas para cubrir el comportamiento.
- Se hizo navegación manual en navegador desde registro productivo hacia la vista PMP/OP referenciada; las vistas cargaron y la consola no mostró errores en esa prueba. No se mutaron datos.
- Migraciones SQL de octubre 20 preparadas para la relación directa lote→producto y BOM común por SKU. Su ejecución en base de datos no está certificada por el archivo en sí.
- Inventario y Registro de Inventario tienen vistas dedicadas; inventario productivo e historial productivo también tienen vistas dedicadas de consulta.
- Los movimientos de inventario observados generan timestamps desde defaults SQL/lectura posterior; se debe auditar cualquier nuevo insert.

### Parcial, no demostrado o pendiente

| Estado | Tema | Qué falta para marcarlo terminado |
|---|---|---|
| **Pendiente crítico** | Usar saldo `STOCK` existente como entrada/asignación de PMP nuevo | Diseño de trazabilidad origen/destino, migración aditiva si hace falta, servicio transaccional con bloqueo/idempotencia, UI de selección, no doble consumo y pruebas concurrentes/E2E. |
| **Parcial** | Lote independiente del modelo en áreas anteriores a ensamblaje | Verificar FKs/DTO/servicio/UI reales; nuevos lotes por producto/destino/fase; preservar historial con `id_op_modelo` existente; quitar selector de modelo de áreas previas sin perder modelo necesario para reparto posterior. |
| **Parcial** | BOM común por SKU | Confirmar migración aplicada; auditar duplicados activos, filas sin `id_producto`, ensamblaje por modelo, descuentos por área y costo por producto/modelo. |
| **Pendiente de aceptación** | Pedido de principio a fin | Pruebas de validaciones, líneas SKU+modelo, edición/borrado restringido, XLSX/CSV, errores API y cantidad atendida solo por reparto de despacho. |
| **Brecha funcional** | Estado “En proceso” del pedido durante fabricación | No existe asignación persistida pedido↔OP antes del despacho por decisión del usuario. Definir presentación/estado derivado sin reservar ni atribuir unidades antes de que el usuario reparta el despacho. “Atendido” sí tiene fuente clara: despacho. |
| **Pendiente de aceptación** | Flujo productivo E2E de todas las rutas | Crear datos en base de pruebas y recorrer opcional sin mecanizado / con mecanizado; con ensamblaje / sin ensamblaje; pedido/stock; falta BOM; parcial; despacho repartido. |
| **Parcial** | Exportaciones | Compra y orden de entrega están solicitadas; revisar si son CSV o XLSX real, contenido por producto/almacén/total, y exportar PDF según notas. |
| **Parcial** | Cálculo de compra por uno o varios PMP con inventario productivo | Verificar deducción de trabajo en fase, insumos por área restante, resumen por almacén/producto y PDF. El cálculo no debe mutar inventario. |
| **Pendiente de auditoría** | Hora BD en todos los registros | Enumerar cada INSERT de avances, consumo, fase, despacho, OC, recepción y entrega; comprobar defaults y confirmar valor devuelto por MySQL. |
| **Pendiente de aceptación** | Orden de compra y recepciones | Pruebas de boolean comprado, recepciones parciales, inventario/kardex e idempotencia; exportación.
| **Parcial** | Arquitectura y rendimiento frontend | Medir carga por módulo, eliminar errores globales, revisar tamaño/duplicación de `app.js`, pruebas responsive y caché.
| **Incompleto/legado** | CRUD general | Enumerar recursos expuestos sin GET/PUT/DELETE, restricciones por historial, baja lógica y mostrar todos los datos útiles; usuario pidió que todos los datos fueran visibles y editables donde sea seguro.
| **Incompleto** | Asignación de personal a OP | Controlador de personal productivo devuelve no disponible; decidir si el simulador usa solo dotación por área o si hace falta asignación persistida. No inventar tabla de asistencia.

La última comprobación automatizada resumida en la sesión anterior: 66 pruebas Java y 37 pruebas JavaScript aprobadas, además de la navegación manual descrita arriba. No equivale a pruebas integrales de todas las APIs contra base de prueba ni a la totalidad de combinaciones de planta. Reejecutar comandos cuando se retome el código; este manual no registra un nuevo run.

## 18. Plan de trabajo por prioridad

### P0 — coherencia de inventario productivo

1. Dibujar el modelo de eventos necesario para saldo preexistente que entra a PMP y fijar dónde se asigna la demanda de pedido; conservar inmutabilidad.
2. Verificar DDL de `inv_produccion`, `registro_inv_produccion`, lote/OP y el código actual. Proponer migración aditiva con FKs/índices/idempotencia antes de tocar servicio.
3. Implementar previsualización de unidades disponibles, concurrencia segura, movimiento origen/destino y saldo conciliado.
4. Añadir pruebas unitarias de servicio y persistencia, más integración contra schema desechable: traslado parcial, traslado total, dos PMP concurrentes, reintento duplicado, fases distintas, ensamblaje de modelos diferentes, rollback y no doble consumo.

**Criterio de cierre:** origen libre + unidad asignada = saldo inicial; solo una asignación gana bajo concurrencia; BOM usado en la primera fabricación no se descuenta por segunda vez; historial identifica origen y destino.

### P0 — lotes/BOM/ruta

1. Consultar esquema real y completar migración lote→producto/BOM SKU solo si faltan objetos. Evitar duplicar columnas/índices/FKs al reintentar.
2. Auditar datos BOM agrupados por SKU, modelo y área; resolver categorías pendientes antes de activar consumo.
3. Alinear DTO, consulta de lotes y UI: lotes solos en fases previas; ensamblaje por modelo con reparto por secuencia.
4. Añadir matrices de ruta y máximo producible para productos con y sin mecanizado/ensamblaje.

**Criterio de cierre:** pantalla, API, saldo y kardex describen los mismos lotes/áreas; cada avance usa el BOM correcto una sola vez.

### P1 — aceptación E2E por ambiente de pruebas

- Preparar una BD aislada de pruebas con SKU, dos modelos, BOM por varias áreas, BOM de ensamblaje distinto, stock de material suficiente e insuficiente, dos pedidos/clientes, trabajador por área.
- Crear/importar pedido; agrupar en PMP; añadir unidades de stock; dividir y ordenar lotes; avanzar parcial; provocar BOM insuficiente y confirmar máximo; usar stock productivo preexistente; ensamblar reparto de lotes y horas; probar modelo sin ensamblaje; despachar cantidades a varias líneas; verificar estados/saldos/kardex/historial.
- No usar datos reales de producción para pruebas destructivas. No generar movimientos ficticios en la BD del usuario sin autorización explícita y ambiente aislado.

**Criterio de cierre:** cada caso compara request, respuesta, historial y saldos en SQL; no hay doble conteo, consumo incorrecto, error JS, endpoint 5xx ni desincronización visual.

### P1 — compras/exportación

- Probar checkbox comprado con recepción completa y parcial; movimientos y exportación.
- Completar cálculo de compras desde uno o varios PMP restando saldos de producción y materiales ya disponibles, tomando en cuenta la fase que falta.
- Definir formatos de salida separados: XLSX auténtico si requerido y PDF con desglose SKU, tipo de almacén y total. No llamar Excel al CSV sin aclaración.
- OP debe poder exportar su orden de entrega/BOM completo por cantidad, agrupado como pidió el usuario, sin ejecutar despacho ni modificar saldo.

### P2 — limpieza gradual y rendimiento

- Identificar clases/rutas JS/Java legadas mediante búsqueda de consumidores y pruebas antes de mover/borrar.
- Reducir `app.js` por módulos con una extracción por iteración y pruebas de contrato/render.
- Medir: tiempo hasta dashboard, peticiones/red y tiempo de respuesta por API, peso por script y carga de módulos. Optimizar consultas/paginación/caché con invalidación correcta.
- Verificar accesibilidad/viewport/overflow del listado, tablas y modales.

## 19. Migraciones y seguridad de datos

1. Respaldar la BD que corresponda y anotar fecha/esquema/servidor/versión.
2. Confirmar `SELECT DATABASE()` y `information_schema` para tablas, columnas, índices, constraints y triggers existentes. La regla del producto es no añadir triggers.
3. Revisar DDL base `hrgconstrumet.sql`, migraciones aplicables y estado real. Los scripts de base inicial, consolidada y datos ficticios no son intercambiables.
4. Ejecutar migración en copia/ambiente de pruebas primero; tomar resultados de `SELECT` de verificación y conteos antes/después.
5. Para ALTER condicional, revisar tipo, nulabilidad, índice y FK por separado. `ADD COLUMN IF NOT EXISTS` no está disponible igual en todas las versiones/entornos; usar scripts que inspeccionen `information_schema` compatibles con MySQL instalado.
6. Antes de `NOT NULL`/FK comprobar cero nulos y huérfanos. Antes de copiar BOM detectar duplicados y definir clave funcional; evitar `SELECT DISTINCT` como sustituto de una regla de identidad dudosa.
7. Con safe updates, condicionar UPDATE por PK indexada. Evitar apagar safe mode permanentemente. Si se propone cambiarlo temporalmente, explicar alcance y restaurarlo.
8. Los `TEMPORARY TABLE` de trabajo deben tener PK si `sql_require_primary_key=ON`; evitar reabrir la misma temporal múltiples veces en subconsultas MySQL (Error 1137), materializar copia temporal u otra forma.
9. Nunca volver a aplicar scripts iniciales completos sobre una base con datos para “arreglar” un bloque que falló; construir continuación comprobable e idempotente.
10. No afirmar que `hrg_construmet_v3`, `defaultdb` u otros esquemas se eliminaron en el servidor. La petición histórica no acredita ejecución.

## 20. Verificación y guía de diagnóstico

### Verificaciones típicas

Desde `Back End`:

```powershell
.\mvnw.cmd test
node --test src/test/js/*.test.cjs
```

Si el wrapper no funciona por ruta/PowerShell, ejecutar `.\mvnw.cmd test -q` en la raíz del backend. Usar los scripts reales de `package.json` si cambian. No cerrar una tarea indicando “probado” si solo compiló.

Luego, con base de pruebas y aplicación configuradas:

1. Login, sesión y permisos/CSRF.
2. Abrir cada módulo y observar Network y consola.
3. Revisar requests/responses y log backend para endpoints críticos.
4. Ejecutar las matrices de casos de producción en §18 y comparar MySQL antes/después.
5. Probar escritorio y viewport estrecho, navegación y refresco con caché invalidada.

### Errores encontrados antes

| Síntoma | Primera comprobación |
|---|---|
| `...View is not defined` | Orden de scripts, registro de global/export, carga perezosa y nombre referenciado por bootstrap. |
| `navigate is not a function` en Registro de Producción | Resolver callback o API de navegación global documentada y comprobar id antes de invocar. Prueba unitaria + browser. |
| `fechaActualLocalISO is not defined` | Helper faltante/import/global de vista de compras; evitar helper local no compartido. |
| 500 al guardar pedido | Log Spring/excepción SQL/constraint; comprobar nombres DTO/campos FK, modelo y enteros. Mensaje de consola del navegador no basta. |
| Lotes no cargan | Respuesta de `/api/produccion/ordenes`, producto/OP, filtros de etapa y nulabilidad de `id_op_modelo`; revisar que JS maneje arrays/envuelto. |
| Error de safe update 1175 | UPDATE sin PK en WHERE; preparar condición indexada y validar filas objetivo. |
| Columna duplicada 1060 | Inspeccionar `information_schema` y continuar desde el paso aplicable; no reejecutar bloque ALTER. |
| PK requerida 3750 | Agregar PK a tabla temporal/nueva según contrato antes de crear con configuración activa. |
| No hay cambios pero sale 0 rows affected | Confirmar DB activa, datos fuente, filtros, transacción/commit, conteos pre/post y si `INSERT ... SELECT` recibió filas. |
| Modulo no abre con API 500 | Separar problema HTTP/API de error de render; buscar primera excepción Java y revisar referencia de JS. |

## 21. Referencias de continuidad

- Este documento: `Back End/docs/MANUAL_CONTINUIDAD_HRG_COMPLETO_2026-10-20.md` — estado y reglas más recientes de este corte.
- `Back End/docs/MANUAL_CONTINUIDAD_HRG_COMPLETO_2026-10-19.md` — manual maestro inmediatamente anterior; conservar como historia, cotejar cambios de código posteriores.
- `Back End/docs/CONTINUIDAD_COMPLETA_HRG.md` — arquitectura/flujo y decisiones anteriores, algunas ya superadas.
- `Back End/docs/MANUAL_CONTINUIDAD_HRG.md` — manual anterior amplio; tiene documentación histórica y decisiones desactualizadas, no tomar como autoridad en contradicción.
- `Base de Datos Mysql/hrgconstrumet.sql` — DDL base de nueva BD.
- `Base de Datos Mysql/2026-10-20-lote-producto-directo.sql` — migración aditiva lote→SKU.
- `Base de Datos Mysql/2026-10-20-bom-comun-sku-continuar.sql` — continuación/migración para BOM común por SKU.
- Notas originales de Jamir: `C:\Users\Jamir\Desktop\NOTAS JAMIR.docx` — requisitos de carga, pruebas, BOM, lotes, simulación y compras. Su contenido se resume arriba; las aclaraciones posteriores del usuario prevalecen.
- Código fuente de API: `Back End/src/main/java/pe/hrg/construmet/controlador/`; lógica y transacciones en `servicio/`; persistencia en `persistencia/` y `repositorio/`.
- Código frontend: `Back End/src/main/resources/static/js/`; estilos en `Back End/src/main/resources/static/css/`.

### Primera sesión al retomar

1. Leer este manual y confirmar el estado de Git/worktree antes de editar.
2. Consultar la BD activa de pruebas (sin escribir) y comparar migraciones/DDL con `information_schema`.
3. Seguir el pendiente P0 de reutilización de inventario productivo: diseñar primero el evento y las invariantes, después la migración, servicio, UI y pruebas.
4. Ejecutar pruebas existentes antes/después de cada iteración y reportar exactamente qué comprobó cada una.
5. No declarar completo el flujo productivo hasta verificar saldos, BOM, historial, clasificación y despacho de principio a fin en una BD aislada.
