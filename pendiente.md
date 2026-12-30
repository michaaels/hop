# Cuatro funciones para Hop 2.21, en pausa

Son las que tiene el conector y Hop 2.21 todavía no. En pausa desde el 29 de diciembre de 2026. Ninguna está publicada.

## 1. Buscar qué flujos usan una tabla: casi terminada

Rama `mcp-tables`, desde `main` de Apache Hop.

- **Hecho:** el índice del MCP guarda las tablas y qué transform o acción las lee, las escribe o las nombra. Lo saca de lo que cada paso declara, de sus opciones y de su SQL. Cuando no se puede saber qué tabla es, lo dice en vez de callarlo. El manual está escrito.
- **Comprobado:** pasan las pruebas de lo que cambia. La búsqueda en el SQL se comparó con el analizador del plugin OpenLineage en 3.723 sentencias de los ejemplos de Hop: coincide en el 97 %.
- **Falta:** probarla en un Hop real, con y sin ese plugin; pasar todas las pruebas del módulo; ampliar las pruebas de integración; y escribir los textos en inglés.

## 2. Deshacer un cambio aplicado: sin empezar

Una herramienta `undo_proposal`, con el permiso de aplicar. Guarda en memoria el archivo como estaba antes de `apply_proposal` y lo restaura, o borra el archivo si era nuevo. Se niega si alguien lo ha tocado después. Caduca como las propuestas.

## 3. Comparar: sin empezar

- `compare_files`, con el permiso de proponer: dos pipelines o workflows del proyecto. Dice qué pasos y uniones sobran, faltan o cambian, sin contar la posición ni las fechas.
- `compare_environments`, con el permiso de gestionar: qué variables están solo en un entorno, cuáles difieren y cuáles están vacías. Nunca enseña valores. Se apoya en `mcp-manage-scope`.

## 4. Ver filas de muestra de una ejecución: sin empezar

`get_execution_rows`, con el permiso de ejecutar, porque enseña datos. Lee las filas que un perfil de datos guardó en la auditoría, con límites y sin secretos. Se apoya en `mcp-run-scope`.

## Al terminar

Unirlas a `mcp-all`, probarlas juntas por MCP en un Hop real y añadirlas a `guion/genera.py`, que solo enseña lo que ya se puede publicar.
