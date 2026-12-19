# E3 · Reproductor de vídeo

**Autor:** Alfonso Bercedo Núñez

Lista con un vídeo local subtitulado y otro en red con Media3 ExoPlayer. Logcat: `tag:E3`.

## Niveles completados

- [x] Nivel 1
- [x] Nivel 2
- [x] Reto

## Captura

![Captura de la app](captura.png)

## Respuestas

**Secuencia de estados vista en Logcat**

```
PENDIENTE: pegar aquí la traza real de Logcat
```

- **Cargando…** (`BUFFERING`): tras `prepare()`, mientras reúne datos suficientes.
- **Listo** (`READY`): ya puede reproducir.
- **Terminado** (`ENDED`): ha acabado el último vídeo de la lista.
- **Sin preparar** (`IDLE`): estado inicial y también al que vuelve tras un error; por eso Reintentar llama a `prepare()`.
