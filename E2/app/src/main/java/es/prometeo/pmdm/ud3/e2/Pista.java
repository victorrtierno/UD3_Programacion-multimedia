package es.prometeo.pmdm.ud3.e2;

/** Una pista de la lista: el título que se muestra y su recurso en res/raw. */
public class Pista {

    public final String titulo;
    public final int resId;

    public Pista(String titulo, int resId) {
        this.titulo = titulo;
        this.resId = resId;
    }
}
