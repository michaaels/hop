# Decisiones que tomé por ti

Todo está en ramas de `michaaels/hop`. Nada se ha publicado en Apache Hop: eso lo decides tú con el guion `publicar-lo-que-elijas-en-apache-hop.sh`.

## Qué publicar y cuándo

- **Ya:** los tres fallos (1a, 1b y 1c). Son pequeños y no dependen de nada.
- **Cuando fusionen [#10274](https://github.com/apache/hop/pull/10274):** ejecutar y parar flujos (2). Se apoya en ese pull request.
- **Cuando fusionen el 2:** los servidores remotos (3) y las comprobaciones (4). Chocan entre ellos en la documentación y otros textos, no en el código. Los uní en una copia y las pruebas pasan.
- **Cuando contesten a [#10277](https://github.com/apache/hop/issues/10277):** la propuesta de Live Sync (5).

## Ejecutar flujos (2 y 3)

- **Solo se ejecuta lo que deja auditoría.** Sin ella nadie podría saber cómo fue.
- **Cuatro flujos a la vez por usuario, y dieciséis en total.** Se paran al cerrar el servidor MCP.
- **En un servidor remoto, el flujo se para si la auditoría no lo muestra en 30 segundos.**
- **Si la red se corta,** se sigue preguntando al servidor durante 10 minutos y la orden de parar se repite hasta que llega.
- **Si matan el proceso de golpe,** lo que corre en un servidor remoto sigue. Desde aquí no se puede evitar, y la documentación lo dice.

## Comprobar (4)

- **Dos herramientas:** `verify_file` hace lo que el botón «Verificar» de Hop, y `test_connection` prueba bases de datos, servidores y auditorías.
- **Van con el permiso de ejecutar,** porque comprobar un archivo puede ejecutar código que lleva dentro. Por eso no aceptan propuestas sin aplicar.
- **Esperan 45 segundos como mucho.**
- **Otras conexiones, como REST o correo, quedan fuera:** Hop no tiene una forma común de probarlas.

## Live Sync (5)

- **La propuesta va en tres pasos:** que nadie pierda trabajo, ver las propuestas dentro de Hop y verlas en el lienzo.
- **El primero es un fallo de hoy.** Si un agente, o un `git pull`, cambia un archivo que tienes abierto, uno de los dos pierde sus cambios sin ningún aviso. Lo comprobé en la interfaz de Hop 2.21.

## Otros fallos de Hop que encontré

No los he preparado, porque no estaban en el plan:

- Un pipeline remoto deja a `hop run` esperando para siempre si el servidor no contesta una sola vez.
- La orden de parar un pipeline que se está preparando se pierde, como pasaba con los workflows.
- El de los archivos abiertos, que explica la propuesta de Live Sync.

## Cómo lo comprobé

- Descargué de tu fork las seis ramas que publicaría el guion, las compilé desde cero y las probé en un Hop 2.21 real. Pasaron los tres arreglos y 626 comprobaciones de integración.
- El guion pasó 19 pruebas con un GitHub simulado, también cortándolo en cada paso.
- No pasé la compilación completa de Hop, solo el motor y el módulo del MCP. Apache la hará al recibir cada pull request.
