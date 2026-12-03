# HRG Construmet — manual maestro de continuidad

**Corte:** 19 de octubre de 2026  
**Proyecto:** C:\Users\Jamir\Documents\HRG byllama  
**Backend/frontend:** C:\Users\Jamir\Documents\HRG byllama\Back End  
**Base nueva objetivo:** hrgconstrumet (MySQL)

Este documento consolida las reglas acordadas, el esquema objetivo, arquitectura, módulos, procesos, conexiones, verificación y pendientes. Los MD anteriores sirven como contexto histórico, pero algunos describen hrg_construmet_v3, asistencia, inventarios P.H./E.T./P.T. separados, reservas de pedido y otros diseños que ya no son el objetivo.

## 1. Cómo leerlo y reglas para continuar

- **Acuerdo:** decisión expresada por Jamir.
- **Implementado al corte:** observado en el código o SQL del workspace.
- **Pendiente/diferencia:** requiere confirmación o desarrollo antes de declararse completo.

Prioridad de fuentes: última instrucción de Jamir → Java vigente → DDL/migraciones → documentación/capturas antiguas. El código puede divergir de la intención; este manual señala las divergencias para no normalizarlas como regla.

1. Antes de cambiar pedidos, PMP, producción o inventarios seguir pantalla → JS/API → controlador → servicio/transacción → tablas/movimientos.
2. La lógica de negocio va en Java. El front recoge/presenta campos y llama la API; no conecta a MySQL ni decide saldos o estados definitivos.
3. No añadir triggers, funciones, procedimientos, eventos ni vistas. La lógica de negocio y movimientos se hacen en Java; MySQL asigna fechas de registro por DEFAULT CURRENT_TIMESTAMP.
4. Avances, consumos, traslados y despachos son historial inmutable. No borrarlos/editar para corregir; no hay reversa de avance según decisión del usuario.
5. Distinguir compilación, pruebas unitarias, migración ejecutada, API autenticada y prueba visual. Un build no demuestra E2E.
6. No guardar claves, tokens o contraseñas en documentación/código versionado.
7. Antes de SQL: respaldo, confirmar schema activo, revisar DDL y comprobar si migración ya se aplicó. No correr migración antigua a ciegas.
8. Productos fabricados y cantidades de avance se validan enteras en Java. Materiales/BOM/horas/costos pueden ser decimales aunque haya DECIMAL en BD.

## 2. Stack, ejecución y conexiones

- Java 27 según pom.xml; Spring Boot, Spring MVC, Spring Data JPA/Hibernate y MySQL Connector/J.
- Maven Wrapper: Back End/mvnw.cmd.
- Front nativo HTML/CSS/JS servido por Spring desde src/main/resources/static.
- Puerto por defecto 8080; URL local http://localhost:8080/.
- Zona horaria America/Lima.
- Configuración en application.properties; variables: DB_URL, DB_USER, DB_PASSWORD, SERVER_PORT, DB_POOL_MAX, DB_POOL_MIN.
- URL local predeterminada apunta a localhost:3306/hrgconstrumet.
- spring.jpa.hibernate.ddl-auto=none; Spring no crea ni actualiza tablas.
- Login POST /api/auth/login; estado GET /api/auth/session; logout POST /api/auth/logout; bootstrap POST /api/auth/bootstrap.
- El front usa /api/... same-origin. No se conecta directo a MySQL.
- API requiere sesión salvo excepciones de autenticación/bootstrap; escrituras requieren X-HRG-CSRF. Cookie HTTP-only, SameSite Lax, sesión 30 min. Un 401 sin cookie no diagnostica una llamada autenticada.
- Bootstrap puede requerir HRG_BOOTSTRAP_TOKEN, solo en configuración privada.

Inicio local en PowerShell desde Back End:

    $env:SERVER_PORT = '8080'
    $env:DB_URL = 'jdbc:mysql://localhost:3306/hrgconstrumet?useSSL=false&serverTimezone=America/Lima&allowPublicKeyRetrieval=true'
    # Definir DB_USER y DB_PASSWORD privadamente en el entorno local.
    .\mvnw.cmd spring-boot:run

## 3. Arquitectura actual

Raíz Java: src/main/java/pe/hrg/construmet/.

| Paquete | Responsabilidad |
|---|---|
| controlador | Rutas REST, parámetros, requests/responses HTTP. |
| dto | Estructuras de entrada/salida y paginación. |
| servicio | Reglas de negocio, consultas, validaciones y transacciones. |
| persistencia | ConsultaJpa, entidades/repositorios JPA y MySQL. |
| modelo | Modelos/tipos compartidos o legados. |
| comun | Excepciones y respuesta común de errores. |
| configuracion | Spring, sesión, CSRF, contraseñas e interceptores. |

Flujo: HTML/CSS/JS → js/api.js → controlador REST → servicio Java (@Transactional) → JPA/ConsultaJpa → MySQL.

**Estado real:** es una estructura MVC, pero no todo está desacoplado; servicios V4 usan SQL nativo y app.js sigue siendo extenso. No afirmar que la modularización está concluida ni que es hexagonal. Mantener comportamiento consistente al extraer módulos.

## 4. Frontend y navegación

Archivos principales:
- index.html login; dashboard.html navegación/layout.
- css/styles.css general; css/modules/purchases.css de compras.
- js/api.js cliente HTTP, sesión/CSRF, errores y caché.
- js/app.js navegación y gran parte de lógica/vistas, aún extenso.
- js/login.js; js/inventario-model.js; js/models/*; js/views/*; js/controllers/production-controller.js.

Navegación observada: Principal, Pedidos, Productos, Clientes, Proveedores, Compras, Inventario de almacén, Registro de inventario, Planes y órdenes (PMP), Inventario de producción, Registros de producción, Trabajadores, Gestión de usuarios, Reportes.

El módulo Tiempos separado se retiró: los tiempos se editan dentro de Productos. Los tres módulos P.H./E.T./P.T. se consolidan en Inventario de producción. No recrear módulos por documentos/capturas antiguos.

Reglas de UI:
- Consultar datos actuales; invalidar/refrescar caché después de escrituras para evitar copias obsoletas.
- Errores 400/404/409 legibles, especialmente MAXIMO_PRODUCIBLE, para que el jefe confirme o cancele.
- Cantidades de producto como enteros también en backend.
- Producción: jerarquía visual PMP → OP → áreas/lotes, tarjetas desplegables, progreso y acciones. El ZIP que se inspeccionó tenía vista de demostración con localStorage: se reutilizó la disposición como referencia visual, no su lógica ni datos.
- node --check no verifica el render real; probar escritorio y móvil.

## 5. Nueva base de datos

### Fuente y reglas

DDL canónico: Base de Datos Mysql/hrgconstrumet.sql. Crea hrgconstrumet con utf8mb4_spanish_ci, tablas InnoDB, índices, PK/FK, checks y timestamps. Requiere MySQL 8.0.16+ (sintaxis revisada para 8.4).

El archivo no crea triggers/rutinas/procedimientos/eventos/vistas y no borra otros esquemas. Aunque se habló de eliminar otras BD, no afirmar que esa acción se haya hecho en servidor sin comprobar Workbench. La app debe apuntar a hrgconstrumet.

### Tablas (23)

| Dominio | Tablas | Función |
|---|---|---|
| Maestros | cliente, proveedor, trabajador, usuario | Catálogos, personal y acceso. No hay asistencia en la BD nueva. |
| Producto/BOM | producto, producto_modelo, inventario, producto_detalle | SKU, modelos, materiales/componentes y BOM por modelo/área. |
| Pedidos | pedido, pedido_detalle | Cabecera y líneas SKU+modelo. |
| Compras | orden_compra, detalle_orden_compra, compras | OC y recepciones parciales. |
| Plan | orden_maestra_produccion, orden_produccion, orden_produccion_modelo, lote_produccion | PMP, OP, destino/fase por modelo y lotes. |
| Producción | inv_produccion, registro_inv_produccion, registro_inv | Saldo productivo, historial productivo, kardex materiales. |
| Entrega | orden_entrega, detalle_orden_entrega | Documento de entrega y enlace a despacho. |

No confundir inv_produccion (saldos), registro_inv_produccion (eventos productivos) y registro_inv (kardex de materiales).

Relaciones:
- cliente → pedido → pedido_detalle → producto y producto_modelo. La FK compuesta garantiza que modelo corresponde al producto.
- producto → producto_modelo → producto_detalle (BOM) → inventario.
- proveedor → orden_compra → detalle_orden_compra → compras (recepciones); detalle elige artículo de inventario.
- PMP → OP por SKU → orden_produccion_modelo (modelo/destino/fase/cantidad) → lote_produccion.
- lote alimenta inv_produccion y registro_inv_produccion.
- registro_inv_produccion puede originar kardex BOM en registro_inv.
- pedido → orden_entrega → detalle_orden_entrega → evento productivo de despacho.

### Campos con consecuencias funcionales

- producto.sku es código del producto fabricable; producto_modelo.codigo_modelo es código de modelo.
- producto almacena horas_hombre_habilitacion, mecanizado, soldadura, pintura, ensamblaje y despacho.
- producto_detalle almacena BOM ligado a modelo, artículo, área, cantidad por unidad y dimensión. Modelo y no SKU determina BOM.
- pedido_detalle obliga producto + modelo válido del producto.
- orden_produccion_modelo define destino PEDIDO/STOCK, cantidad y fase objetivo STOCK: HABILITADO, PINTADO o ENSAMBLADO.
- lote_produccion.id_op_modelo vincula lote a modelo/destino/fase. Es NULLable en DDL para soportar legado ambiguo; todo nuevo lote lo llena.
- inv_produccion fase: HABILITADO/PINTADO/ENSAMBLADO; clasificación: PENDIENTE_PEDIDO/STOCK.
- registro_inv_produccion mantiene tipo AVANCE_AREA, ENTRADA_FASE, TRASLADO_FASE, DESPACHO; cantidades, horas, clave idempotente, prueba, usuario.
- registro_inv guarda entradas de compra, consumo, ajustes y stock resultante.
- Las fechas se generan desde MySQL por defaults, no por trigger.
- FK principalmente RESTRICT para preservar relaciones. Varias bajas son lógicas; no asumir cascadas.

## 6. Productos, modelos, BOM y costos

- Puede haber varios modelos por SKU. Pedido identifica el producto y especifica un modelo; el mismo SKU en distintos modelos se guarda en distintas líneas.
- Modelos son especificaciones absolutas. Acuerdo: bloquear edición del modelo desde que se crea una OP que lo usa; comprobar que servicio de catálogo implemente el bloqueo antes de darlo por hecho.
- BOM por modelo y área en producto_detalle, incluyendo motores/cabezales del área ENSAMBLAJE.
- No hay variantes de tiempos por modelo.
- No existe tabla precio_unit; no recrearla.
- Costo unitario BOM = suma de cantidad_por_unidad × costo_unitario vigente de inventario por fila activa del modelo. No es precio venta.
- producto_detalle.costo_unitario está en DDL como opcional/snapshot legado: no usar como precio actual sin verificar servicio.
- pedido_detalle.precio_unitario es campo comercial/histórico, no costo BOM.

### Diferencia de ruta importante

Acuerdo: Habilitación, Soldadura y Pintura son etapas base; Mecanizado y Ensamblaje opcionales; si etapa opcional no aplica no mostrar cuadro. Código actual de EjecucionProduccionV4Servicio deriva ruta de áreas con BOM activo y exige materiales para registrar área. SimulacionCapacidadServicio, en cambio, añade Habilitación, Soldadura, Pintura y Despacho como obligatorias. Hay diferencia entre regla “base obligatoria” y derivar ruta solo de BOM; resolver explícitamente antes de alterar flujo o asumir etapa sin BOM.

## 7. Pedido y estado atendido

1. Crear pedido con cliente, código, fechas y líneas SKU + modelo del SKU + cantidad entera.
2. Se permite editar mientras no esté tomado por producción; el servicio bloquea líneas si ya están programadas o tienen despacho, preservando referencias.
3. Se puede repetir SKU para modelos distintos como líneas diferentes.
4. Cantidad atendida se deriva sumando DESPACHO de registro_inv_produccion ligado a id_detalle_pedido.
5. Solo queda ATENDIDO cuando todas las líneas activas se despacharon completamente. OP COMPLETADA, fase ENSAMBLADO o existencia de saldo no equivale a atendido.
6. Si una OP atiende varias líneas/pedidos, el usuario indica el reparto de despacho; no asignar implícitamente entre clientes.
7. No despachar saldo clasificado STOCK a pedido ajeno.
8. El estado comercial del pedido no es el estado de la OP.

Esta regla evita el incidente histórico de cantidades atendidas desfasadas o tomadas de estados de OP. En la nueva BD, el evento verificable de despacho es la fuente.

## 8. PMP, OP, cantidades por modelo, lotes

- PMP agrupa varias OP y representa el plan maestro.
- Una OP es para un SKU y puede agrupar varias demandas/pedidos y modelos de ese SKU. Se conserva cantidad por modelo.
- Lote es una partición operativa de fila modelo/destino/fase; no es un modelo ni un lote de motor.
- Producción adicional para stock se declara al crear PMP con modelo, cantidad entera y fase objetivo.
- Plan actual crea lote inicial por fila de orden_produccion_modelo y los liga con id_op_modelo; permite dividir/reordenar antes de avances.
- Mismo SKU no debe duplicarse en OP separadas dentro del PMP; agrupar sus filas de modelos.
- No programar encima del saldo de pedido ya despachado o que supere cantidad pendiente; atribución a pedidos se registra al despachar, no como reserva persistida por PMP.
- Lotes deben estar separados por modelo/destino/fase para que uno seleccionado identifique BOM y ruta.
- En Habilitación/Mecanizado/Soldadura/Pintura seleccionar solo lote. En Ensamblaje seleccionar modelo; servidor reparte entre lotes elegibles.
- El reparto de Ensamblaje es por secuencia de lote dentro de la OP (FIFO). Reordenar antes de movimiento cambia prioridad; tras primer avance se bloquea.
- Cantidad fabricada es entero; lotes pueden dividirse solo antes de su historial.

## 9. Flujo productivo e inventario

Ruta conceptual:

    HABILITACIÓN → MECANIZADO opcional → SOLDADURA → PINTURA
                                                    ├─ con ENSAMBLAJE → ENSAMBLAJE
                                                    └─ sin ENSAMBLAJE → listo como ENSAMBLADO
    DESPACHO es acción posterior, separada.

Mecanizado y Soldadura generan avance, pero no saldo propio. Fases que sí tienen saldo: HABILITADO, PINTADO, ENSAMBLADO.

| Área/evento | Resultado en inv_produccion |
|---|---|
| Completar Habilitación | HABILITADO |
| Mecanizado | Sin almacén intermedio. |
| Soldadura | Sin almacén intermedio. |
| Pintura con etapa Ensamblaje posterior | PINTADO. |
| Pintura sin Ensamblaje | ENSAMBLADO, listo para despacho si era pedido. |
| Ensamblaje | ENSAMBLADO. |
| Despacho | Resta saldo ENSAMBLADO pendiente de pedido y registra evento. |

Los nombres PH/ET/PT son históricos, no tres tablas separadas en el esquema nuevo.

### Consumo por área y máximo

- Al registrar avance parcial, consumir solo las filas activas de producto_detalle de ese modelo y área.
- Consumo = cantidad avanzada × cantidad BOM por unidad.
- El consumo de artículo se registra en registro_inv, ligado al movimiento de producción; saldo e historial actualizan en la misma transacción.
- Validar material disponible y avance de etapa anterior por lote/asignación. No sobrepasar unidades programadas.
- Si se solicitan 10 pero solo alcanza para 6, devolver MAXIMO_PRODUCIBLE: 6 y pedir confirmación explícita. Nunca reducir y guardar automáticamente.
- Clave idempotente evita duplicar avance/consumo si se reintenta una solicitud.
- Errores dentro de transacción deben revertir el conjunto; los eventos ya aceptados no son editables.
- Stock planificado debe recorrer ruta hasta fase objetivo; no inyectar directamente a fase posterior. Por ahora no se desarrolla conversión posterior pendiente→stock.

### Ensamblaje por lote

- Formulario solo modelo, sin selector de lote.
- Java obtiene lotes del modelo con ruta que incluye Ensamblaje y saldo PINTADO; distribuye FIFO por secuencia.
- Por cada porción registra avance/consumo BOM y actualización de saldo.
- Horas reales capturadas se reparten proporcionalmente a unidades por lote. La última porción absorbe diferencia de redondeo, de modo que la suma sea exactamente las horas ingresadas.

### Despacho

- Se selecciona línea de pedido, modelo, lote y cantidad, y se indica reparto explícito si varios pedidos.
- Verificar saldo ENSAMBLADO/PENDIENTE_PEDIDO, modelo/línea, disponible y saldo solicitado.
- Descontar saldo, insertar DESPACHO con id_detalle_pedido. Ese evento modifica cantidad atendida y estado de pedido.
- El despacho no se sustituye por terminar Ensamblaje ni por estado COMPLETADA de OP.

## 10. Inventario de almacén y compras

### Inventario/kardex

- Una tabla/módulo de materiales inventario, diferenciando tipo_inventario (ALMACEN, MATERIA_PRIMA, PINTURA, ENSAMBLAJE).
- CRUD de ficha no altera stock. Movimientos Java registran entrada/salida/ajuste, usuario, motivo, fecha, idempotencia y kardex.
- Consumo de consumibles/EPP es salida de inventario, no componente BOM automático si no fue definido.
- Inventario de producción es otra vista, con saldos HABILITADO/PINTADO/ENSAMBLADO, clase pedido/stock.
- Registro de inventario consulta kardex; Registros de producción consulta eventos productivos. No mezclar ambos.

### Órdenes de compra

- OC tiene proveedor y partidas de inventario. El nuevo esquema no enlaza directamente OC a pedido.
- detalle_orden_compra.comprado es booleano de estado de recepción para línea.
- Recepciones parciales se guardan como filas en compras; cada recepción incrementa inventario y genera kardex dentro de transacción.
- No recibir más que saldo pendiente. Orden pasa BORRADOR → ENVIADA → PARCIAL/RECIBIDA.
- Clave idempotente protege reintentos.
- No sumar stock al marcar comprado sin recepción/movimiento verificable.

## 11. Simulador de capacidad

### Reglas acordadas por Jamir

- Días no intervienen. Respuesta expresada en horas disponibles/faltantes dentro de la semana de capacidad configurada, no fecha de término.
- Un campo horas por persona/semana; predeterminado 48, editable por feriados/turno menor.
- Tiempos estándar actuales se leen desde columnas de producto, no de snapshots del PMP.
- Carga = tiempo unitario de producto × cantidad pendiente de esa etapa, descontando avances.
- Personal inicial cuenta trabajadores activos por área; simulador permite cambiar dotación. Despacho fija 1 persona.
- Dos alternativas separadas: horas extra totales para la dotación actual y personas adicionales necesarias sin horas extra. Horas extra son bolsa de horas-hombre para repartir, no por trabajador.
- Simulación no guarda avance/capacidad ni crea fecha estimada.
- Área puede continuar con el siguiente producto del PMP; no esperar a que termine toda la PMP para trabajar otra OP.

### Código y límite actual

POST /api/produccion/maestras/{id}/simular-capacidad recibe horasSemana y capacidades. SimulacionCapacidadServicio lee columnas actuales de producto, trabajadores activos y avances, devuelve horas requeridas, extras y dotación adicional por área. Disponibilidad semanal = horasSemana × personas. No calcula días ni fecha final, según acuerdo.

Pendiente: no hay scheduler que modele cronológicamente inicio/fin de unidad por cada etapa; suma cargas por etapa. No afirmar que es un simulador de colas temporales completo. Alinear el cálculo de ruta del simulador con la ruta de ejecución.

## 12. Personal y usuarios

- trabajador alimenta conteo de dotación del simulador por área, solo activo=1.
- Áreas DDL: HABILITACION, MECANIZADO, SOLDADURA, PINTURA, ENSAMBLAJE, DESPACHO, ADMINISTRACION.
- No existe tabla asistencia en BD nueva, aunque haya documentación/código previo.
- No hay asignación individual activa de personal a OP; controlador personal de OP declara métodos no disponibles.
- usuario se asocia opcionalmente a trabajador; guardar password con hash BCrypt. El campo rol no demuestra autorización granular en cada API; revisar seguridad antes de asegurar RBAC completo.

## 13. API actual por dominio

Los controladores Java son la autoridad; confirmar DTO para cuerpos exactos al cambiar.

### Auth
- POST /api/auth/login, GET /api/auth/session, POST /api/auth/logout, POST /api/auth/bootstrap.

### Catálogos
- /api/clientes y /api/proveedores: GET lista/ID, POST, PUT/ID, DELETE lógico.
- /api/productos: GET lista/ID, POST, PUT/ID, DELETE lógico; /{id}/tiempos GET/PUT; /{id}/modelos GET.
- /api/ensamblaje/inventario: CRUD, movimientos, modelos y componentes conforme a InventarioEnsamblajeControlador. BOM de producción por área reside en producto_detalle.

### Pedidos, inventario y compras
- /api/pedidos: GET lista/ID, POST, PUT/ID, DELETE lógico condicionado por historial.
- /api/inventario: GET lista, /catalogos, /todos, /{id} CRUD; /{id}/movimientos GET/POST; /registros GET; /movimientos/{id} PUT/DELETE conforme a reglas; /{id}/entregas-consumible POST.
- /api/compras/ordenes: GET/POST; /{id} GET/PUT; /{id}/enviar POST; /{id}/detalles/{idDetalle}/recepciones POST.

### Producción
- /api/produccion/maestras GET/POST; /{id} GET/DELETE bajo condición sin historial.
- /{id}/ordenes/secuencia PUT; /{id}/ordenes/{idOrden}/lotes/secuencia PUT; /{id}/ordenes/{idOrden}/lotes/{idLote}/dividir POST; /{id}/simular-capacidad POST.
- /api/produccion/maestras/asignaciones/activas actualmente devuelve lista vacía: asignación de pedido se hace al despacho.
- /api/produccion/ordenes GET, /{id} GET, /{id}/iniciar POST, /{id}/avances GET/POST, /{id}/lineas-despacho GET, /{id}/despachos POST.
- /api/produccion/inventario GET saldo unificado.
- /api/produccion/registros GET historial/filtros.
- /api/produccion/ordenes/{idOrden}/personal está no disponible; no ofrecer como módulo funcional.

Errores comunes 400 validación, 404 no encontrado, 409 conflicto. Mutaciones requieren sesión/CSRF y clave de idempotencia según operación.

## 14. Migración y datos antiguos

### Esquema limpio

1. Respaldar fuente si se conservan datos.
2. Confirmar instancia y schema seleccionados en Workbench.
3. Importar Base de Datos Mysql/hrgconstrumet.sql.
4. Verificar SELECT DATABASE(), SHOW TABLES, INFORMATION_SCHEMA, engines, FKs y ausencia de triggers/routines/events/views.
5. Configurar DB_URL/DB_USER/DB_PASSWORD privados para hrgconstrumet.
6. Migrar solo datos revisados; no reejecutar SQL de versión anterior.
7. Arrancar backend y probar sesión, API y frontend.

### Migraciones del 19/10

- 2026-10-19-avance-por-asignacion-op.sql agrega id_op_modelo a registro_inv_produccion y asocia movimientos antiguos solo si la fila modelo/destino resulta inequívoca.
- 2026-10-19-lote-por-modelo-destino.sql agrega FK/columna id_op_modelo a lote y rellena solo asignaciones demostrables.
- 2026-10-19-tiempos-en-producto-y-compra-marcada.sql debe compararse con columnas del schema antes de aplicarse.
- El DDL canónico actual ya incluye vínculos id_op_modelo en avance y lote. Las primeras dos migraciones corresponden a una versión intermedia antigua; NO repetir en BD limpia sin revisar INFORMATION_SCHEMA.
- Conteos de filas antiguas sin asignación son una lista para revisión. No resolver al azar.

Lineamientos previos de migración: líneas antiguas sin modelo requieren asignación manual; avances de prueba se conservan marcados; atendido se recalcula desde despachos verificables; crear modelo base por SKU cuando no había; BOM de pintura/ensamblaje se mapea si inequívoco y el resto queda para asignación manual. Eso no confirma que todos esos datos se importaron. Auditar antes de usar.

hrg_construmet_v3, dump anterior, hrg_construmet_consolidada.sql, 1.sql/2.sql y scripts azarosos son fuentes históricas, no migración directa a ciegas.

## 15. Pruebas y verificación

Desde Back End:

    node --check src/main/resources/static/js/app.js
    git diff --check
    .\mvnw.cmd test

Para la adaptación reciente de producción: 59 tests pasaron, cero fallos/errores; JS check y diff check pasaron. No equivale a E2E contra BD nueva. Warnings Mockito/ByteBuddy de carga dinámica de agent pueden aparecer aunque tests tengan BUILD SUCCESS.

Prueba integración en BD de prueba:
- Base activa hrgconstrumet, tablas/FKs compatibles.
- Login con sesión y CSRF.
- Pedido con mismo SKU/diferentes modelos.
- PMP consolida SKU en una OP, cantidades diferenciadas por modelo/destino/fase y lotes separados.
- Avance parcial consume solo BOM correcto; máximo por inventario/etapa y confirmación.
- Ensamblaje selecciona modelo, reparte FIFO entre lotes, conserva suma exacta de horas.
- Modelo sin Ensamblaje queda listo después de Pintura.
- Stock avanza solo hasta fase seleccionada.
- Despacho parcial explícito por línea actualiza atendido, sin tomar stock libre.
- OC parcial actualiza inventario/kardex y reintento es idempotente.
- Error transaccional no deja saldo sin historial ni historial sin consumo.
- Revisar UI móvil/escritorio y datos refrescados.

## 16. Incidentes que explican estas reglas

- Atendido no se toma de OP completada: solo DESPACHO verificable por línea.
- Días/plazo causaron horas “faltantes” confusas: ahora la capacidad semanal es horas editables (48 por defecto), no cálculo de días.
- Tiempos no deben quedar copiados de PMP/caché: leer valor actual de producto.
- BOM se consume por avance en el área exacta.
- Distintas asignaciones del mismo modelo para destinos/fases distintos deben mantenerse separadas; un avance de un lote objetivo HABILITADO no debe bloquear lote destinado a PINTADO/ENSAMBLADO.
- MySQL Workbench con sql_require_primary_key puede rechazar CTAS temporal sin PK. MySQL puede emitir “Can't reopen table” si se consulta una TEMPORARY TABLE más de una vez en ciertas subconsultas. Warning al hacer DROP TEMPORARY TABLE IF EXISTS de una tabla inexistente puede ser inocuo; observar la sentencia realmente fallida.
- Error de navegador al recargar localhost no prueba que backend no arrancó; revisar log Java y respuesta HTTP.
- ZIP visual de Producción tenía datos mock/localStorage; usar solo la estructura como referencia.

## 17. Estado actual resumido

### Observado en código/DDL del workspace
- Nueva BD con 23 tablas y lógica de aplicación Java, sin triggers.
- Pedido SKU+modelo, BOM por modelo/área, costo derivado de componentes.
- PMP, OP por SKU, cantidades por modelo/destino/fase y lotes vinculados.
- Inventario de producción unificado y registro productivo separado.
- Avance parcial por área, consumo BOM, idempotencia, máximo posible.
- Ensamblaje por modelo, FIFO lote y horas reales proporcionales.
- Despacho explícito ligado a línea; atendido derivado del despacho.
- OC con flag comprado y recepciones parciales.
- Tiempos estándar en producto y simulación semanal en horas.

### No demostrado / pendiente
- Que servidor real ya ejecutó DDL/migraciones y app está conectada a hrgconstrumet. No se consultó BD en esta tarea.
- Resolver asignaciones de lotes/movimientos legados ambiguos.
- Conciliar ruta obligatoria del acuerdo con ruta derivada de BOM del servicio.
- Scheduler cronológico exacto: actual simulador suma horas por área, no calcula fecha ni colas.
- Prueba E2E de navegador/API autenticada con datos de BD nueva.
- Personal por OP no disponible; asistencia no está en nueva BD.
- CRUD universal no aplica a registros inmutables; comprobar endpoint antes de prometer que cualquier dato se edita/borra.

## 18. Checklist para siguiente trabajo

1. Leer este manual y la última indicación del usuario.
2. Desde Back End, consultar git status y conservar cambios existentes; no resetear.
3. Confirmar schema y estructura MySQL antes de SQL.
4. Leer ARQUITECTURA.md, API_BACKEND_HRG.md y FLUJO_INVENTARIOS_PRODUCCION.md como contexto histórico/complementario; revisar fecha y diferencias.
5. Guardar baseline de pruebas antes de cambiar.
6. Cambiar extremo a extremo; verificar saldos, kardex, pedido, idempotencia y rollback afectados.
7. Reportar precisamente qué se modificó y qué se probó.

## 19. Referencias del workspace

- DDL nuevo: ../Base de Datos Mysql/hrgconstrumet.sql.
- Mapa viejo: ../Base de Datos Mysql/MAPA_COMPLETO_BASE_DATOS_HRG.md (no fuente del schema nuevo).
- Continuidades previas: docs/MANUAL_CONTINUIDAD_HRG.md, docs/CONTINUIDAD_COMPLETA_HRG.md.
- Flujo histórico PH/ET/PT separado: docs/FLUJO_INVENTARIOS_PRODUCCION.md.
- Arquitectura: ARQUITECTURA.md.
- Contrato API anterior: API_BACKEND_HRG.md; confirmar contra controladores.
- Migraciones recientes: database/migrations/2026-10-19-*.sql.

---

**Flujo de referencia:** Producto/SKU → modelo → BOM por área → pedido (SKU+modelo) → PMP consolida OP por SKU → cantidades por modelo/destino/fase → lotes por asignación → avances parciales consumen BOM del área → inv_produccion mantiene HABILITADO/PINTADO/ENSAMBLADO pendiente o stock → despacho explícito descuenta saldo y determina atendido. Tiempos actuales vienen de producto; simulación compara horas semanales editables (48 por defecto); la lógica de negocio vive en Java.
