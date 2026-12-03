# HRG Construmet — continuidad integral del sistema

**Actualizado:** 15 de octubre de 2026  
**Proyecto de trabajo:** C:\Users\Jamir\Documents\HRG byllama  
**Backend:** C:\Users\Jamir\Documents\HRG byllama\Back End  
**Base declarada y comprobada en esta revisión:** hrg_construmet_v3, MySQL 8.4.8  
**Propósito:** servir como documento de traspaso para continuar el sistema con contexto funcional, arquitectura, conexiones, base de datos, flujo de planta, decisiones, estado real y pendientes.  
**Privacidad:** este archivo no contiene claves, valores de .env, tokens ni credenciales.

> Integra y actualiza el manual de continuidad previo, [MANUAL_CONTINUIDAD_HRG.md](MANUAL_CONTINUIDAD_HRG.md). Se revisó el código y se consultó la base en modo de solo lectura el 15/10/2026. Cuando una especificación histórica difiere del código o del esquema actual, se identifica explícitamente.

## 1. Reglas para continuar el trabajo

- Trabajar directamente en C:\Users\Jamir\Documents\HRG byllama. No dejar la versión final solo en otra carpeta o worktree.
- Respetar el alcance indicado en cada solicitud. Si Jamir pide analizar, no editar. Si pide corregir un error, no añadir funcionalidades laterales.
- Antes de tocar PMP, producción, inventarios o pedidos, seguir el recorrido completo entre pantalla, js/api.js, controlador, servicio, tablas y movimientos.
- No borrar ni renombrar tablas o columnas solo porque parezcan redundantes. Revisar código, FKs, migraciones, datos desplegados, reportes y restricciones.
- No ejecutar SQL de migración o modificación de datos en producción sin respaldo y comprobación de efectos. MySQL Workbench puede tener Safe Updates y sql_require_primary_key habilitados.
- No copiar .env, claves, tokens ni contraseñas a Markdown, frontend, repositorios o salida de terminal.
- No afirmar que algo funciona solo porque compila. Distinguir test unitario, esquema, API autenticada y resultado en navegador.

## 2. Fuentes de contexto y jerarquía

1. Código en Back End/src/main/ para comportamiento implementado.
2. INFORMATION_SCHEMA de la base actual para tablas realmente desplegadas.
3. Migraciones de Back End/database/migrations/ para evolución del esquema.
4. SQL consolidado y dump, comparando fecha y versión.
5. Decisiones expresas de Jamir para reglas que todavía no estén completas en el código.

Documentos relacionados:

- [Manual de continuidad anterior](MANUAL_CONTINUIDAD_HRG.md)
- [Mapa de base de datos](../../Base%20de%20Datos%20Mysql/MAPA_COMPLETO_BASE_DATOS_HRG.md)
- [Análisis integral BD y planta 2026-10-14](ANALISIS_INTEGRAL_BD_FLUJO_PLANTA_2026-10-14.md)
- [Flujo de inventarios y producción](FLUJO_INVENTARIOS_PRODUCCION.md)
- [Contrato API](../API_BACKEND_HRG.md)
- [Arquitectura](../ARQUITECTURA.md)
- [SQL consolidado](../../Base%20de%20Datos%20Mysql/hrg_construmet_consolidada.sql)
- Guía de exportación: docs/GUIA_EXPORTAR_BD_MYSQL_WORKBENCH.md

Los mapas anteriores incluyen partes del esquema base/histórico. El SQL consolidado inicial contiene inventarios separados que luego se unificaron. No importarlo encima de la base activa sin comparar y planificar una migración específica.

## 3. Sistema, ejecución y conexiones

### Stack y arranque

- Backend Java con Spring Boot, Spring MVC, Spring Data JPA/Hibernate y MySQL Connector/J.
- Maven Wrapper: Back End/mvnw.cmd. Java configurado en pom.xml: 27.
- Frontend HTML/CSS/JavaScript estático, servido desde src/main/resources/static/.
- Puerto predeterminado 8080, configurable con SERVER_PORT. URL local: http://localhost:8080/.
- spring.jpa.hibernate.ddl-auto=none: Hibernate no crea ni migra tablas. Las migraciones SQL son explícitas.
- Conexión DB mediante DB_URL, DB_USER y DB_PASSWORD; pool Hikari configurable con DB_POOL_MAX y DB_POOL_MIN.
- Zona horaria: America/Lima.

### Sesión y seguridad

- Las rutas /api/** requieren sesión, con excepciones para login y bootstrap inicial. Una consulta API sin cookie/sesión responde 401; eso no demuestra que el endpoint falle con una sesión válida.
- Los métodos de escritura validan X-HRG-CSRF contra el token guardado en sesión.
- Cookie HTTP-only, SameSite Lax; duración configurada de 30 minutos.
- Bootstrap puede requerir HRG_BOOTSTRAP_TOKEN. No documentar el token.
- Las cuentas están en usuario; la contraseña se guarda como hash. Un trabajador puede tener una cuenta vinculada opcional.

### Estado observado el 15/10/2026

- La conexión configurada en el proyecto alcanzó hrg_construmet_v3, MySQL 8.4.8. Las consultas de esta revisión fueron de solo lectura.
- INFORMATION_SCHEMA enumeró 34 tablas base, detalladas en §7.
- El proceso Java observado en el puerto 8080 usaba el classpath de este Back End. PID y hora son datos puntuales y no permanentes.
- La API sin sesión respondió 401. No hubo una sesión de navegador disponible para comparar el JSON autenticado con la pantalla.
- El dump de C:\Users\Jamir\Documents\dumps visto en el análisis anterior es del 14/10/2026 y no contiene varios registros añadidos después. Es historia, no el estado actual.

## 4. Arquitectura actual

### Backend: MVC por capas

Código raíz: Back End/src/main/java/pe/hrg/construmet/.

| Paquete actual | Responsabilidad |
|---|---|
| controlador | Rutas REST y traducción entre HTTP y casos de uso. |
| dto | Contratos de entrada y salida de API. |
| servicio | Reglas, validaciones, consultas y transacciones. |
| persistencia | Entidades JPA, repositorios y consultas nativas mediante ConsultaJpa. |
| modelo | Tipos/modelos compartidos del dominio. |
| comun | Excepciones y componentes comunes. |
| configuracion | Sesión, interceptor, CSRF y configuración Spring. |

Recorrido habitual:

    HTML/CSS/JS → js/api.js → Controlador REST → Servicio (@Transactional)
                                          → JPA / ConsultaJpa (SQL) → MySQL

Los paquetes se simplificaron como pidió Jamir. No todo el sistema está completamente abstraído: algunos flujos de producción e inventario usan SQL nativo y hay servicios grandes. MVC es la separación de responsabilidades; no afirmar que cada módulo ya quedó refactorizado en clases pequeñas.

### Frontend

Raíz: Back End/src/main/resources/static/.

- index.html: login.
- dashboard.html: layout, navegación lateral, topbar, overlays/modales y orden de scripts.
- css/styles.css: tablas, formularios, responsive y modales.
- js/api.js: cliente HTTP, sesión/CSRF, rutas, errores e invalidación de caché.
- js/app.js: enrutamiento, eventos, controladores y plantillas de varios módulos; sigue siendo extenso y se debe refactorizar gradualmente.
- js/login.js, js/inventario-model.js y carpetas js/models/, js/views/ y js/controllers/ contienen piezas separadas.
- Los cambios en API deben invalidar cachés relacionadas. No basar pedidos ni PMP en una copia vieja persistida en el navegador.

Navegación actual: Principal, Pedidos, Productos, Clientes, Proveedores, Compras, Inventario de almacén, Registro de inventario, PMP, Tiempos y capacidad, P.H., E.T., P.T., Trabajadores, Asistencia, Gestión de usuarios y Reportes. Pintura y Ensamblaje se filtran como tipos dentro del inventario común.

## 5. Dominios funcionales y reglas de planta

### 5.1 Productos, especificaciones, BOM y tiempos

- producto representa lo fabricado/vendido; inventario representa insumos y existencias.
- “Especificaciones” de producto debe consultar y permitir editar las filas de producto_detalle de ese producto; no es solamente una descripción libre.
- producto_detalle es la lista de materiales de estructura/materia prima. Contiene material de inventario, cantidad, dimensiones/observaciones y campos de costo según el esquema.
- No agregar consumibles/EPP individuales al BOM permanente. Registrar entrega/consumo separado con trabajador, artículo, cantidad y motivo.
- El costo del producto se basa en materiales activos, cantidades y costos unitarios. Respetar la lógica decimal actual y no recuperar campos eliminados sin analizar sus migraciones.
- tiempo_producto guarda las horas estándar por producto: teh Habilitación, tem Mecanizado, tes Soldadura, tep Pintura, tee Ensamblaje y ted Despacho. Si falta un tiempo, mostrarlo como faltante; no fingir un dato ni confundir ausencia con cálculo válido.

### 5.2 Pedidos y modelos de ensamblaje

- Un pedido tiene cliente, fechas, observación y líneas pedido_detalle con producto, cantidad, atendido y configuración.
- En el pedido se deben elegir modelos guardados compatibles con el producto; no seleccionar cualquier motor/cabezal del inventario.
- Se puede indicar que el producto no lleva componentes, o asignar modelos y cantidad de unidades por modelo. La suma no puede exceder la cantidad de producto pedida.
- Regla expresa de Jamir: número de variantes/modelos asignados no mayor que unidades pedidas; para una unidad de producto no permitir más de un modelo en esa línea.
- Cada modelo tiene código, nombre, descripción opcional y componentes del inventario tipo ENSAMBLAJE, con cantidad por unidad.
- Catálogo y composición: producto_modelo_ensamblaje y producto_modelo_ensamblaje_detalle.
- Configuración elegida en el pedido: pedido_detalle_componente_ensamblaje y campos de configuración en pedido_detalle.
- Los motores, motorreductores y cabezales no tienen lotes de fabricación propios: id_lote corresponde al producto/estructura.
- Al completar el avance de Ensamblaje se consumen automáticamente los componentes definidos para la variante/pedido. El stock de componentes entra mediante ingreso/recepción; Jamir indicó que no se planifican compras de motores por cada pedido del cliente.
- Regresión reportada: al agregar la primera fila de modelo el selector apareció vacío hasta quitar y volver a agregar. Probar primera carga, cambio de producto, abrir/cerrar y volver a cargar opciones.
- También se reportó el carácter extraño “Â” en el código visible del modelo. Comprobar UTF-8 y el texto generado.
- El modal del modelo debe aparecer delante del detalle y tener tamaño suficiente para ver la composición. Revisar orden y z-index de overlays.

### 5.3 PMP, OP y lotes

- PMP/OMP organiza secuencia, prioridad, fechas, OP y capacidad. Nuevos planes deben usar prefijo PMP.
- Una OP fabrica un solo SKU. Puede consolidar varias líneas de pedido del mismo producto mediante asignacion_op_pedido.
- Lote es una tanda/división de estructura dentro de una OP; no es un producto ni un lote de motores. El PMP crea inicialmente un lote con la cantidad total y el jefe puede dividirlo indicando cantidades.
- Una parte de lote puede avanzar si la etapa previa cubre esas unidades; no necesita esperar que todo el lote termine.
- asignacion_lote_pedido conserva qué parte de cada detalle de pedido va en cada lote.
- Un PMP nuevo no debe volver a ofrecer cantidades ya comprometidas por planes activos. Validar saldo pendiente y asignaciones antes de guardar.
- Stock fabricado se separa de producción comprometida a pedidos.
- Eliminar PMP solo si se puede preservar historial y liberar asignaciones sin dejar avances, consumos o producto en proceso huérfanos.
- Asignación individual de personas a OP no se usará por ahora. La tabla asignacion_produccion existe, pero no debe ser obligatoria en planificación ni en el avance actual.

### 5.4 Etapas productivas y saldos

Orden real de áreas: Habilitación y Mecanizado alimentan Soldadura; luego Pintura, Ensamblaje y Despacho. Para la **simulación** Jamir pidió mostrar la secuencia estricta:

    HABILITACIÓN → MECANIZADO → SOLDADURA → PINTURA → ENSAMBLAJE → DESPACHO

La secuencia estricta se pidió solo para la simulación, no cambiar automáticamente la ejecución real.

| Etapa | Efecto principal |
|---|---|
| Inicio de OP | Consume BOM de producto_detalle desde almacén y registra kardex. |
| Habilitación | Avance de producción y saldo P.H. por producto/OP/lote. |
| Mecanizado | Avance; no tiene almacén intermedio independiente. |
| Soldadura | Requiere disponibilidad de unidades de las etapas anteriores conforme a validaciones; registra avance. |
| Pintura | Consume implementos tipo PINTURA; produce saldo E.T. |
| Ensamblaje | Consume E.T. y componentes tipo ENSAMBLAJE; produce saldo P.T. |
| Despacho | Retira P.T. reservado a la línea de pedido y genera la atención al cliente. |

P.H. = producto habilitado en proceso. E.T. = estructura pintada/terminada. P.T. = producto terminado. Saldos se separan por producto, OP y lote. P.T. distingue la cantidad reservada a una línea del stock libre.

### 5.5 Inventarios y compras

- Inventario común en inventario con filtro TIP_INV para Almacén, Pintura y Ensamblaje. La vista de Ensamblaje debe ser la misma vista general filtrada, no un almacén separado.
- Tipos relevantes: ALMACEN, PINTURA y ENSAMBLAJE. Confirmar valores reales antes de agregar categorías o migrar artículos.
- inventario contiene código, nombre, tipo, clasificación, unidad, stock, mínimo y costo; Tipo_Componente/Especificaciones cubren motores y piezas de Ensamblaje.
- registro_inv es kardex común para almacén/componentes, asociado a compra, OP/lote/avance cuando aplique. No mantener un segundo kardex de ensamblaje después de la unificación.
- P.H., E.T. y P.T. tienen saldos/movimientos separados: inventario_ph/registro_inv_ph, inventario_et/registro_inv_et, inventario_pt/registro_inv_pt.
- Las salidas se producen en la etapa correspondiente: almacén al iniciar OP; pintura al completar avance de Pintura; componentes al completar Ensamblaje; P.T. al Despacho.
- Mantener reservas por pedido, OP y lote. No despachar stock libre como si perteneciera a un pedido.
- Compras tiene OC por proveedor y detalle; puede vincularse a un pedido o ser reposición de stock. Se pueden recepcionar líneas parcialmente; cada recepción actualiza inventario y kardex en una transacción, con control de idempotencia.

### 5.6 Simulación de capacidad: acuerdo vs. código

Reglas definidas por Jamir:

- Calcular en horas, sin días/plazos convertidos. Un único valor de horas normales por persona/semana, 48 por defecto y editable por feriados/horarios reducidos.
- Horas requeridas por producto/área = tiempo actual del producto en tiempo_producto × unidades pendientes de esa etapa. Sumar productos del PMP.
- Restar avances de la misma etapa y producto. Avance parcial reduce solo las unidades registradas.
- Dotación por área viene de trabajadores activos de trabajador.area y es editable en simulación. Despacho usa 1 persona fija.
- Mostrar dos alternativas: horas extra totales faltantes con la dotación actual y personas adicionales necesarias sin horas extra. Las horas extra son una bolsa para que el jefe la distribuya, no horas por trabajador.
- En la simulación se respeta la secuencia de áreas; al terminar un producto, el área continúa con el siguiente producto del PMP, no se queda detenida.

Código revisado en SimulacionCapacidadServicio.java:

- Lee tiempos actuales desde tiempo_producto al simular, aunque al crear el PMP también se guarda una copia histórica en orden_produccion_tiempo_plan.
- Calcula horas por etapa a partir de cantidad programada menos avances agregados de esa etapa.
- Actualmente compara cada área de forma independiente con horasSemana × personas. Extra = max(horas requeridas − horas disponibles, 0); personas adicionales se calculan como techo(horas requeridas / horas por persona) menos dotación.
- Guarda dotación/horas en capacidad_plan_maestro y sincroniza columnas antiguas en orden_produccion_tiempo_plan.
- **Pendiente:** el código actual aún no modela el pipeline/secuencia de áreas y el flujo continuo de productos descrito por Jamir. No presentarlo como simulación secuencial completa hasta implementarlo y verificarlo.
- La tabla orden_produccion_tiempo_plan es histórica; las simulaciones nuevas deben seguir leyendo los tiempos actuales desde tiempo_producto, como pidió Jamir.

### 5.7 Personal, asistencia y cuentas

- trabajador guarda personal y área; sus áreas alimentan la dotación de simulación.
- asistencia_personal guarda asistencia y quién registró/corrigió.
- usuario controla sesión y roles. La pantalla Gestión de usuarios existe; acceso por rol/módulo se definirá más adelante.
- No implementar asignación individual de trabajador a OP sin nueva instrucción.

## 6. Pedido: fuente de atendido y diagnóstico actual

### Cómo fluye atendido

La fuente acordada para cantidad atendida es registro_prod_hab con etapa activa DESPACHO, ligada a OP/lote y asignaciones de pedido. El estado COMPLETADA de OP/PMP no significa despacho.

En el flujo normal de EjecucionProduccionServicio, al registrar DESPACHO:

1. Inserta un evento en registro_prod_hab.
2. Retira P.T. reservado para pedido/lote.
3. Inserta registro_inv_pt tipo SALIDA_DESPACHO ligado a la línea y al evento.
4. Actualiza pedido_detalle.cantidad_atendida y orden_produccion.cantidad_entregada.
5. Completa la OP cuando lo despachado cubre su asignación.

PedidoServicio.listar() y obtener() también reconstruyen cantidad_atendida a partir de DESPACHO activo para reparar valores persistidos antiguos. Distribuyen por asignaciones OP/lote. La suma del evento usa EXISTS para no multiplicar el avance si una OP tiene varias líneas asignadas.

### Lectura directa de la base, 15/10/2026

| Pedido | Líneas activas | Solicitado | Atendido | DESPACHO activo | Interpretación |
|---|---:|---:|---:|---:|---|
| PED-2026-8197 | 4 | 20 | 0 | 0 eventos | OP21 (COMP-320LTS) y OP22 (COMP-500LTS) están COMPLETADA pero ambas cantidad_entregada=0, sin DESPACHO ni salida P.T. OP22 tiene 10 unidades de HABILITADO (lotes 7 y 3); OP21 no tiene avances en registro_prod_hab. Cero atendido corresponde a los registros actuales. |
| PED-2026-0333 | 27 | 115 | 36 | 4 eventos; suma 36 | BOT-500LTS 10, WIN-CA03HP 10, DIN-PQÑ20KW 10 y PUL-1000LTS 6 figuran atendidos. Quedan 79; el pedido debe seguir EN_PRODUCCION. Sus OP 3–6 tienen DESPACHO, pero cantidad_entregada continúa en 0 y no hay SALIDA_DESPACHO en registro_inv_pt: el historial está inconsistente. |

Conclusión: PED-2026-8197 no debe aparecer atendido solo por OP COMPLETADA; falta el registro de despacho acordado. En PED-2026-0333 sí hay 36 en el historial de despacho y la reconciliación, pero falta conciliar el kardex PT y cantidad_entregada. No se puede atribuir la inconsistencia a modificación manual sin auditoría de quién/cuándo insertó esos datos.

El dump del 14/10 no reflejaba estos datos; usar la consulta actual y no ese snapshot para diagnosticar estado del día 15.

### Qué falta verificar

- Consulta API sin sesión recibe 401. En esta revisión no se pudo comparar respuesta JSON autenticada con el DOM del navegador.
- Se observó el backend del puerto 8080 usando el classpath del proyecto; esto descarta que necesariamente estuviera arrancado desde otra copia en ese momento, pero no demuestra que la pantalla del navegador tenga sesión/datos frescos.
- Si 0333 sigue en cero tras actualizar: comparar GET autenticado /api/pedidos/{id} con SQL. Si 8197 sigue en cero, es consistente mientras no haya DESPACHO activo.
- Investigar si los eventos DESPACHO de 0333 corresponden a entregas reales o datos de prueba antes de ajustar inventario.

## 7. Base de datos actual

La instancia consultada mostró 34 tablas base:

### Comercial, seguridad y compras

- cliente, pedido, pedido_detalle, pedido_detalle_componente_ensamblaje
- proveedor, orden_compra, detalle_orden_compra, compras
- trabajador, usuario, asistencia_personal

### Catálogos, BOM, modelos y tiempos

- producto, producto_detalle, producto_ensamblaje_detalle
- producto_modelo_ensamblaje, producto_modelo_ensamblaje_detalle
- tiempo_producto

### PMP y producción

- orden_maestra_produccion, orden_produccion, lote_produccion
- asignacion_op_pedido, asignacion_lote_pedido, asignacion_produccion
- orden_produccion_tiempo_plan, capacidad_plan_maestro
- registro_prod_hab

### Inventario y movimientos

- inventario, registro_inv
- inventario_ph, registro_inv_ph
- inventario_et, registro_inv_et
- inventario_pt, registro_inv_pt

Lista comprobada por INFORMATION_SCHEMA:

    asignacion_lote_pedido
    asignacion_op_pedido
    asignacion_produccion
    asistencia_personal
    capacidad_plan_maestro
    cliente
    compras
    detalle_orden_compra
    inventario
    inventario_et
    inventario_ph
    inventario_pt
    lote_produccion
    orden_compra
    orden_maestra_produccion
    orden_produccion
    orden_produccion_tiempo_plan
    pedido
    pedido_detalle
    pedido_detalle_componente_ensamblaje
    producto
    producto_detalle
    producto_ensamblaje_detalle
    producto_modelo_ensamblaje
    producto_modelo_ensamblaje_detalle
    proveedor
    registro_inv
    registro_inv_et
    registro_inv_ph
    registro_inv_pt
    registro_prod_hab
    tiempo_producto
    trabajador
    usuario

Relaciones centrales:

    cliente → pedido → pedido_detalle → producto
    producto → producto_detalle → inventario
    producto → modelos → composición → inventario tipo ENSAMBLAJE
    pedido_detalle → componentes/configuración elegidos
    PMP → OP → lotes → avances
    OP → asignacion_op_pedido → pedido_detalle
    lote → asignacion_lote_pedido → pedido_detalle
    registro_prod_hab → movimientos de inventario de proceso/PT
    proveedor → orden_compra → detalle_orden_compra → compras/recepciones

### Migraciones y diferencias con SQL inicial

- SQL consolidado: Base de Datos Mysql/hrg_construmet_consolidada.sql. Mapa histórico: Base de Datos Mysql/MAPA_COMPLETO_BASE_DATOS_HRG.md.
- Migraciones clave: 2026-10-13-capacidad-por-plan-maestro.sql, 2026-10-13-inventarios-et-pt.sql, 2026-10-13-plan-maestro-capacidad-y-secuencia-op.sql, 2026-10-13-secuencia-lotes.sql, 2026-10-14-configuracion-ensamblaje-pedido.sql, 2026-10-14-inventario-unificado-y-consumos-por-etapa.sql y 2026-10-14-modelos-ensamblaje-por-producto.sql; más migraciones de costos, clasificación y trabajadores.
- Inventario de Almacén, Pintura y Ensamblaje se unificó en inventario y registro_inv usando TIP_INV. El modelo actual no tiene tablas inventario_ensamblaje ni registro_inv_ensamblaje separadas.
- El SQL consolidado inicial todavía enumera aquellas tablas separadas; la migración de unificación y el INFORMATION_SCHEMA actual prevalecen para la instancia activa.
- La migración inicial de configuración del pedido refería inventario_ensamblaje; la migración de unificación cambia referencias al inventario común. Seguir orden/versión de migraciones y verificar columnas/FK actuales antes de ejecutar.
- Algunas migraciones usan ALTER no idempotentes. Si hubo error parcial, inspeccionar cada sentencia ejecutada y el INFORMATION_SCHEMA antes de volver a correr.
- El mapa/dump del 14/10 indicó 33 tablas/versiones. El esquema consultado el 15/10 tiene 34; conteos anteriores no deben tratarse como actuales.

## 8. API y conexión frontend/backend

| Dominio | Prefijo | Operaciones principales |
|---|---|---|
| Sesión | /api/auth | login, sesión actual, logout y bootstrap. |
| Inventario | /api/inventario | CRUD, catálogos, movimientos, registros y entregas de consumible. |
| Ensamblaje | /api/ensamblaje/inventario | filtro tipo ensamblaje, kardex, componentes y modelos por producto. |
| Catálogos | /api/productos, /api/clientes, /api/proveedores | CRUD; tiempos de producto. |
| Pedidos | /api/pedidos | lista, detalle, alta, edición y baja lógica. |
| Compras | /api/compras/ordenes | alta/edición, envío y recepción parcial por línea. |
| PMP | /api/produccion/maestras | listar/crear/eliminar, secuencia, lotes y simular-capacidad. |
| OP | /api/produccion/ordenes | listar/detalle, iniciar, registrar/listar avances. |
| Inventarios de planta | /api/produccion/inventario-ph y /api/produccion/inventarios/{tipo} | saldos/movimientos P.H., E.T. y P.T. |
| RR. HH./admin | /api/trabajadores, /api/asistencia, /api/usuarios | trabajadores, asistencia y cuentas. |

La referencia de endpoints está en API_BACKEND_HRG.md. Usar js/api.js como cliente único. Al depurar, revisar Network: URL, status, cookie, CSRF, cuerpo y JSON; quitar claves/tokens antes de compartir evidencia.

## 9. Decisiones explícitas a preservar

- Editar los archivos de la carpeta HRG byllama indicada por Jamir.
- Elegir modelos compatibles en el pedido y repartir cantidad por modelo sin exceder unidades.
- Los lotes pertenecen a estructuras/OP, no a motores.
- Una sola vista y base de inventario, filtrada por TIP_INV para Almacén, Pintura y Ensamblaje.
- Almacén se consume al iniciar OP; Pintura al registrar avance de pintura; Ensamblaje al registrar el avance de ensamblaje; P.T. se retira al despacho.
- No planificar compras de motores por cada pedido; ingreso de stock manual/recepción y salida asociada al Ensamblaje.
- Pedido atendido proviene de DESPACHO registrado, no del estado de OP.
- Simulación de capacidad usa 48 h/persona/semana editable; sin días; horas por producto actuales; alternativa extra total vs. personas extra; secuencia en simulación.
- No asignar personal individualmente a OP por ahora.
- No agregar funciones ajenas al alcance pedido.

## 10. Regresiones y cautelas conocidas

- Se reportaron regresiones en PMP, selección de modelos, P.H./E.T./P.T., especificaciones, modales, inicio del servidor y atención de pedidos.
- Para cambio de producción validar avance, saldos, kardex, consulta PMP/OP/lote, pedido y pantalla tras recargar.
- Para modelos probar primera carga, buscar por código/nombre, cambiar producto, varias variantes, límites de cantidad, guardar y volver a consultar sin cerrar el detalle.
- Para inventarios comprobar filtro TIP_INV y que saldo/kardex se actualizan juntos.
- No confundir estado de pedido, estado de OP, avance por etapa, cantidad_entregada y movimientos PT.
- MySQL error 1175 Safe Update: filtrar UPDATE por clave. No recomendar desactivar Safe Updates como solución normal.
- Error 3750 sql_require_primary_key: las tablas temporales pueden requerir PK. Si un script falla, verificar qué sentencias anteriores sí ejecutaron y no asumir rollback de toda la sesión.
- Antes de reiniciar el puerto 8080, identificar PID, classpath y proceso padre. No terminar un servidor que el usuario sigue usando sin autorización.
- Un HTTP 500 se diagnostica con request y log backend; un toast por sí solo no identifica la sentencia/causa.

## 11. Verificación

- Tests Java viven en src/test/java; los informes Maven están en target/surefire-reports.
- Último resultado reportado antes de este documento: 58 pruebas Java pasaron. No se ejecutaron pruebas al crear este archivo; los tests unitarios no validan por sí solos base remota ni JSON de navegador autenticado.
- Hay pruebas de pedidos, PMP, ejecución de producción, inventarios, compras, autenticación, usuarios y capacidad. Confirmar si son unitarias/mock o integración antes de describirlas.
- Para migraciones probar sobre respaldo/restauración aislada primero; verificar FKs, saldos, restricciones y conciliación de kardex.
- Después de editar un módulo, hacer flujo por UI autenticada: login, crear/consultar, avance, saldos/kardex y refresh.

## 12. Pendientes

1. Conciliar OP que figuran COMPLETADA sin DESPACHO, cantidad_entregada o salida en registro_inv_pt. No cambiar datos hasta confirmar entregas reales.
2. Comparar GET autenticado de pedidos 8197 y 0333 con las consultas de DB si la interfaz difiere.
3. Confirmar si los DESPACHO de 0333 son pruebas o entregas reales; actualmente no tienen salidas P.T. asociadas.
4. Completar/validar la simulación secuencial de áreas con flujo continuo entre productos, manteniendo horas semanales como base.
5. Mantener prueba de regresión del selector de modelos, límite por cantidad y UTF-8.
6. Refactor MVC solo por módulo, preservando rutas y contratos existentes.
7. Para análisis de rendimiento total: restaurar dump actual en staging, comparar columnas/FK/índices con INFORMATION_SCHEMA y medir consultas representativas con EXPLAIN.
8. Confirmar con Jamir antes de introducir control de acceso por rol/módulo o asignaciones individuales.

## 13. Rutas de trabajo

Desde PowerShell:

    Set-Location 'C:\Users\Jamir\Documents\HRG byllama\Back End'
    .\mvnw.cmd spring-boot:run

Abrir http://localhost:8080/ e iniciar sesión. API sin sesión devuelve 401 por diseño.

- Backend: Back End/src/main/java/pe/hrg/construmet/
- Frontend: Back End/src/main/resources/static/
- Configuración sin secretos: Back End/src/main/resources/application.properties
- Variables de ejemplo: Back End/.env.example
- Migraciones: Back End/database/migrations/
- SQL consolidado: Base de Datos Mysql/hrg_construmet_consolidada.sql
- Dumps del usuario: C:\Users\Jamir\Documents\dumps; comprobar fecha antes de usar.

---

Este documento es una guía de continuidad, no una migración ni una regla inmutable. Si Jamir cambia una regla, actualizarla junto con el estado de implementación y la verificación necesaria.
