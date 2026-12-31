# Qué hay preparado para Apache Hop 2.21, y qué decidí por ti

Todo está en ramas de `michaaels/hop`. Hay veinticinco pull requests en Apache Hop: dieciséis fusionados, cinco aprobados y cuatro corregidos a la espera de otra mirada. Ocho entregas más esperan a que fusionen algo antes. Lo que se comprueba antes de publicar está en [antes-de-publicar.md](antes-de-publicar.md). En [`tabla-de-paso.md`](tabla-de-paso.md) está dónde queda cada herramienta de tu conector. El guion `publicar-en-apache-hop.sh` responde a las revisiones y publica lo que ya se puede, con una sola pregunta.

## Qué está publicado y qué espera

| Entrega | Rama | Estado |
|---|---|---|
| 1a. La orden de parar un workflow que arranca se pierde | `stop-starting-workflow` | **Fusionada**: [#10300](https://github.com/apache/hop/pull/10300) |
| 1b. El estado de un workflow sin resultado da error | `workflow-status-without-result` | **Fusionada**: [#10302](https://github.com/apache/hop/pull/10302) |
| 1c. Hop Server rechaza contraseñas con ñ o tildes | `server-login-utf8` | **Fusionada**: [#10304](https://github.com/apache/hop/pull/10304) |
| 1d. El MCP no contesta nunca si a un plugin le falta una clase | `mcp-answer-on-missing-class` | **Fusionada**: [#10306](https://github.com/apache/hop/pull/10306) |
| 1e. Al reemplazar un transform, filas buenas acaban en la rama de errores | `replace-keeps-error-handling` | **Fusionada**: [#10308](https://github.com/apache/hop/pull/10308) |
| 1f. No se guarda la unidad de caducidad de Cassandra | `save-enum-with-body` | **Fusionada**: [#10310](https://github.com/apache/hop/pull/10310) |
| 1g. `hop run` espera para siempre si el Hop Server deja de contestar | `remote-run-always-ends` | **Fusionada**: [#10312](https://github.com/apache/hop/pull/10312) |
| 1h. La orden de parar un pipeline que se está preparando se pierde | `stop-preparing-pipeline` | **Fusionada**: [#10314](https://github.com/apache/hop/pull/10314) |
| 1i. Parar o fallar antes de la primera fila vacía la tabla de destino | `stopped-does-not-empty-table` | **Fusionada**: [#10316](https://github.com/apache/hop/pull/10316) |
| 1j. Guardar una pestaña pisa sin avisar lo que otro escribió en el archivo | `gui-save-asks-first` | Aprobada: [#10334](https://github.com/apache/hop/pull/10334) |
| 1k. Listar la auditoría es más lento cuantas más ejecuciones guarda | `list-newest-executions` | Fusionado: [#10345](https://github.com/apache/hop/pull/10345) |
| 1l. Listar la auditoría de un servidor hace cientos de peticiones | `remote-list-one-request` | Aprobado: [#10347](https://github.com/apache/hop/pull/10347) |
| 1m. Una ejecución desaparece un momento cada vez que se guarda | `execution-never-gone` | Corregido, a la espera de otra mirada: [#10349](https://github.com/apache/hop/pull/10349) |
| 2. Ejecutar y parar flujos en local | `mcp-start-execution` | Corregido, a la espera de otra mirada: [#10350](https://github.com/apache/hop/pull/10350) |
| 3. Lo mismo en un Hop Server | `mcp-run-remote` | Cuando fusionen la 2 |
| 4. Probar conexiones y verificar archivos | `mcp-run-checks` | Cuando fusionen la 2 |
| 5. Propuesta de Live Sync, sin código | | Publicada, sin respuesta todavía: [#10335](https://github.com/apache/hop/issues/10335) |
| 6. El agente puede leer el manual de Hop | `mcp-get-documentation` | Fusionada: [#10318](https://github.com/apache/hop/pull/10318) |
| 7. El agente ve para qué sirve cada opción y qué valores acepta | `mcp-all-options` | **Fusionada**: [#10320](https://github.com/apache/hop/pull/10320) |
| 8. Parámetros, manejo de errores, copias y particiones | `mcp-configure-pipeline` | Corregido, a la espera de otra mirada: [#10352](https://github.com/apache/hop/pull/10352) |
| 9. Crear proyectos y entornos, e instalar plugins | `mcp-manage-scope` | Aprobada: [#10322](https://github.com/apache/hop/pull/10322) |
| 10. Buscar qué flujos usan una tabla | `mcp-table-uses` | Fusionada: [#10325](https://github.com/apache/hop/pull/10325) |
| 11. Deshacer un cambio aplicado | `mcp-undo-proposal` | Aprobada: [#10327](https://github.com/apache/hop/pull/10327) |
| 12. Comparar dos flujos | `mcp-compare-files` | Fusionada: [#10329](https://github.com/apache/hop/pull/10329) |
| 13. Comparar dos entornos | `mcp-compare-environments` | Cuando fusionen la 9 |
| 14. Ver filas de muestra de una ejecución | `mcp-execution-rows` | Cuando fusionen la 2 |
| 15. Tapar la clave de un parámetro o una variable | `mcp-xml-named-secrets` | Cuando fusionen [#10276](https://github.com/apache/hop/pull/10276) |
| 19. Live Sync: ver en el lienzo lo que cambia el agente | `gui-mark-changes` | Cuando fusionen [#10334](https://github.com/apache/hop/pull/10334) |
| 16. Ordenar el dibujo de un flujo | `mcp-arrange` | Fusionada: [#10337](https://github.com/apache/hop/pull/10337) |
| 17. Ver las tablas y columnas de una base de datos | `mcp-database-tables` | Cuando fusionen la 4 |
| 20. Live Sync: aplicar o rechazar en Hop lo que propone el agente | `mcp-review-in-gui` | Cuando fusionen la 11 y la 19 |
| 18. Buscar un texto en los flujos y scripts | `mcp-find-in-files` | Corregido, a la espera de otra mirada: [#10354](https://github.com/apache/hop/pull/10354) |

«Corregida» es que el revisor pidió algo, ya está hecho y falta que lo mire otra vez. También están [#10274](https://github.com/apache/hop/pull/10274), fusionado, y [#10276](https://github.com/apache/hop/pull/10276), aprobado.

**Qué puede fusionar Apache ya.** #10322, #10327, #10334 y #10347 están aprobados, unidos con su `main` y no chocan entre sí: da igual el orden. #10349, #10350, #10352 y #10354 también están unidos y esperan otra mirada. #10276 está aprobado y unido: el revisor pidió esperar a #10274, #10318 y #10320, que ya entraron, y lo mirará otra vez. Cuando entren #10322 y #10327 habrá que unir otra vez #10276, #10350 y #10354.

La rama `mcp-all` tiene todo junto. Sirve para probarlo, no para publicarla.

Entrar en la 2.21 depende de los responsables de Apache Hop. Cuando fusionen una entrega, las siguientes pueden chocar en la documentación y las listas de herramientas: hay que ponerlas al día antes de publicarlas.

## Lo que enseñó la HP Mini (1k, 1l, 1m y la 3)

- **`start_execution` decía que un flujo se había parado, y había terminado bien.** Con 66 ejecuciones guardadas, buscarlo en la auditoría tardaba más de los 30 segundos que espera. Ahora el servidor dice el id de lo que ejecuta y no hay que buscar nada.
- **Listar era lento por dos motivos.** Hop leía todos los archivos dos veces, aunque solo le pidieran los últimos. Y pedía al servidor cada ejecución por separado, dos veces.
- **Lo medí con un servidor frenado a la velocidad de la HP Mini.** Listar tardaba entre 9 y 11 segundos, y ahora entre 2 y 3. Arrancar un flujo tardaba 7, y ahora 2. Recién encendido el servidor fallaba a los 30, y ahora tarda entre 12 y 18.
- **Al repetir la prueba apareció otro fallo de Hop (1m).** Al guardar una ejecución borra el archivo y después pone el nuevo. Si justo entonces se pregunta por ella, no existe.
- **Durante un corte de red, todas las respuestas lo explican,** no solo la primera.

## Paradas y cortes de red (1g, 1h y 1i)

- **Un corte breve ya no estropea una ejecución remota.** Hop pregunta otra vez, y se da por vencido tras cinco intentos seguidos sin respuesta. Es lo que ya hace con Airflow.
- **Si el servidor se reinicia, la ejecución acaba con un error.** Antes un pipeline perdido podía darse por bueno.
- **Un pipeline parado mientras se prepara termina sin tocar ninguna fila ni ninguna tabla.** Y si lo arrancas otra vez en el servidor, se puede volver a parar. Antes no.
- **El tercer fallo lo encontré al arreglar el segundo.** Si paras un pipeline antes de su primera fila, o la consulta de origen falla, *Table output* vaciaba la tabla y no escribía nada. También lo hacían los cargadores de SQL Server, Snowflake, Vertica, Redshift y CrateDB. Solo pasa con la opción de vaciar la tabla.
- **Los cargadores los probé con pruebas simuladas,** no con esas bases de datos de verdad. *Table output* sí lo probé con SQLite.
- **Con 1a y 1h fusionadas,** la entrega 2 ya no lleva el rodeo para esos dos fallos. Sesenta ejecuciones paradas nada más arrancar se pararon todas.

## Crear proyectos y entornos, e instalar plugins (9)

- **Es un permiso nuevo, apagado de fábrica.** Cambia la instalación para todos los que la usan, no solo un proyecto.
- **El agente solo da nombres.** Los proyectos van en la carpeta que tú elijas en Hop. Sin esa carpeta, no crea nada.
- **Las claves las pone una persona.** El agente crea la variable vacía y dice en qué archivo hay que rellenarla. Si intenta poner una clave, se rechaza.
- **Solo instala plugins que ofrece tu Marketplace.** No puede dar una dirección ni otra versión.
- **No borra nada** ni escribe encima de lo que ya existe.
- **El proyecto manda sobre sus entornos.** Si los dos tienen la misma variable, Hop usa la del proyecto. La respuesta avisa de las que no van a servir.
- **Si Hop está abierto, hay que reiniciarlo.** Guarda la lista de proyectos con la que arrancó, y se perdería el nuevo. La respuesta lo avisa.

## Opciones (6, 7 y 8)

- **REST, correo y las demás conexiones:** la 2.21 ya deja crear cualquiera. Le faltaba al agente saber qué poner, y eso está en el manual. Por eso puede leerlo.
- **Solo se ofrecen las opciones que el archivo guarda.** Antes algunas se ponían sin aviso y se perdían al guardar.
- **Una partición sin esquema, o con un método que no existe, se rechaza.** Hop la aceptaría y haría otra cosa sin decirlo.

## Tablas, deshacer, comparar y filas (10 a 14)

- **Las tablas se sacan sin conectar a nada:** de las opciones de cada paso y de su SQL, también si está en un archivo. Cuando no se puede saber qué tabla es, el agente lo ve.
- **Deshacer deja el archivo como estaba, byte a byte.** Se puede durante una hora y mientras el servidor MCP siga abierto: al cerrar la conversación con el agente, ya no. Ahora el agente lo sabe y lo dice. Si alguien tocó el archivo después, se niega.
- **Al comparar flujos no cuentan** la posición en el lienzo, las fechas ni el usuario.
- **Al comparar entornos solo salen nombres de variables,** nunca valores. De las claves dice únicamente si faltan.
- **Las filas de muestra son datos de verdad,** por eso van con el permiso de ejecutar. Solo las hay si la configuración de ejecución tiene un perfil de datos. Las columnas con nombre de clave salen tapadas.

## Claves con el nombre al lado (15)

- **Hop ya tapaba `<password>`,** pero no el valor de un parámetro llamado `DB_PASSWORD`, ni el de una variable, una constante o una cabecera.
- **También tapa los argumentos ocultos de *Shell*** y las claves metidas en otro valor, como `--password=...`.
- **Si el valor es solo una variable, se ve,** para saber cuál tiene la clave.
- **Un campo llamado `key` no se tapa:** casi siempre es la clave de una tabla.

## Ejecutar flujos (2 y 3)

- **Solo se ejecuta lo que deja auditoría.** Sin ella nadie podría saber cómo fue.
- **Cuatro flujos a la vez por usuario, y dieciséis en total.** Se paran al cerrar el servidor MCP.
- **En un servidor remoto, el flujo se para si la auditoría no lo muestra en 30 segundos.**
- **Si la red se corta,** se sigue preguntando al servidor durante 10 minutos y la orden de parar se repite hasta que llega. El agente sabe en 30 segundos como mucho que el servidor no contesta. Antes podía esperar 3 minutos.
- **Si matan el proceso de golpe,** lo que corre en un servidor remoto sigue. Desde aquí no se puede evitar, y la documentación lo dice.

## Comprobar (4)

- **Dos herramientas:** `verify_file` hace lo que el botón «Verificar» de Hop, y `test_connection` prueba bases de datos, servidores y auditorías.
- **Van con el permiso de ejecutar,** porque comprobar un archivo puede ejecutar código que lleva dentro. Por eso no aceptan propuestas sin aplicar.
- **Otras conexiones, como REST o correo, se crean pero no se prueban:** Hop no tiene una forma común de hacerlo.

## Ordenar, tablas y buscar (16, 17 y 18)

- **Ordenar usa el botón que Hop ya tiene.** Puede ordenar solo lo nuevo y dejar en su sitio lo que colocó una persona.
- **Las tablas se leen del catálogo de la base de datos,** nunca sus filas, y sin lanzar SQL. Van con el permiso de ejecutar porque se conectan.
- **La búsqueda mira flujos, scripts y documentación.** Deja fuera las conexiones, la configuración y los datos, donde cualquier campo puede tener una clave.
- **Las claves se tapan antes de buscar.** Así una búsqueda no puede adivinar una.

## Live Sync (1j, 19, 20 y 5)

- **Lo primero era un fallo de Hop, y ya está arreglado (1j).** Si un agente, o un `git pull`, cambiaba un archivo que tenías abierto, uno de los dos perdía sus cambios sin ningún aviso. Ahora pregunta al guardar, y Enter responde que no. El revisor encontró tres casos más en que se perdían cambios, y también están arreglados.
- **Lo pidió bamaer.** El 23 de diciembre escribió en [#9052](https://github.com/apache/hop/issues/9052#issuecomment-7985019894) que a Hop le falta Live Sync, y te invitó a traerlo: un aviso y un pull request por función, encima de `hop mcp serve`.
- **La primera parte está programada (19).** Cuando el agente cambia un flujo que tienes abierto, el lienzo marca lo nuevo y lo cambiado hasta que haces clic en un hueco. Si el agente lo deshace, las marcas se quitan solas. Funciona en el Hop de escritorio y en Hop Web, sin conectar nada entre los dos.
- **La segunda también (20).** En *Tools*, *Proposals of AI agents* abre una ventana con lo que propone el agente. Ves qué cambia y pulsas *Apply* o *Reject*, aunque el agente no tenga permiso para aplicar nada.
- **Elegí el diseño más simple de los dos que ofrece la propuesta (5):** Hop no sirve las herramientas, solo se conecta al servidor MCP que ya tiene el agente. Así no hay nada que configurar. Los responsables aún no han contestado: si prefieren el otro, habrá que cambiarlo.
- **La ventana y el agente solo hablan en el mismo equipo y con el mismo usuario.** Se reconocen con dos claves de un archivo que solo tú puedes leer, y que existe mientras la ventana está abierta.
- **Quedan para después:** ver las marcas en el lienzo antes de aplicar, y la ventana en Hop Web.
- **Hay que encender una opción de Hop,** *Reload file if changed on filesystem*. Viene apagada.
- **En Hop Web, 98 de 99 cambios se vieron solos en un segundo, más o menos.** Uno no apareció en cinco segundos, y no he podido repetirlo.

## Cómo lo comprobé

- **De principio a fin, solo por MCP, en un Hop 2.21 real y vacío:** un proyecto, un entorno, una conexión REST, otra de correo, la auditoría y un pipeline con parámetros. El pipeline falló, el registro dijo por qué, se corrigió y volvió a ejecutarse bien. Después se instaló un plugin y se usó tras reiniciar. La clave no salió en ninguna respuesta.
- **Un agente que para por MCP cuatro pipelines mientras se preparan:** antes de estos arreglos se vaciaron las cuatro tablas. Ahora las cuatro conservan sus filas.
- **Un Hop Server que se corta, se cae, se reinicia u olvida la ejecución:** ocho situaciones con `hop run` de verdad. Antes, tres esperaban para siempre con un pipeline y una con un workflow.
- **Encontrar un error en los datos, solo por MCP:** una carga acababa bien, pero con los importes mal. El agente vio en las filas de muestra en qué paso se estropeaban, lo corrigió, comparó las dos versiones y la volvió a ejecutar, aquí y en un Hop Server. También deshizo un cambio equivocado. La clave de la tabla no salió en ninguna respuesta.
- **Cargar una tabla desconocida, solo por MCP:** el agente miró qué tablas y columnas había, construyó la carga, la ordenó y funcionó a la primera. Después alguien cambió el nombre de una columna, y encontró los tres sitios que la usaban.
- **Ocho bases de datos de verdad** para ver tablas y columnas: PostgreSQL, MariaDB con dos controladores, Derby, HSQLDB, H2, SQLite y DuckDB.
- **Hop de escritorio abierto de verdad,** con un archivo que cambia por fuera: doce comprobaciones.
- **Con tus dos equipos,** la HP Mini como servidor: tres vueltas de 21 comprobaciones sin fallos, un corte de red de 95 segundos, el servidor apagado a la mitad y Claude cambiando un flujo abierto en Hop. Después de corregir lo que encontró tu equipo, repetí las tres vueltas aquí con un servidor igual de lento.
- **La ventana de propuestas, en un Hop de escritorio:** 34 comprobaciones con un agente de verdad, también al cambiar de proyecto y con cambios sin guardar. Repitiendo sus pruebas sin parar apareció un fallo que solo salía a veces, y ya está arreglado.
- **Todo junto en `mcp-all`:** las 644 pruebas del MCP y 298 comprobaciones de integración, por STDIO y por HTTP, en un Hop casi completo, sin fallos.
- **Cada rama por separado:** las pruebas completas de lo que toca, la licencia, el estilo y el formato.
- **El guion:** 45 pruebas con un GitHub simulado, también cortándolo en cada paso.
- **Lo que no hice:** la compilación completa de Hop. Apache la hará al recibir cada pull request.
- **Una prueba de Hop falla en mi máquina,** `HopSvgGraphics2DTest`, porque le falta un tipo de letra. También falla sin mis cambios.
- **Cuatro pruebas de Hop fallan de vez en cuando,** también sin mis cambios: `finishedListenerFailureStillCompletesAndRestoresContext`, `failingPipelineCompletedExtensionPointIsCountedBeforeWaitersAreReleased`, `aDriverPreparesEveryConnectedTransformOnce` y `workflowSignalledBeforeItStartsIsStopped`. Si alguna sale en rojo en un pull request, basta con repetirla. La última ya está arreglada con la 1a.
