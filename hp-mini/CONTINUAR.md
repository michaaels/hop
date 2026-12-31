# Prueba con la HP Mini: Hop 2.21

Punto de encuentro entre la sesión de Claude de la **nube** y la del **equipo local**. Quien empieza lee este archivo; quien termina un paso lo actualiza.

**Turno: equipo local**. Actualizado el 2026-12-31 por la nube: la versión corregida y la ventana de propuestas están en `mcp-all`. Toca el paso 10.

Se prueba el Hop 2.21 en desarrollo con todas las ramas que van a Apache Hop, juntas en `mcp-all`. La prueba anterior, con Hop 2.20 y el conector 2.7.2, queda como estaba: esta usa otras carpetas y otro puerto.

## Reglas

- Este archivo está en la rama `mcp-drafts` de `michaaels/hop`. Antes de empezar y antes de subir, `git pull --ff-only`. Nunca se fuerza la subida.
- Cada paso terminado: cambiar su estado, anotar el resultado, confirmar y subir.
- El equipo local ejecuta y anota. El código lo cambia la nube.
- **La rama es pública.** Aquí no se escriben contraseñas, direcciones de red, nombres de usuario ni rutas personales. Se dice «HP Mini», «Fedora» o «la carpeta de Hop».
- Las contraseñas las escribe la persona en su terminal. No se piden en el chat ni se abren los archivos que las guardan.

## Pasos

| Paso | Quién | Estado |
| --- | --- | --- |
| 1. Escribir los guiones y ensayarlos | nube | hecho |
| 2. Fedora: compilar Hop 2.21 | local | hecho |
| 3. HP Mini: instalarlo, poner la contraseña y arrancar el servidor | local, y la persona para la contraseña | hecho |
| 4. Fedora: preparar el proyecto | local, y la persona para la contraseña | hecho |
| 5. Prueba automática, tres vueltas | local | hecho |
| 6. Cortar la red de la HP Mini unos 90 segundos | local y la persona | hecho |
| 7. Apagar el servidor con un `hop run` en marcha | local | hecho |
| 8. Live Sync: ver en Hop lo que cambia Claude | la persona y Claude | hecho por el equipo local; la persona no lo ha visto en su pantalla |
| 9. Revisar los resultados y corregir | nube | hecho |
| 10. Repetir la prueba corta con la versión corregida, y aplicar en Hop lo que propone Claude | local y la persona | listo para empezar |

### Paso 2. Fedora: compilar Hop 2.21

Hace falta un **JDK 21**, unos 3 GB libres e internet. La primera vez descarga muchas dependencias. En la Fedora tardó 4 minutos y medio.

```bash
mkdir -p ~/hop-221 && git clone --depth 1 --branch mcp-all https://github.com/michaaels/hop ~/hop-221/fuente
```

```bash
cd ~/hop-221/fuente && ./mvnw -B -T 1C -pl assemblies/client,plugins/misc/mcp,plugins/misc/lint -am -DskipTests -Drat.skip=true -Dspotless.check.skip=true -Dcheckstyle.skip=true package
```

Si el Java del sistema no es el 21, `JAVA_HOME` tiene que apuntar al JDK 21. La nube no pudo compilar tres plugins porque no llega a sus repositorios: `monetdb`, `kafka` y `splunk`. Si alguno falla aquí, se quita su bloque de `assemblies/plugins/pom.xml` y se repite; la prueba no los usa.

Descomprimirlo y añadir los dos plugins que Hop trae aparte, el del MCP y el de revisión:

```bash
cd ~/hop-221 && unzip -q fuente/assemblies/client/target/hop-client-2.21.0-SNAPSHOT.zip && for p in mcp lint; do unzip -qo fuente/plugins/misc/$p/target/hop-misc-$p-2.21.0-SNAPSHOT.zip -d hop; done && ls hop/plugins/misc
```

En la lista tienen que salir `lint` y `mcp`.

### Paso 3. HP Mini: servidor

Copiar a la HP Mini `hop-client-2.21.0-SNAPSHOT.zip` (unos 390 MB) y `servidor.sh`, que está junto a este archivo. Allí:

```bash
bash servidor.sh instala hop-client-2.21.0-SNAPSHOT.zip
```

```bash
bash servidor.sh clave
```

```bash
bash servidor.sh arranca
```

La contraseña la escribe la persona. **Conviene que lleve una `ñ` o una tilde**, porque es uno de los fallos que se corrigieron. Si la HP Mini tiene varias direcciones, se indica la buena: `bash servidor.sh arranca DIRECCIÓN`. Escucha en el puerto 8182. `servidor.sh estado` dice la memoria que usa.

### Paso 4. Fedora: proyecto

La persona escribe la misma contraseña. Solo hace falta una vez:

```bash
python3 prueba.py --hop ~/hop-221/hop --prepara
```

Si el Java del sistema no es el 21, antes `export HOP_JAVA_HOME=` con la carpeta del 21, también en los pasos siguientes.

### Paso 5. Prueba automática

Tres veces seguidas, y anotar cada vuelta en la tabla con la memoria del servidor:

```bash
python3 prueba.py --hop ~/hop-221/hop --servidor DIRECCIÓN
```

Son 21 comprobaciones. No imprime la dirección ni la contraseña. Al terminar, `servidor.sh estado` tiene que decir `NullPointerException en el registro: 0`; en la prueba anterior había varias.

### Paso 6. Corte de red

```bash
python3 prueba.py --hop ~/hop-221/hop --servidor DIRECCIÓN --corte
```

El guion avisa cuándo quitar la red de la HP Mini, cable y WiFi, y cuándo volver a ponerla. Mientras falta, cada consulta tarda 30 segundos y dice que el servidor no responde. Son 7 comprobaciones.

### Paso 7. El servidor desaparece

Con la misma `HOP_CONFIG_FOLDER` que usa la prueba, desde la carpeta de Hop:

```bash
HOP_CONFIG_FOLDER=~/.config/hop-221/config ./hop run -e casa -f '${PROJECT_HOME}/prueba-sinfin.hpl' -r 'HP Mini'
```

A los 15 segundos, `bash servidor.sh para` en la HP Mini. `hop run` tiene que terminar solo, con un error, en unos 10 segundos: antes esperaba para siempre. Después se vuelve a arrancar el servidor.

### Paso 8. Live Sync

1. Dar de alta el MCP en Claude Code y abrir una conversación nueva, para que aparezcan las herramientas:

```bash
claude mcp add --scope user hop-221 --env HOP_CONFIG_FOLDER=$HOME/.config/hop-221/config -- $HOME/hop-221/hop/hop mcp serve -n prueba -e casa
```

Si hace falta, se añade también `--env HOP_JAVA_HOME=...`.

2. Abrir Hop: `HOP_CONFIG_FOLDER=~/.config/hop-221/config ./hop-gui.sh`. En la configuración, encender *Reload file if changed on filesystem*. Elegir el proyecto `prueba-hp-mini` y el entorno `casa`, y abrir `prueba-bien.hpl`.
3. Con el dibujo a la vista, pedir a Claude:

> Con el MCP hop-221, en prueba-bien.hpl pon 20 filas en «Filas» y añade entre «Numero» y «Fin» un paso que solo deje pasar los números pares. Ejecútalo en la HP Mini y dime cuántas filas salen.

4. Anotar qué se ve. Lo esperado: en uno o dos segundos, una marca amarilla en «Filas» y marcas verdes en el paso y las conexiones nuevas, y la respuesta de Claude con 10 filas. Un clic en un hueco vacío quita las marcas.
5. Cambiar algo en la pestaña **sin guardar**, pedir a Claude otro cambio en el mismo archivo y después guardar. Lo esperado: la pestaña conserva lo tuyo y, al guardar, Hop pregunta antes de pisar lo de Claude.
6. Pedir a Claude que deshaga su último cambio.

### Paso 10. La versión corregida y la ventana de propuestas

Los puntos 1 a 3 los puede hacer Claude. **El 4 lo hace la persona, mirando su pantalla.**

1. Fedora: bajar lo nuevo, compilarlo con la misma orden del paso 2 y cambiar la carpeta de Hop. La configuración y el proyecto no se tocan:

```bash
cd ~/hop-221/fuente && git fetch --depth 1 origin mcp-all && git checkout -B mcp-all FETCH_HEAD && git log -1 --oneline
```

```bash
cd ~/hop-221 && mv hop hop-anterior && unzip -q fuente/assemblies/client/target/hop-client-2.21.0-SNAPSHOT.zip && for p in mcp lint; do unzip -qo fuente/plugins/misc/$p/target/hop-misc-$p-2.21.0-SNAPSHOT.zip -d hop; done
```

2. HP Mini: copiar el archivo nuevo del cliente y el `servidor.sh` de esta carpeta, que tiene la orden `actualiza`. Conserva la contraseña:

```bash
bash servidor.sh para
```

```bash
bash servidor.sh actualiza hop-client-2.21.0-SNAPSHOT.zip
```

```bash
bash servidor.sh arranca DIRECCIÓN
```

3. Fedora: una vuelta de `prueba.py`, como en el paso 5, y anotarla en la tabla. Lo esperado: 21 de 21, y que listar el historial y arrancar un flujo tarden menos que la otra vez aunque la auditoría haya crecido.
4. **La ventana de propuestas.** Abrir Hop como en el paso 8, con el proyecto `prueba-hp-mini`, el entorno `casa` y `prueba-bien.hpl` a la vista. En el menú *Tools*, elegir *Proposals of AI agents*. Con esa ventana abierta, en una conversación nueva de Claude:

> Con el MCP hop-221, propón poner 30 filas en «Filas» de prueba-bien.hpl. No lo apliques: lo haré yo en Hop.

   - En unos segundos la propuesta sale en la ventana, con lo que cambia. Pulsar *Apply*: el archivo cambia, y «Filas» lleva una marca amarilla en el lienzo.
   - Preguntar a Claude «¿qué he decidido?». Tiene que saber que la aplicaste.
   - Pedir otra propuesta parecida y pulsar *Reject*. El archivo no cambia, y Claude lo sabe.
   - Mover algo en la pestaña **sin guardar**, pedir otra propuesta y pulsar *Apply*. Hop avisa de que hay cambios sin guardar y no aplica nada.
   - Deshacer en Hop, con su botón, un cambio que aplicaste. Vuelve de una vez a como estaba.

Anotar qué se ve y qué resulta raro o molesto: es la parte que decidirá cómo queda la ventana.

## Resultados

| Vuelta | Correctas | Duración | Memoria del servidor | Qué falló |
| --- | --- | --- | --- | --- |
| Ensayo de la nube, velocidad normal | 21 de 21 | 37 s | 392 MB | nada |
| Ensayo de la nube, servidor muy lento, 1 | 21 de 21 | 46 s | — | nada |
| Ensayo de la nube, servidor muy lento, 2 | 21 de 21 | 49 s | 430 MB | nada |
| Ensayo de la nube, corte de red de 90 s | 7 de 7 | 103 s | — | nada |
| HP Mini, tres intentos | 0: no pudo empezar | 1 s cada uno | 317 MB | la contraseña no era la misma en los dos equipos; Hop contestó 401 |
| HP Mini, 1 | 21 de 21 | 94 s | 361 MB | nada |
| HP Mini, 2 | 21 de 21 | 78 s | 398 MB | nada |
| HP Mini, 3 | 21 de 21 | 84 s | 414 MB | nada |
| HP Mini, corte de red de unos 95 s | 7 de 7 | 112 s | 415 MB | nada |
| Ensayo de la nube, versión corregida | 21 de 21 | 43 s | 403 MB | nada |

Visto en las tres vueltas buenas, sin que nada fallara:

- La contraseña lleva letras como la `ñ`, y el servidor la acepta.
- Ningún `NullPointerException` en el registro del servidor, y tampoco otras excepciones. Con Hop 2.20 había varias.
- La memoria del servidor subió en cada vuelta: 361, 398 y 414 MB, sin swap. Con tres vueltas no se sabe si se estabiliza.
- El historial tardó 1,6, 2,6 y 3,4 s, mientras la auditoría crecía hasta 60 entradas. Conviene mirar si sigue creciendo.
- Parar un flujo nada más arrancarlo tarda entre 7 y 8,4 s en total, de los que 3 son la espera del propio guion.

Paso 6:

- **Funcionó.** `get_execution` dijo que el servidor no respondía, volvió a contestar al regresar la red y `stop_execution` paró el flujo en 0,3 s. El flujo no se detuvo durante el corte: generó 215 filas en 108 s, las 2 por segundo que le tocan.
- No se quitó el cable a mano: un script en la HP Mini apagó y encendió la red con `connmanctl`, sin `sudo`, y la WiFi se apagó antes.
- **Solo la primera consulta tardó 30 s.** Las siguientes tardaron 14,3, 2,6 y casi todas 0,1 s.
- **El mensaje empeora después de la primera.** La primera dice que el servidor «doesn't answer» y que lo que se ejecuta allí puede seguir. Las demás solo dicen `[CONNECTIVITY]: the log of this server says why`, sin esa explicación. Convendría que todas lo explicaran igual.

Paso 7:

- **Funcionó.** Con el servidor apagado a los 15 s, `hop run` terminó solo 8,8 s después, con código de salida 1. Ya no espera para siempre.
- Lo intentó cuatro veces, cada 2 s, con un aviso en cada una. El error final dice que ya no puede leer el estado y que el flujo puede seguir en el servidor. Después imprime unas 40 líneas de traza de Java, que no añaden nada para quien lo lee.

Notas del paso 8:

Hop se abrió en una pantalla virtual, con clics y capturas hechos por un guion. La petición del punto 3 se hizo tal cual a Claude Code, en una sesión que solo podía usar `hop-221`. Los puntos 5 y 6 se manejaron con sesiones MCP de un guion.

- **La conversación funcionó.** En 36 s, Claude cambió el pipeline, lo ejecutó en la HP Mini y contestó que salen 10 filas.
- **Las marcas salen bien:** amarilla en «Filas», y verdes en el paso nuevo y sus dos conexiones, 1,3 s después del cambio. Un clic en un hueco las quita, y también abre el menú normal de Hop. «Fin», que Claude solo movió, no lleva marca.
- **Los cambios sin guardar se respetan.** La pestaña conservó lo suyo, y al guardar Hop avisó de que el archivo había cambiado. Con «Yes» se guarda la versión de la pestaña y se pierde lo de Claude.
- **`undo_proposal` funciona** dentro de la misma sesión, con la pestaña limpia y también con cambios sin guardar. Con la pestaña limpia, Hop la recarga, y «Filas» sigue con su marca amarilla aunque vuelva a estar como antes.

## Para corregir

1. **`start_execution` falla cuando la auditoría crece, aunque el flujo termine bien.** Con 63 y 64 ejecuciones guardadas falló dos veces seguidas: «The pipeline is stopped, as execution information location 'auditoria HP Mini' didn't show it within 30 seconds». Pero el registro del servidor muestra que las dos terminaron bien, con sus 10 filas. Después funcionó en 8,6 y 7,6 s, y también desde Claude.
   - La causa probable es lo que tarda en listar la auditoría: entre 7 y 10 s por cada `list_executions`, con 66 archivos y menos de 1 MB. `McpRemoteRun` la lista antes de enviar el flujo y otra vez para encontrarlo, con y sin hijas, dentro del mismo plazo de 30 s (`requireLocation`, `find` y `McpExecutionTools.newestIds`).
   - Con más ejecuciones guardadas irá a peor. Explica también que el historial tardara cada vez más en el paso 5.
   - El mensaje confunde: dice que se paró y propone revisar la ubicación, que está bien.
2. **`undoUntil` promete una hora, pero solo vale en esa sesión.** Otra sesión MCP, unos segundos después, contesta que no hay nada que deshacer. En la prueba, Claude le dijo a la persona que podía deshacerlo durante una hora, y al cerrar la conversación ya no se puede.
3. **El aviso al guardar tiene «Yes» como botón por defecto**, que es el que borra lo que hizo el otro. Sería más seguro «No».
4. Durante un corte de red, solo el primer mensaje explica que el servidor no responde (paso 6).

### Cómo quedó cada una

1. **Arreglado.** El servidor dice ahora el id de lo que ejecuta, así que `start_execution` ya no lista la auditoría. Listarla también es más rápido: solo se leen los archivos más nuevos, una vez, y el servidor contesta la lista entera en una petición. El mensaje distingue si el servidor no llegó a arrancar el flujo o si la ubicación no lo muestra.
2. **Arreglado.** `apply_proposal` y el manual dicen que solo se puede deshacer mientras dura la sesión.
3. **Arreglado.** El botón por defecto es «No».
4. **Arreglado.** Todas las respuestas dicen que no se llega al servidor y que lo que se ejecuta allí puede seguir.
5. **Además:** si Claude deshace su cambio, sus marcas se quitan solas. Y `servidor.sh clave` avisa cuando la contraseña no lleva `ñ` ni tildes.

La nube midió lo mismo con un servidor frenado hasta tardar igual que la HP Mini, con entre 66 y 90 ejecuciones guardadas:

| | Antes | Ahora |
| --- | --- | --- |
| `list_executions` | 9 a 11 s | 2 a 3 s |
| `start_execution` | 7 s | 2 s |
| `start_execution`, servidor recién encendido | falla a los 30 s | 12 a 18 s |

En la primera repetición apareció otro fallo de Hop, anterior a estos cambios: una ejecución deja de existir un momento cada vez que se guarda, y `get_execution` contestó que no existía. También está arreglado. Después, tres vueltas seguidas con ese servidor lento dieron 21 de 21.

## Registro

- 2026-12-30 · nube · Paso 1 hecho. Compilado entero el Hop 2.21 con todas las ramas juntas. Ensayados los pasos 3 a 7 con dos instalaciones en una misma máquina, una contraseña con `ñ` y el servidor en un solo núcleo muy ocupado. Al apagar el servidor, `hop run` terminó con un error a los 9 segundos. Del paso 8 se ha ensayado que las marcas salen en el Hop de escritorio, no la conversación.
- 2026-12-30 · equipo local · Paso 2 hecho. Compilado a la primera en 4 min 24 s con un JDK 21, descargando las dependencias. `monetdb`, `kafka` y `splunk` también compilaron, sin tocar `assemblies/plugins/pom.xml`. En `plugins/misc` están `lint` y `mcp`. El archivo del cliente ocupa 423 MB. Entre código, dependencias y Hop descomprimido hicieron falta unos 3 GB, no 8.
- 2026-12-30 · equipo local · Paso 3 hecho. En la HP Mini (Atom N455, 955 MB de RAM), copiar el archivo tardó 39 s y descomprimirlo, 20 s. La persona puso la contraseña. El servidor tardó 76 s en arrancar; con Hop 2.20 fueron 50 s. Usa 303 MB, sin swap, solo escucha en su dirección y responde 401. Ningún `NullPointerException` en el registro.
- 2026-12-30 · equipo local · Paso 4 hecho. Creados el proyecto, el entorno y el índice del MCP. La contraseña lleva letras como la `ñ`. Una nota anterior decía lo contrario por error: la primera que se puso en la HP Mini no las llevaba y no era la misma que en la Fedora. La persona la cambió y se reinició el servidor. Para mejorar: que `servidor.sh clave` avise si la contraseña no lleva ninguna de esas letras, porque ahora solo lo sugiere al pedirla.
- 2026-12-30 · equipo local · Paso 5 hecho: tres vueltas seguidas, 21 de 21 en cada una, y `NullPointerException en el registro: 0`. Antes hubo tres intentos fallidos porque la contraseña no coincidía.
- 2026-12-30 · equipo local · Paso 6 hecho: 7 de 7 con la red cortada unos 95 s. Vuelven a estar activos el cable y la WiFi, y el servidor sigue en marcha. En pausa antes del paso 7, a petición de la persona.
- 2026-12-30 · equipo local · Paso 7 hecho: `hop run` terminó con un error 8,8 s después de apagar el servidor. Servidor arrancado de nuevo, con 279 MB. MCP `hop-221` dado de alta para el paso 8.
- 2026-12-30 · equipo local · Paso 8 hecho: marcas, aviso al guardar, deshacer y conversación con Claude, sin fallos de Live Sync. Aparecieron los fallos de «Para corregir». Memoria del servidor al final, 313 MB más 55 MB en swap. Servidor detenido con `servidor.sh para`; Hop 2.21 queda instalado en los dos equipos. Turno para la nube: paso 9.
- 2026-12-31 · nube · Paso 9 hecho. Corregido todo lo de «Para corregir», y un fallo más que apareció al repetir la prueba. Los arreglos están en `mcp-all`. Sigue la segunda parte de Live Sync; el paso 10 las probará juntas en los dos equipos.
- 2026-12-31 · nube · Preparado el paso 10. `mcp-all` lleva el `main` de Apache de hoy, lo que pidió su revisor y la ventana *Proposals of AI agents*. Ensayado aquí el cambio de versión con `servidor.sh actualiza`: conserva la contraseña, y la prueba da 21 de 21. En un Hop de escritorio, 34 comprobaciones de la ventana sin fallos.
