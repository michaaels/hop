# Antes de publicar o de responder

Salió de repasar todo lo que pidió el revisor hasta el 31 de diciembre de 2026: 41 observaciones en 20 de los 25 pull requests. Los otros cinco se aprobaron sin ninguna. Se repiten tres errores.

## Los tres errores que se repiten

1. **Probar el caso que se encontró y no sus vecinos**: 34 de las 41. El revisor repite la prueba cambiando una sola cosa, y ahí falla.
2. **Prometer de más en un texto, o dejar otro sin actualizar**: 5 de las 41. Por ejemplo, «una búsqueda no puede dar con un secreto», o THREAT_MODEL.md sin el permiso nuevo.
3. **Arreglar algo en una rama y no llevarlo a las demás.** Así llegaron dos de las 34: la auditoría que no se puede abrir ya se comprobaba en la rama del Hop Server, y la clave entre comillas ya se tapaba en el #10276.

Las otras dos: una línea sin el formato de Hop, y una prueba de integración que no llegaba a comprobar la herramienta.

## Qué se comprueba en cada entrega

| Vecino | Ejemplo de lo que se escapó |
|---|---|
| Listas y valores dentro de otros | Un secreto en una lista; un valor vacío dentro de otro |
| Otro proyecto, su padre u otro archivo del entorno | `set_variables` escribía en el proyecto equivocado |
| Un Hop con todos los plugins, y uno sin el plugin que hace falta | Una configuración de Beam «no existía» |
| Windows, una carpeta de red, enlaces, UTF-16, nombres con ñ, % o [ | Guardar en una carpeta de red fallaba |
| Textos muy largos y miles de archivos | Un SQL largo rompía la lectura |
| Parar o fallar antes de empezar, a medias y dos a la vez | La auditoría que no se puede abrir, o que se abre y no deja escribir |
| Un valor vacío, que no es lo mismo que uno que falta | Un parámetro no se podía vaciar |
| Lo que antes funcionaba | Dos formas de entrar en Hop Server dejaron de valer |
| El efecto final, no solo que se guarde | La caducidad se guardaba y no se aplicaba |
| Un secreto escrito de otra forma | `password = "..."` en un script |

Y al terminar:

- Buscar en las demás ramas si ya está resuelto, y llevar el arreglo a todas.
- Buscar cada texto que habla de lo que cambia: los manuales, `THREAT_MODEL.md`, `SECURITY.md` y la descripción de la herramienta.
- Formato, Checkstyle, todas las pruebas del módulo y las tres de integración en un Hop con todos los plugins.
- Que la prueba nueva falle sin el arreglo.

## Lo que encontró esta lista el 31 de diciembre

Antes de que lo viera el revisor:

| Dónde | Qué pasaba |
|---|---|
| [#10350](https://github.com/apache/hop/pull/10350) | Con la auditoría en un servidor caído, el flujo se lanzaba y nadie sabía cómo acababa |
| [#10350](https://github.com/apache/hop/pull/10350) | Con Elasticsearch, que tarda un segundo en mostrar lo guardado, se habría parado un flujo sano |
| [#10354](https://github.com/apache/hop/pull/10354) | Un agente podía escribir los asteriscos encima de la clave |
| Entrega 4 | Con el plugin Lint, la segunda verificación se quedaba colgada |
| Entrega 4 | La clave por defecto de un parámetro salía en los avisos |
| Entrega 14 | De un paso con varias copias, Hop solo guardaba las filas de la última |
| Entrega 13 | El texto decía al revés qué variable gana |
