# Manual de continuidad — HRG Construmet

**Actualizado:** 13 de octubre de 2026  
**Proyecto:** `C:\Users\Jamir\Documents\HRG byllama\Back End`  
**Base declarada:** `hrg_construmet_v3`  
**Propósito:** reunir el contexto funcional compartido por el usuario, el recorrido de la aplicación, reglas conocidas, estructura del código, relación con la base de datos, APIs, historial de decisiones y pendientes para continuar el desarrollo sin depender de conversaciones anteriores.

> Este documento separa lo que el usuario definió como proceso de lo que existe en el código y de lo que aún falta verificar en la base desplegada. Los archivos SQL describen la estructura esperada, pero solo consultar `INFORMATION_SCHEMA` del servidor confirma qué migraciones se aplicaron realmente.

## 1. Resumen del sistema

HRG Construmet es una aplicación web de gestión para una planta metalmecánica. El backend está construido con Java, Spring Boot, JPA/Hibernate y MySQL. El frontend estático (HTML, CSS y JavaScript) se sirve desde Spring Boot y consume la API REST.

El sistema conecta estos procesos:

1. Catálogo de clientes, proveedores, trabajadores, productos y materiales.
2. Pedidos de clientes y compras a proveedores, incluyendo recepciones parciales.
3. Lista de materiales (BOM) de fabricación y componentes de ensamblaje.
4. Plan Maestro de Producción (PMP), OP consolidadas, asignaciones a pedidos, stock y lotes.
5. Ejecución y avance por áreas, incluyendo movimientos de inventarios intermedios P.H., E.T. y P.T.
6. Inventarios, kardex, asistencia, reportes e inicio de sesión.

La base almacena el historial de movimientos en tablas de registro; los saldos actuales viven en sus tablas de inventario. Las operaciones críticas actualizan saldo e historial dentro de una misma transacción.

## 2. Arquitectura actual y cómo leer el código

### 2.1 Backend: capas con responsabilidades distintas

Ruta base: `src/main/java/pe/hrg/construmet/`.

| Paquete | Responsabilidad | Ejemplos |
|---|---|---|
| `conexiones/` | Controladores REST, rutas HTTP y DTOs de entrada/salida. No debería calcular reglas complejas ni ejecutar SQL. | `conexiones/produccion/maestra/PlanProduccionControlador.java` |
| `logica/` | Casos de uso, reglas, validaciones y coordinación de transacciones. | `logica/produccion/maestra/PlanProduccionServicio.java` |
| `negocio/` | Conceptos, modelos y contratos propios del dominio. | `negocio/inventario/`, `negocio/compras/` |
| `persistencia/entidad/` | Entidades que mapean tablas MySQL mediante JPA. | `persistencia/entidad/inventario/` |
| `persistencia/repositorio/` | Repositorios Spring Data JPA. | `persistencia/repositorio/catalogos/` |
| `persistencia/adaptador/` | Adaptadores entre los casos de uso y JPA; consultas específicas que necesitan control transaccional. | `persistencia/adaptador/inventario/` |
| `utilidades/` | Errores API, respuestas comunes y utilidades compartidas. | `utilidades/error/ApiExcepcionHandler.java` |
| `configuracion/` | Configuración transversal de Spring. | CORS y codificación de contraseñas. |

Recorrido esperado de una petición:

```text
Pantalla HTML/JS → js/api.js → Controlador REST (conexiones) → Servicio/caso de uso (logica)
                                                        → Repositorio/adaptador JPA (persistencia) → MySQL
```

El controlador traduce HTTP y valida la forma de los datos. El servicio aplica reglas de negocio y `@Transactional`. El repositorio/adaptador persiste y consulta. No exponer entidades JPA directamente como contrato HTTP. El manejo común de excepciones está en `utilidades/error/`.

**Estado real de la arquitectura:** la estructura Java es por capas y la funcionalidad de lotes se ordenó en esas capas. Sin embargo, `PlanProduccionServicio` todavía contiene consultas nativas JPA/SQL para el flujo transaccional, y `static/js/app.js` aún contiene varios controladores y plantillas de módulos. No se ha terminado una separación integral de todos los módulos a repositorios/servicios y controladores JS independientes. No afirmar que todo el sistema ya está completamente refactorizado.

### 2.2 Frontend: responsabilidades actuales

Ruta: `src/main/resources/static/`.

| Archivo | Para qué sirve |
|---|---|
| `index.html` | Entrada/login. |
| `dashboard.html` | Esqueleto del dashboard, navegación, contenedores y orden de carga de scripts. |
| `css/styles.css` | Diseño de escritorio y móvil, componentes, tablas, formularios y modales. |
| `js/api.js` | Cliente HTTP común; rutas, parseo de errores y caché GET. Los cambios invalidan la caché relacionada. |
| `js/login.js` | Flujo visual de autenticación. |
| `js/inventario-model.js` | Filtros locales del inventario, separados de la vista. |
| `js/models/bom-cost-model.js` | Cálculo decimal del costo de línea BOM. |
| `js/models/production-lot-model.js` | Reglas puras para dividir demanda y stock en lotes; no usa DOM ni API. |
| `js/views/material-picker-view.js` | Vista del buscador/selector de materiales BOM. |
| `js/views/registro-inventario-view.js` | Componentes de la vista del registro de inventario. |
| `js/app.js` | Enrutamiento de pantalla, controladores actuales de los módulos, eventos y composición de formularios. Sigue siendo grande y necesita refactor módulo por módulo. |

Regla de trabajo: usar `js/api.js` para HTTP, poner cálculos/validaciones puras en `js/models/`, HTML reusable en `js/views/` y dejar el controlador coordinando estado/eventos. Evitar `fetch` duplicados, reglas de dominio dentro del HTML y lógica de stock en el navegador.

### 2.3 Stack y ejecución

- Java objetivo configurado en Maven: **27** (`pom.xml`). Un JDK anterior puede provocar advertencias de compilador o incompatibilidad; usar un JDK que soporte Java 27 para desarrollar/ejecutar sin degradaciones.
- Maven Wrapper: `mvnw.cmd`; no necesita Maven global.
- Spring Boot y Spring Data JPA/Hibernate; MySQL Connector/J.
- Base declarada `hrg_construmet_v3`; motor MySQL 8/InnoDB según SQL fuente.
- `spring.jpa.hibernate.ddl-auto=none`: Hibernate no crea ni altera el esquema. Las migraciones se ejecutan manualmente.
- Puerto por defecto: `8080`; variable `SERVER_PORT` puede cambiarlo.
- `DB_URL`, `DB_USER`, `DB_PASSWORD` son variables de entorno. No guardar ni pegar el `.env` real en documentación, chat, frontend o repositorio.
- Plantilla orientativa (reemplaza los marcadores; no es credencial real):

  ```dotenv
  SERVER_PORT=8080
  DB_URL=jdbc:mysql://HOST:PUERTO/hrg_construmet_v3?serverTimezone=America/Lima&sslMode=REQUIRED
  DB_USER=USUARIO_MYSQL
  DB_PASSWORD=CLAVE_MYSQL
  ```

- `application.properties` tiene un pool Hikari acotado para la base remota. Ajustes `DB_POOL_MAX` y `DB_POOL_MIN` son configurables.
- Arranque Windows desde la carpeta `Back End`: `./mvnw.cmd spring-boot:run` (PowerShell: `.\mvnw.cmd spring-boot:run`). Abrir `http://localhost:8080/`.
- Configuración documentada en [application.properties](../src/main/resources/application.properties), ejemplo de variables en [.env.example](../.env.example), guía de arquitectura en [ARQUITECTURA.md](../ARQUITECTURA.md).

## 3. Pantallas y navegación del frontend

La navegación se define con atributos `data-view` en `dashboard.html`; `app.js` decide qué función renderiza el contenedor principal. Se puede usar el botón **Actualizar datos** para invalidar caché y volver a consultar.

| Clave de navegación | Pantalla/área | Trabajo que resuelve |
|---|---|---|
| `inicio` | Principal | Resumen y accesos a módulos. |
| `productos` | Catálogo de productos | Datos del producto fabricado, materiales BOM, costos y tiempos estándar. |
| `compras` | Compras | Crear órdenes de compra, enviar y registrar recepciones parciales. |
| `proveedores` | Proveedores | Alta, consulta, edición y baja lógica. |
| `ensamblaje` | Inventario de ensamblaje | Componentes (motores, motorreductores y otros), kardex y BOM de ensamblaje. |
| `ph` | Inventario P.H. | Saldos e historial de producto habilitado en proceso. |
| `et` | Inventario E.T. | Saldos e historial de estructuras pintadas/terminadas. |
| `pt` | Inventario P.T. | Saldos e historial de producto terminado. |
| `almacen` | Inventario de almacén | Materia prima/materiales, clasificación, stock mínimo y kardex. |
| `registroInv` | Registro de inventario | Consulta y filtros de consumos/movimientos, por operario y criterios del registro. |
| `produccion` | Plan Maestro de Producción | Planes, prioridad/secuencia de OP, lotes, avance por área y capacidad. La vista principal debe mostrar tarjetas desplegables de plan/OP/lote y avance; no esconder la operación cotidiana detrás de modales. |
| `tiempos` | Tiempos/capacidad | Tiempos estándar de producto y cálculo de carga/plazo. |
| `pedidos` | Pedidos | Crear, buscar, editar y eliminar pedidos; agregar productos por código/nombre. La importación Excel se retiró. |
| `clientes` | Clientes | Administración del padrón de clientes. |
| `personal` | Trabajadores | Ficha, área y estado laboral. |
| `asistencia` | Asistencia | Registro/consulta de turnos y marcaciones. |
| `reportes` | Reportes | Consultas de gestión existentes. |

La interfaz fue adaptada para móvil en varias pasadas. Los modales, tablas y formularios deben revisarse en viewport angosto después de cada cambio: no basta con que el documento tenga media queries.

## 4. Flujos del negocio definidos por el usuario

### 4.1 Pedido de cliente

1. Se registra el pedido con cliente, fechas, observaciones y una o más líneas de producto/cantidad.
2. Para buscar un producto al crear/editar, usar texto por SKU/código o nombre; la cantidad es requerida. No usar importación desde Excel ni depender de detectar automáticamente códigos de pedido en una hoja.
3. El estado y `cantidad_atendida` de la línea reflejan lo despachado desde P.T.
4. Un pedido pendiente puede entrar al Plan Maestro. Una línea no se debe programar por encima de su saldo pendiente menos otras asignaciones activas.
5. El pedido se puede borrar desde el sistema con advertencia. Las restricciones y relaciones deben respetar el historial; si hay hijos asociados, el borrado en cascada debe ser intencional y transaccional, no desactivar las comprobaciones FK indiscriminadamente.

### 4.2 Compra y recepción

1. Crear OC para un proveedor y líneas de inventario general o inventario de ensamblaje. Puede asociarse a pedido o ser reposición para stock.
2. Enviar OC para cambiar de borrador a enviada.
3. Recepcionar cada línea parcial o totalmente, indicando cantidad recibida, fecha/documento y precio real.
4. No permitir recibir más de lo pendiente. Al completar, cerrar la OC para más recepción.
5. Cada recepción crea la compra, incrementa el inventario de destino y agrega movimiento (`ENTRADA_COMPRA`) al registro correspondiente en una misma transacción.
6. La clave idempotente evita que reintentos de red creen duplicados.

### 4.3 Catálogo, BOM y costos

- `producto` representa lo fabricado; `inventario` representa los materiales/insumos. No son el mismo catálogo.
- `producto_detalle` es el BOM de materia prima: material de inventario, cantidad usada por producto y dimensión/observación pertinente. Consumibles/EPP no deben agregarse al BOM de fabricación tras la limpieza solicitada; las salidas personales de EPP pertenecen a un flujo de consumo independiente.
- El costo unitario leído del inventario es la fuente del precio por unidad. En el detalle del producto, el costo de línea calculado es `inventario.Precio_Unitario × producto_detalle.Cantidad_Usada`, hasta cuatro decimales. Se muestra como solo lectura y se recalcula en vivo al cambiar cantidad/material.
- El costo de producción del producto es la suma de los costos calculados de sus materiales activos. Según la decisión expresada, `Costo_Completo` se elimina y no se utiliza.
- Columnas históricas `Cant_Pzas` y `DimxCant` se solicitaron retirar. Antes de asumir el esquema remoto actual, comparar con migraciones/aplicaciones reales y revisar constraints que las usaban.
- El BOM de ensamblaje vive aparte en `producto_ensamblaje_detalle`, ligado a `inventario_ensamblaje`; no mezclarlo con materia prima del BOM.
- Las fichas `tiempo_producto` guardan horas por unidad: `teh` habilitado, `tem` mecanizado, `tes` soldadura, `tep` pintura, `tee` ensamblaje, `ted` despacho.
- El vínculo opcional `producto.id_inventario` permite reflejar producto terminado en inventario general si el sistema heredado lo requiere; P.T. ahora tiene su módulo dedicado. Confirmar con datos/uso antes de retirar vínculos legados.

### 4.4 Plan Maestro de Producción, OP y lotes

Conceptos:

- **Plan Maestro de Producción (PMP/OMP):** agrupa y ordena OP para la secuencia de planta, prioridad general, fechas y capacidad.
- **OP:** una orden por producto fabricado; puede consolidar asignaciones de varias líneas/pedidos del mismo SKU y además incluir cantidad explícita para stock.
- **Lote:** división física/operativa de una OP. El jefe designa cantidad y secuencia; no es un producto adicional.
- **Asignación a pedido:** qué parte de la OP/lote cubre una línea de pedido. Stock no asociado a un pedido se mantiene diferenciado.

Flujo de creación acordado y validado por la última modificación:

1. Al abrir **Nuevo Plan Maestro**, se consultan pedidos vigentes y sus líneas pendientes. Solo se construyen paneles de distribución para los productos de esos pedidos (evita renderizar un control por cada producto del catálogo).
2. Se seleccionan las líneas y cantidades que se producirán; varias líneas del mismo producto se consolidan en una única OP.
3. Cada producto seleccionado empieza con un lote que por defecto contiene toda la cantidad programada.
4. El jefe añade/quita lotes y escribe manualmente la cantidad de cada uno. El límite de lotes es `ceil(cantidad total programada)` y el mínimo por lote es positivo; cantidades admiten hasta 4 decimales.
5. La suma de lotes tiene que igualar exactamente `suma de pedidos + cantidad para stock`. No se permite cambiar el SKU de una OP ni añadir otro producto dentro de ella.
6. La cantidad de stock se agrega expresamente en la sección **Producción adicional para stock**. El modelo asigna primero las líneas de pedido a las capacidades de los lotes en el orden ingresado y asigna el excedente de stock a las capacidades restantes; la cantidad y el total de stock quedan validados por separado.
7. El backend vuelve a validar productos activos, tiempo estándar, cantidad pendiente no comprometida, lotes, asignaciones, stock y precisión decimal dentro de una transacción antes de guardar.
8. Una OP/lote ya creado puede dividirse mientras siga `PROGRAMADA` y sin avances. La división preserva las asignaciones a pedido y stock y respeta el límite máximo.
9. La secuencia de OP y de lotes se puede ordenar en el Plan Maestro; prioridad corresponde a la decisión del jefe.

**No se debe confundir:** cambiar de pantalla no crea lotes ni recalcula demanda. Los planes ya existentes conservan su distribución. El cambio descrito afecta los planes nuevos y la operación manual de dividir antes del inicio.

### 4.5 Capacidad de planta

- El jefe ingresa la dotación disponible por área para el plan; se prellena desde trabajadores activos del área cuando hay datos.
- Despacho tiene una persona por defecto.
- Horas semanales por persona se comparten para las áreas, con valor inicial de 48 h; el usuario puede ajustarlo por feriados, turnos reducidos u otras restricciones.
- No se calcula una cantidad editable de “días hábiles disponibles” como dato base; el plazo proviene de fechas del plan. Días/horas necesarios se estiman con tiempos estándar, cantidades y dotación.
- La capacidad responde si las horas-persona disponibles permiten cumplir la fecha objetivo. La simulación no registra avance real.
- La intención operativa vigente es que todo el personal del área participa en producción; no se necesita asignar individualmente personas a cada OP para calcular capacidad.
- El avance solo se registra cuando la OP está en producción. Las tablas históricas de personal/asignación pueden seguir existiendo en el SQL por legado, pero la pantalla no debe obligar a asignar personal para programar.

### 4.6 Flujo físico por áreas e inventarios

```text
HABILITACIÓN ──► P.H. ──┐
                         ├──► SOLDADURA ──► PINTURA ──► E.T. ──► ENSAMBLAJE ──► P.T. ──► DESPACHO
MECANIZADO ──────────────┘
```

| Área/almacén | Regla operativa |
|---|---|
| Habilitación | Al registrar avance, agrega unidades identificadas por producto, OP y lote al inventario P.H. |
| Mecanizado | Su avance se compara por lote con lo requerido por Soldadura. No hay almacén propio; pasa directamente a Soldadura. |
| Soldadura | Consume P.H. y requiere avance equivalente de Mecanizado. Registra el avance de producción. |
| Pintura | Consume unidades soldadas; al completar avance, agrega producto pintado al inventario E.T. |
| E.T. | Estructura que salió de pintura pero aún no fue ensamblada. Ensamblaje descuenta de E.T. |
| Ensamblaje | Consume E.T. y componentes (por ejemplo motor/motorreductor) del inventario de ensamblaje. Su avance crea P.T. |
| P.T. | Producto completo listo para entrega o para stock. Parte asociada a pedidos queda reservada por pedido/lote; lo producido para stock queda libre. |
| Despacho | Reduce P.T. reservado al pedido y aumenta `pedido_detalle.cantidad_atendida`. Stock libre no se despacha como pedido ajeno. |

Los registros de producción guardan los avances incluso para áreas que no tienen almacén. P.H., E.T. y P.T. son los únicos almacenes intermedios/terminados del flujo. Compra/ajuste de inventario general es otro kardex.

### 4.7 Consumo de insumos y EPP

La salida del BOM de fabricación ocurre al iniciar OP: el backend calcula consumos desde el BOM, comprueba existencias, descuenta saldo y escribe kardex en una transacción. Las entregas individuales de consumibles/EPP (discos, guantes, papel, cintas, etc.) son un registro de consumo independiente: debe identificar trabajador desde la tabla de trabajadores, artículo, cantidad, descripción/motivo y operador/fecha. No inflar el BOM del producto con esos artículos.

### 4.8 Trabajadores y asistencia

- `trabajador` tiene una columna de área editable por desplegable con el catálogo acordado: HABILITACIÓN, MECANIZADO, PLASMA, SOLDADURA, PINTURA, ENSAMBLAJE, ADMINISTRATIVO, ALMACÉN, PRACTICANTE y EXTERNO.
- Estado laboral editable por desplegable: EN PLANILLA, EN HONORARIOS, EXTERNO, OTROS e INACTIVO (la lista puede crecer mediante cambio deliberado; no permitir texto libre accidental si la pantalla requiere catálogo cerrado).
- El campo técnico `activo` y `estado_laboral` no son lo mismo: el backend debe mantenerlos coherentes al guardar INACTIVO/ACTIVO y las consultas de dotación deben excluir inactivos.
- Usuario se vincula opcionalmente a trabajador; la contraseña se guarda como hash, no se puede recuperar en texto claro.
- Si todavía no existe una cuenta, el controlador permite crearla por `POST /api/usuarios` con `idTrabajador` opcional, `nombreUsuario`, `password` (mínimo 8 caracteres), `rol` y `debeCambiarPassword`. El servicio guarda el hash. En Postman usar la URL local `http://localhost:8080/api/usuarios`, método POST y cuerpo JSON; no registrar el password en este documento.
- Asistencia registra turnos/fechas/marcaciones. No representa remuneración/planilla.

## 5. Mapa de base de datos y relaciones principales

El SQL consolidado fuente está en `..\Base de Datos Mysql\hrg_construmet_consolidada.sql`; existe un mapa más extenso en `..\Base de Datos Mysql\MAPA_COMPLETO_BASE_DATOS_HRG.md`. El mapa fue redactado para una versión anterior del esquema y contiene detalles de BOM que ya cambiaron; usarlo como mapa de relaciones y revisar migraciones para datos/columnas vigentes.

### 5.1 Tablas del SQL consolidado inicial

El SQL consolidado contiene estas 28 tablas:

| Área | Tablas | Propósito/relación |
|---|---|---|
| Identidad | `trabajador`, `usuario`, `asistencia_personal` | Personal, acceso y marcaciones. Usuario puede enlazarse a trabajador; asistencia se relaciona con trabajador y usuario registrador. |
| Comercial | `cliente`, `pedido`, `pedido_detalle` | Cliente → pedidos → líneas de producto/cantidad/atendido. |
| Proveedores y compras | `proveedor`, `orden_compra`, `detalle_orden_compra`, `compras` | OC por proveedor/pedido, líneas y recepciones (una fila de compra por recepción parcial). |
| Materiales/kardex | `inventario`, `registro_inv` | Catálogo de almacén, saldo actual y movimientos. |
| Productos/BOM | `producto`, `producto_detalle`, `tiempo_producto` | Producto fabricado; BOM de materia prima; tiempos estándar por área. |
| Ensamblaje | `inventario_ensamblaje`, `producto_ensamblaje_detalle`, `registro_inv_ensamblaje` | Componentes finales, BOM de ensamblaje y kardex separado. |
| Planificación/OP | `orden_maestra_produccion`, `orden_produccion`, `asignacion_op_pedido`, `lote_produccion`, `asignacion_lote_pedido`, `orden_produccion_tiempo_plan`, `asignacion_produccion` | Plan → OP por producto → lotes; asignación a líneas de pedido; copia histórica de tiempos; tabla de asignación de personal legada. |
| Avance/P.H. | `registro_prod_hab`, `inventario_ph`, `registro_inv_ph` | Historial de avance y saldo/movimientos de producto habilitado por OP/lote. |

Las migraciones agregan además las tablas de inventario y registro E.T./P.T. `inventario_et`, `registro_inv_et`, `inventario_pt`, `registro_inv_pt`, entre otras columnas/índices. En el esquema fuente original se declara que las FKs restringen borrado; no suponer cascada automática.

### 5.2 Relaciones centrales

```text
cliente 1 ── N pedido 1 ── N pedido_detalle N ── 1 producto
pedido 1 ── N orden_compra 1 ── N detalle_orden_compra 1 ── N compras/recepciones
proveedor 1 ── N orden_compra
inventario 1 ── N producto_detalle (material de BOM)
producto 1 ── N producto_detalle (producto que usa esos materiales)
producto 1 ── 1 tiempo_producto
orden_maestra_produccion 1 ── N orden_produccion N ── 1 producto
orden_produccion N ── M pedido_detalle mediante asignacion_op_pedido
orden_produccion 1 ── N lote_produccion
lote_produccion N ── M pedido_detalle mediante asignacion_lote_pedido
orden_produccion 1 ── N orden_produccion_tiempo_plan
orden_produccion/lote 1 ── N registro_prod_hab
producto + OP + lote ── saldos/kardex P.H., E.T. y P.T.
inventario_ensamblaje N ── M producto mediante producto_ensamblaje_detalle
```

### 5.3 Distinciones importantes

- `producto` = lo fabricado/vendido; `inventario` = materia prima/insumos/stock genérico. `inventario_ensamblaje` = motores y componentes de ensamble.
- `producto_detalle.id_inventario` identifica el material de BOM; no es inventario del producto fabricado.
- `producto.id_inventario` es una relación heredada opcional con artículo genérico; no confundir con los saldos PH/ET/PT.
- `orden_maestra_produccion` agrupa y ordena. `orden_produccion` es una OP por SKU dentro del plan. La relación FK vive en OP (`id_orden_maestra`), no al revés.
- `asignacion_op_pedido` responde cuánto de cada línea se fabrica en una OP. `asignacion_lote_pedido` distribuye esas asignaciones en los lotes.
- `lote_produccion` por sí solo no dice a quién pertenece la cantidad; leer sus asignaciones de pedido y cantidad para stock.
- `orden_produccion_tiempo_plan` conserva una foto de horas/dotación de programación; `tiempo_producto` son los valores estándar editables vigentes.
- `registro_prod_hab` es historial de avance; no es inventario. `inventario_*` guarda saldo actual y `registro_inv_*` guarda movimientos.
- `asignacion_produccion` existe en el esquema legado; la decisión operativa actual es dimensionar capacidad por dotación de área, sin exigir asignación persona-por-OP.
- MySQL safe update mode puede rechazar UPDATE/DELETE si no hay filtro por clave primaria. Antes de desactivarlo, preferir WHERE indexado/PK y previsualizar con SELECT.
- FK `RESTRICT` explica el error 1451 al borrar un trabajador referenciado como responsable de un plan. Debe reasignarse/corregirse el vínculo o aplicarse la política de borrado acordada; no desactivar FKs para “forzar” una eliminación.

### 5.4 Estado de precisión del mapa

El documento histórico `MAPA_COMPLETO_BASE_DATOS_HRG.md` enumera 28 tablas del SQL base, pero su sección `producto_detalle` menciona `Costo_Completo`, `Cant_Pzas` y `DimxCant` y una fórmula antigua. La decisión y migraciones posteriores cambian ese diseño: verificar los archivos `2026-10-12-costos-bom-decimales.sql`, `2026-10-12-producto-detalle-costo-linea.sql` y `2026-10-12-quitar-consumibles-epp-del-bom.sql`. No ejecutar a ciegas una migración ya aplicada.

## 6. Contratos REST principales

Controladores fuente en `src/main/java/pe/hrg/construmet/conexiones/`. Las rutas a continuación reflejan los controladores encontrados; parámetros/campos exactos están en DTOs y en `js/api.js`.

| Recurso base | Acciones importantes |
|---|---|
| `/api/auth` | `POST /login`, `GET /session`, `POST /logout`, `POST /bootstrap` (protegido por token de configuración inicial). |
| `/api/usuarios` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `PUT /{id}/password`, `DELETE /{id}`. |
| `/api/trabajadores` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`. |
| `/api/asistencia` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`. |
| `/api/clientes`, `/api/proveedores` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`. |
| `/api/productos` | CRUD, tiempos de producto y consulta de tiempos para simulación; catálogo de producto/BOM. |
| `/api/pedidos` | `GET`, `GET /{id}`, `POST`, `PUT /{id}`, `DELETE /{id}`. |
| `/api/compras/ordenes` | `GET`, `POST`, `PUT /{id}`, `GET /{id}`, `POST /{id}/enviar`, recepción en `/detalles/{idDetalle}/recepciones`. |
| `/api/inventario` | Listado paginado/filtros, catálogo, todos, CRUD, movimientos/kardex, registro de inventario, entrega de consumibles. |
| `/api/ensamblaje/inventario` | CRUD, movimientos y componentes BOM de producto. |
| `/api/produccion/maestras` | `GET`, `GET /{id}`, `POST`, simulación de capacidad, secuencia PMP, secuencia de OP/lotes, división de lote. |
| `/api/produccion/ordenes` | Listado/detalle OP, iniciar, registrar y consultar avances. |
| `/api/produccion/ordenes/{idOrden}/personal` | Gestión de asignación de personal legado/API; no es necesaria para capacidad por área de la operación definida. |
| `/api/produccion/inventario-ph` | Consulta P.H. y movimientos. |
| `/api/produccion/inventarios/{tipo}` | Consulta inventario `ET` o `PT`, más `/movimientos`. |

Para lotes en el backend:

- `POST /api/produccion/maestras`: recibe las OP consolidadas con asignaciones de pedido, cantidad para stock y lista de lotes (cantidades y asignaciones por lote).
- `PUT /api/produccion/maestras/{id}/ordenes/secuencia`: reordena OP del plan.
- `PUT /api/produccion/maestras/{id}/ordenes/{idOrden}/lotes/secuencia`: reordena lotes de esa OP.
- `POST /api/produccion/maestras/{id}/ordenes/{idOrden}/lotes/{idLote}/dividir`: divide un lote existente antes del avance.
- `POST /api/produccion/maestras/{id}/simular-capacidad`: simula capacidad sin registrar avance.

El código fuente del controlador es la autoridad para códigos HTTP y campos exactos. Un `POST` vacío puede ser correcto en una acción como “iniciar” si la acción no necesita parámetros; no es automáticamente un endpoint roto.

## 7. Caché, rendimiento y actualizaciones

- `js/api.js` concentra cliente y caché de lecturas GET en la sesión. Lecturas concurrentes pueden compartir petición; una mutación invalida datos y **Actualizar datos** limpia/recarga.
- El inventario carga la lista apropiada y aplica filtros localmente cuando corresponde; no pedir nuevamente todo el catálogo por cada filtro.
- Cambiar de módulo no debería recargar sin necesidad información inmutable. Las mutaciones deben invalidar cachés afectadas; la acción manual de actualizar limpia todo.
- No duplicar eventos/render o llamadas API al entrar en una pantalla. Confirmar consola Network y listeners al editar navegación.
- Consulta Plan Maestro: antes se hacían lecturas por OP y por lote; se agruparon las asignaciones, tiempos, avances, lotes y asignaciones de lote en consultas `IN` por el conjunto de OP del plan. La cantidad de consultas ya no crece linealmente por lote.
- Pool MySQL está limitado por Hikari; no subirlo a ciegas porque la instancia de base de datos remota también limita conexiones.
- No hay medición de producción/latencia contra Aiven registrada en esta documentación; el cambio reduce round-trips potenciales, pero hay que medir tiempos reales y revisar índices si sigue lento.

## 8. Migraciones SQL conocidas

Ubicación del proyecto backend: `database/migrations/`. El consolidado histórico original está fuera del backend en `..\Base de Datos Mysql\hrg_construmet_consolidada.sql`.

| Archivo | Finalidad conocida |
|---|---|
| `2026-10-07-inventario-excel-clasificacion.sql` | Clasificación de inventario/familia/categoría/subcategoría asociada a limpieza de datos. |
| `2026-10-12-costos-bom-decimales.sql` | Precisión decimal de BOM/costos. |
| `2026-10-12-producto-detalle-costo-linea.sql` | Ajustes de producto_detalle y costo de línea, según definición vigente del usuario. |
| `2026-10-12-quitar-consumibles-epp-del-bom.sql` | Retirar artículos de consumibles/EPP del BOM de producción. |
| `2026-10-13-capacidad-por-plan-maestro.sql` | Capacidad configurable para el Plan Maestro. |
| `2026-10-13-plan-maestro-capacidad-y-secuencia-op.sql` | Campos de secuencia/prioridad/capacidad de planificación. |
| `2026-10-13-secuencia-lotes.sql` | Agrega/rellena `lote_produccion.secuencia_lote`; requerido por reordenamiento y creación actual. Script idempotente para la columna. |
| `2026-10-13-inventarios-et-pt.sql` | Tablas/saldos/kardex E.T. y P.T. y cantidades de stock de OP/lotes. |
| `2026-10-13-trabajador-area-estado-laboral.sql` | Catálogo/columnas laborales de trabajador. |

También hay SQL/manuales previos fuera de `Back End`, incluyendo actualización de idempotencia de compras, entradas por producción y área/estado de trabajador. Mantener un registro central de qué migraciones ya corrieron en producción sería una mejora pendiente: el backend actual no usa Flyway y no detecta automáticamente migraciones aplicadas.

**Antes de ejecutar SQL:** hacer respaldo, consultar `INFORMATION_SCHEMA`, confirmar columnas/índices existentes, ejecutar cada migración solo una vez salvo que sea explícitamente idempotente, guardar salida. No reimportar el consolidado completo sobre la base que ya tiene datos.

## 9. Decisiones solicitadas en la conversación (historial resumido)

Este historial conserva decisiones funcionales para evitar volver a introducir funciones descartadas:

1. Conectar Spring al MySQL remoto, usar variables `.env`/entorno y no incluir claves de conexión en frontend.
2. Migrar el backend hacia JPA y capas claras; mantener HTML/JS en el frontend y API REST en controladores.
3. Retirar carpetas vacías/esqueletos sin uso cuando sea seguro; no confundir carpeta `package-info.java` con función implementada.
4. Corregir comunicación 404/500 entre front y back; probar URL y contrato, no solo estado de “backend conectado”.
5. Evitar volver a cargar todo al cambiar de módulo; usar estado/cache y recargar con botón o tras mutaciones.
6. Hacer las pantallas responsive, incluyendo tablas, modales y formularios.
7. Almacén: clasificación por familia/categoría/subcategoría seleccionada de catálogos; permitir alta controlada de nuevas opciones; stock mínimo debe comparar saldo real; renombrar acción baja a eliminar cuando corresponda; kardex y registro consultables/editables con confirmación/seguridad de saldo.
8. Pedidos: quitar importación Excel por completo y buscar productos por nombre/SKU, agregar renglones con cantidad, poder editar/eliminar.
9. Plan Maestro: renombrar y organizar como planificación de planta; consolidar pedidos por producto; prioridad/orden los define el jefe; cantidad stock explícita; lotes definidos por usuario y ordenables; mostrar visualmente avance externo sin obligar a abrir ventana de detalle; estados visuales: gris no iniciado, amarillo en proceso, verde terminado.
10. Capacidad: personas reales por área, horas semanales comunes que parten de 48, 1 persona de despacho y fecha objetivo; no registrar avance durante simulación/programación.
11. Inventarios de producción: tres almacenes PH/ET/PT y sus kardex; Mecanizado no almacena; Soldadura consume PH; Entrada/salida automática ligada a avance/área.
12. Trabajadores: área y estado laboral mediante desplegables; estado laboral ya existía en alguna versión de la BD, así que primero inspeccionar antes de añadirlo.
13. Producto/BOM: eliminar costo completo y campos que el usuario ya descartó; material de inventario fija el costo base, cantidad usada multiplica y la suma alimenta costo de producción.
14. Usuario pidió documentación completa y SQL de migraciones en varios momentos. Mantener el SQL fuera de código Java y explicar claramente si cambia el esquema.

## 10. Errores conocidos y diagnóstico práctico

| Síntoma | Causa probable / siguiente comprobación |
|---|---|
| Front muestra “Sin conexión backend” o 404 | Verificar proceso Spring/puerto `8080`, URL exacta del endpoint en `js/api.js`, path del controlador y consola Network. Si responde HTML Whitelabel, la ruta no coincide o el controlador no está registrado. |
| 500 al abrir plan/OP | Revisar primero consola backend con mensaje SQL; comparar columnas requeridas con migraciones (ejemplos `configurada`, `secuencia_lote`, tablas ET/PT). Confirmar base/schema seleccionado y resultado de `SHOW COLUMNS`. |
| 409 al iniciar OP | Conflicto de negocio: estado inválido, BOM/stock insuficiente o regla de avance; mostrar lista de faltantes debajo de la orden en pantalla. |
| 400 al guardar producto | Revisar si frontend aún envía columnas retiradas del producto_detalle o si Request DTO/SQL esperan contrato viejo. Ver consola backend. |
| Error de actualización/borrado MySQL 1175 | Safe update; filtrar por PK en el `WHERE`, previsualizar con `SELECT` y actualizar mediante clave. |
| Error 1451 al borrar trabajador | FK RESTRICT, por ejemplo responsable de orden maestra; corregir/reasignar vínculo y política de histórico antes de borrar. |
| Error 3959 al retirar columna | Un CHECK constraint depende de la columna; primero inspeccionar/eliminar constraint y después retirar columna, dentro de migración controlada. |
| 500 al leer capacidad | Probablemente falta `capacidad_plan_maestro.configurada` o esquema desfasado; revisar exacta consulta y migración antes de tocar datos. |
| Distribución por lotes no guarda | La suma de lotes debe igualar pedidos + stock; cada lote tiene asignación válida; cantidades máximo 4 decimales; verificar que se aplicó migración de `secuencia_lote`. |

Al compartir logs, ocultar contraseñas, tokens, `.env` y datos personales. Adjuntar mensaje de error y endpoint, no secretos.

## 11. Qué está verificado y qué no

### Cambios recientes de distribución/consulta de lotes

- `node --check` en `app.js` y `models/production-lot-model.js`: correcto en la última edición documentada.
- `mvnw.cmd -DskipTests compile`: compilación correcta tras las modificaciones de Java.
- No se ejecutó la suite automatizada en esa última pasada. Auditoría anterior menciona una corrida de 44 pruebas con 0 fallas en una revisión previa, pero eso no reemplaza una nueva corrida posterior a cambios.
- No se automatizó interacción de navegador ni prueba contra la base productiva en esta última edición.
- La migración de `secuencia_lote` puede seguir pendiente en la instancia conectada: inspeccionar antes de volver a crear/ordenar lotes.

### Estado por áreas

- **Base local/documentada:** hay SQL consolidado, mapa amplio de relaciones y migraciones versionadas.
- **Base remota:** no certificada en este documento frente a `INFORMATION_SCHEMA`; puede diferir si alguna migración no fue ejecutada.
- **Backend:** existe estructura por capas, Spring/JPA; los flujos de producción usan consultas nativas JPA y deben seguir aplicando reglas transaccionales. Revisar que código y esquema coincidan.
- **Frontend:** varias vistas y modelos ya están separados, pero `app.js` sigue grande. Responsive se ha trabajado, pero cada pantalla requiere regresión visual móvil.
- **Integración front/back:** hay contratos en `js/api.js` y controladores, pero cada botón debe comprobarse contra endpoint/estado/efecto DB antes de afirmar cobertura total.

## 12. Próxima lista de trabajo recomendada

1. Confirmar migraciones realmente aplicadas en la BD remota y llevar una tabla de versión/fecha (idealmente un mecanismo de migraciones, una vez acordado).
2. Ejecutar y registrar la suite backend vigente; agregar pruebas del reparto de lotes: default un lote, lotes separados, límites, suma incorrecta, stock, decimals, OP iniciada y preservación de pedido.
3. Prueba manual/browser del Plan Maestro: pedido único, mismo SKU en varios pedidos, parte de cantidad, stock-only, lotes con decimales, cambiar cantidad tras añadir lotes, bajar/subir orden y división antes/después de iniciar.
4. Inspeccionar carreras/duplicados: dos usuarios programando al mismo tiempo la misma línea de pedido; bloquear o validar la suma de asignaciones dentro de transacción.
5. Asegurar consultas agrupadas con índices y medir latencia en servidor real.
6. Extraer `produccion` de `app.js` a `js/controllers/produccion-controller.js` y vistas independientes con dependencias explícitas; seguir por módulo sin reescribir toda la app de golpe.
7. Sacar consultas nativas de `PlanProduccionServicio` a un adaptador/repositorio de producción, manteniendo bloqueos, orden transaccional e idempotencia.
8. **Hecho en código:** retirar eliminación JDBC genérica y usar desactivación lógica/política por agregado. Pendiente: probar integridad con una base de integración con relaciones reales.
9. Revisar endpoints de `js/api.js` sin botones, retirando solo los que el usuario confirme que ya no necesita.
10. Regresión de cada pantalla en móvil y escritorio, incluido overflow/tablas, y revisar consola por errores/requests duplicadas.
11. Documentar de forma puntual los reportes, niveles de acceso por rol y campos reales que faltan contrastar con datos productivos.

Regla visual pedida para tarjetas de avance: **gris** = pendiente/sin avance; **amarillo** = en curso/con avance parcial; **verde** = etapa terminada. Los porcentajes deben evitar `NaN` cuando cantidad programada es cero y limitarse al rango 0–100. La reordenación del plan y de lotes debe ser visible con botones subir/bajar o mecanismo equivalente, con persistencia API; solo cambiar el orden en pantalla no basta.

## 13. Archivos de referencia

- [Arquitectura backend](../ARQUITECTURA.md)
- [Auditoría de estructura y calidad](../AUDITORIA_CALIDAD.md)
- [Flujo de inventarios de producción](FLUJO_INVENTARIOS_PRODUCCION.md)

## 14. Actualización de arquitectura, seguridad y revisión (13 de octubre de 2026)

Esta sección actualiza decisiones anteriores de este manual donde todavía se recomendaba mantener el borrado JDBC
genérico o decía que no había sesión backend. La aplicación exige sesión HTTP de servidor para las rutas API salvo
login y bootstrap con token; las escrituras exigen CSRF y administración de usuarios exige rol administrador. En
producción HTTPS configurar `SESSION_COOKIE_SECURE=true`. Las bajas de catálogos, trabajadores y usuarios son lógicas
y conservan filas históricas. Pedido solo se desactiva si no tiene dependencias, y un artículo con saldo no puede
desactivarse. El adaptador que apagaba las FKs se eliminó.

MVC backend: controlador REST/DTO en `conexiones`, vista HTML/JS en `static`, y modelo/casos de uso en `negocio` y
`logica`, con persistencia JPA separada. MVC frontend: se añadieron modelos, vistas y controlador de producción, pero
`js/app.js` aún mezcla la mayoría de controladores y plantillas; el refactor no está completo. No describir el frontend
como MVC terminado.

Verificaciones registradas el 13 de octubre de 2026: `mvnw.cmd test` ejecutó 51 pruebas Java sin fallos; `node --test
src/test/js/*.test.cjs` ejecutó 7 pruebas sin fallos; `node --check` validó los 11 archivos JavaScript de la aplicación
y `git diff --check` no halló errores de whitespace. El contrato API es estático; no sustituye pruebas HTTP con una BD
de integración. No se probó el navegador ni se inspeccionó la BD desplegada.

La comparación de nombres de columnas está en [ANALISIS_CAMPOS_BD.md](ANALISIS_CAMPOS_BD.md). Es una lista de
candidatos sin referencia textual contra el SQL local (32 tablas/401 columnas); no autoriza eliminar columnas y no
confirma estado remoto. Los campos de auditoría, claves auxiliares y columnas potencialmente consumidas por triggers,
reportes o integraciones requieren revisar `INFORMATION_SCHEMA`, FKs/datos y consumidores externos antes de migrar.
- [Mapa de la base de datos](../../Base%20de%20Datos%20Mysql/MAPA_COMPLETO_BASE_DATOS_HRG.md)
- [SQL consolidado](../../Base%20de%20Datos%20Mysql/hrg_construmet_consolidada.sql)
- [Cliente API frontend](../src/main/resources/static/js/api.js)
- [Controlador Plan Maestro](../src/main/java/pe/hrg/construmet/conexiones/produccion/maestra/PlanProduccionControlador.java)
- [Servicio Plan Maestro](../src/main/java/pe/hrg/construmet/logica/produccion/maestra/PlanProduccionServicio.java)

