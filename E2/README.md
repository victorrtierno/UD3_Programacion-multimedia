# E2 · Lista de reproducción

**Autor:** Alfonso Bercedo Núñez

Lista circular con `MediaPlayer`, barra de progreso y una pista dañada que se salta con un aviso. Logcat: `tag:E2`.

## Niveles completados

- [x] Nivel 1
- [x] Nivel 2
- [x] Reto

## Captura

![Captura de la app](Captura%20de%20pantalla%202026-12-18%20122137.png)

## Respuestas

**¿Qué pasa si `onError` devuelve `false`?**

Significa que el error no se ha gestionado, y Android llama a `onCompletion` como si la pista hubiera terminado. En una lista con paso automático, un archivo dañado se confundiría con una pista que ha acabado bien. Con `true` indicamos que ya nos hemos ocupado: aquí se muestra el aviso y se pasa a la siguiente desde el propio `onError`.
