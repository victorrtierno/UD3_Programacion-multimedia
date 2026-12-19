# E1 · Botonera de sonidos

**Autor:** Alfonso Bercedo Núñez

Tres efectos con un único `SoundPool` y música de fondo en bucle con `MediaPlayer`. Logcat: `tag:E1`.

## Niveles completados

- [x] Nivel 1
- [x] Nivel 2
- [x] Reto

## Captura

<img src="img.png" alt="Captura de la app" width="821" />

## Respuestas

**¿Qué hace `setMaxStreams()`?**

Fija cuántos sonidos puede reproducir a la vez el `SoundPool`. En esta app son 5, así que al pulsar muy seguido los efectos se solapan. Si se lanza uno más, no se espera: se corta el de menor prioridad y, si todos tienen la misma, el más antiguo. Un número mayor permite más solapamiento, pero gasta más CPU.
