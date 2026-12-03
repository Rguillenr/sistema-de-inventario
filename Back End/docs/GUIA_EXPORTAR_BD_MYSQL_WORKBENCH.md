# Exportar la base de datos para analizarla

Esta guia explica como crear una exportacion desde MySQL Workbench. Para revisar el diseno completo necesito la estructura (tablas, columnas, indices, claves, vistas y rutinas) y, para validar datos y relaciones, una copia de los registros.

## 1. Exportacion completa

1. Abre MySQL Workbench y conectate a la instancia que contiene la base del sistema.
2. En el menu superior elige **Server > Data Export**.
3. En **Schemas**, pulsa **Refresh** si no aparece la lista y marca el esquema de HRG.
4. Selecciona todas sus tablas y vistas.
5. En **Export Options**, elige **Export to Self-Contained File** y asigna un nombre como `hrg_analisis.sql` en una carpeta local.
6. Elige **Dump Structure and Data**. No selecciones la opcion para omitir los datos de las tablas.
7. En las opciones avanzadas, incluye los procedimientos y funciones almacenados y los eventos si Workbench los muestra.
8. Pulsa **Start Export** y espera a que el estado indique que termino sin errores.

Workbench usa `mysqldump` para esta exportacion. La documentacion oficial describe la seleccion de esquemas, la salida a un archivo SQL unico y la opcion de incluir u omitir los datos: [SQL Data Export and Import Wizard](https://dev.mysql.com/doc/workbench/en/wb-admin-export-import-management.html).

## 2. Exportacion solo de estructura

Si el archivo completo es muy grande o contiene informacion privada, repite los pasos y elige **Dump Structure Only**. Este archivo sirve para revisar tablas, columnas, indices y relaciones, pero no permite comprobar datos reales, duplicados ni registros sin relacion.

Para analizar tambien los datos, crea una copia de trabajo y anonimiza antes nombres, documentos, telefonos, correos y otra informacion personal. Conserva las claves numericas y relaciones entre tablas para que la copia siga siendo util.

## 3. Antes de compartir el archivo

- No adjuntes `.env`, capturas de la conexion, contrasenas, claves privadas ni el archivo de configuracion de Workbench.
- No incluyas credenciales en el nombre, contenido o notas del archivo.
- Revisa si hay datos personales o comerciales; usa una copia anonimizada cuando corresponda.
- Si el `.sql` es muy grande, comprimelo en `.zip` y adjunta el archivo resultante en el chat.
- Adjunta el dump aqui. No importes ni restaures ese archivo en la base de produccion.

Con el archivo revisare el esquema, claves e indices, relaciones y registros huerfanos, valores nulos, duplicados, consistencia de datos y correspondencia con entidades, repositorios y consultas del backend. Tambien preparare una lista de campos aparentemente sin uso con evidencia en el codigo antes de recomendar cambios.
