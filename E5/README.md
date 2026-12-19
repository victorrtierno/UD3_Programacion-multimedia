# E5 · Editor de fotos

**Autor:** Alfonso Bercedo Núñez

Carga reducida, gris, brillo, contraste, rotación, comparación de formatos y guardado en la galería. Logcat: `tag:E5`.

## Niveles completados

- [x] Nivel 1
- [x] Nivel 2
- [x] Reto

## Captura

![Captura de la app](captura.png)

## Respuestas

**Tabla de tamaños**

PENDIENTE: pulsar Comparar y copiar los valores.

| Formato | Calidad | KB | ms |
|---|---|---|---|
| JPEG | 80 | | |
| PNG | no se aplica | | |
| WebP | 80 | | |

**¿Qué formato usarías para una galería de fotos y cuál para un icono con transparencia? ¿Por qué?**

Para una galería, **WebP con pérdida**: las fotos tienen muchos detalles y colores, y a una calidad parecida suele ocupar menos que JPEG. JPEG sería la alternativa si las fotos tienen que abrirse en programas antiguos.

Para un icono con transparencia, **PNG**: conserva el canal alfa, no tiene pérdida (los bordes quedan limpios) y, al haber pocos colores, ocupa poco. JPEG no sirve porque no admite transparencia.
