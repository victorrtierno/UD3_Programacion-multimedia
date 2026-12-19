package es.prometeo.pmdm.ud3.e2;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import es.prometeo.pmdm.ud3.e2.databinding.ActivityMainBinding;

/**
 * E2 · Lista de reproducción circular con MediaPlayer.
 * Al terminar una pista empieza la siguiente y, si una está dañada, avisa y la salta.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E2";
    private static final String CLAVE_INDICE = "indice";
    private static final String CLAVE_POSICION = "posicion";
    private static final String CLAVE_SONANDO = "sonando";

    private enum Estado { INACTIVO, PREPARANDO, PREPARADO, REPRODUCIENDO, PAUSADO, ERROR }

    private final List<Pista> lista = Arrays.asList(
            new Pista("Pista 1", R.raw.pista1),
            new Pista("Pista 2", R.raw.pista2),
            new Pista("Pista rota", R.raw.pista_rota),
            new Pista("Pista 3", R.raw.pista3));

    private ActivityMainBinding binding;
    private MediaPlayer player;
    private ObjectAnimator giro;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Estado estado = Estado.INACTIVO;
    private int indice = 0;
    private int posicionInicial = 0;          // milisegundo en el que empezar al preparar
    private boolean sonarAlPreparar = false;  // ¿hay que arrancar en cuanto esté lista?
    private boolean sonabaAlParar = false;    // ¿sonaba al llegar a onStop()?
    private int fallosSeguidos = 0;           // evita un bucle sin fin si todas fallan

    // Cada 200 ms se lee la posición y se mueve la barra
    private final Runnable actualizador = new Runnable() {
        @Override
        public void run() {
            if (estado == Estado.REPRODUCIENDO) mostrarPosicion(player.getCurrentPosition());
            handler.postDelayed(this, 200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        giro = ObjectAnimator.ofFloat(binding.imgDisco, View.ROTATION, 0f, 360f);
        giro.setDuration(4000);
        giro.setRepeatCount(ValueAnimator.INFINITE);
        giro.setInterpolator(new LinearInterpolator());

        binding.btnPlayPausa.setOnClickListener(v -> alternar());
        // Al cambiar de pista se sigue sonando solo si ya estaba sonando
        binding.btnAnterior.setOnClickListener(v -> cambiarPista(-1));
        binding.btnSiguiente.setOnClickListener(v -> cambiarPista(1));

        binding.seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                // Solo si la mueve la persona; si no, el propio actualizador provocaría saltos
                if (fromUser && sePuedeControlar()) {
                    player.seekTo(progress);
                    mostrarPosicion(progress);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        });

        // Tras girar la pantalla se recuperan pista, posición y si estaba sonando
        boolean sonar = false;
        if (savedInstanceState != null) {
            indice = savedInstanceState.getInt(CLAVE_INDICE);
            posicionInicial = savedInstanceState.getInt(CLAVE_POSICION);
            sonar = savedInstanceState.getBoolean(CLAVE_SONANDO);
        }
        preparar(sonar);
    }

    // ---- Lista ----

    private void cambiarPista(int salto) {
        boolean sonar = estaSonando();
        fallosSeguidos = 0;
        irA(indice + salto, sonar);
    }

    /** Lista circular: se suma size() porque en Java (-1 % 4) es -1. */
    private void irA(int nuevoIndice, boolean sonar) {
        indice = (nuevoIndice + lista.size()) % lista.size();
        posicionInicial = 0;
        preparar(sonar);
    }

    /** La pista actual no se puede reproducir: avisar y pasar a la siguiente. */
    private void saltarPistaDanada() {
        boolean sonar = sonarAlPreparar || estado == Estado.REPRODUCIENDO;
        setEstado(Estado.ERROR);
        fallosSeguidos++;
        if (fallosSeguidos >= lista.size()) {
            giro.pause();
            Toast.makeText(this, R.string.ninguna, Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, getString(R.string.pista_saltada, lista.get(indice).titulo), Toast.LENGTH_LONG).show();
        irA(indice + 1, sonar);
    }

    // ---- Reproductor ----

    private void preparar(boolean sonar) {
        liberar();
        sonarAlPreparar = sonar;
        Pista pista = lista.get(indice);
        binding.txtPista.setText(getString(R.string.num_titulo, indice + 1, lista.size(), pista.titulo));
        Log.d(TAG, "Pista › " + pista.titulo);

        player = new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        player.setOnPreparedListener(mp -> {
            setEstado(Estado.PREPARADO);
            fallosSeguidos = 0;
            binding.seek.setMax(mp.getDuration());
            mp.seekTo(posicionInicial);
            mostrarPosicion(posicionInicial);
            if (sonarAlPreparar) reproducir();
        });
        player.setOnCompletionListener(mp -> {
            Log.d(TAG, "Pista terminada");
            irA(indice + 1, true);
        });
        player.setOnErrorListener((mp, what, extra) -> {
            Log.e(TAG, "Error del reproductor: what=" + what + " extra=" + extra);
            saltarPistaDanada();
            return true;   // error gestionado: Android ya no llama a onCompletion
        });
        try {
            player.setDataSource(this, Uri.parse("android.resource://" + getPackageName() + "/" + pista.resId));
            setEstado(Estado.PREPARANDO);
            player.prepareAsync();
        } catch (IOException e) {
            Log.e(TAG, "No se pudo abrir la pista", e);
            saltarPistaDanada();
        }
    }

    private void alternar() {
        if (estado == Estado.REPRODUCIENDO) {
            pausar();
        } else if (sePuedeControlar()) {
            reproducir();
        } else {
            Toast.makeText(this, getString(R.string.no_disponible, estado.name()), Toast.LENGTH_SHORT).show();
        }
    }

    private void reproducir() {
        player.start();
        setEstado(Estado.REPRODUCIENDO);
        binding.btnPlayPausa.setText(R.string.pausa);
        if (giro.isStarted()) giro.resume(); else giro.start();
    }

    private void pausar() {
        player.pause();
        setEstado(Estado.PAUSADO);
        binding.btnPlayPausa.setText(R.string.play);
        giro.pause();
    }

    private void liberar() {
        if (player != null) {
            player.release();
            player = null;
        }
        giro.cancel();
        binding.imgDisco.setRotation(0f);
        binding.btnPlayPausa.setText(R.string.play);
        setEstado(Estado.INACTIVO);
    }

    /** Estados en los que se puede llamar a start(), seekTo() o getCurrentPosition(). */
    private boolean sePuedeControlar() {
        return estado == Estado.PREPARADO || estado == Estado.REPRODUCIENDO || estado == Estado.PAUSADO;
    }

    /** Está sonando, o va a sonar en cuanto termine de prepararse. */
    private boolean estaSonando() {
        return estado == Estado.REPRODUCIENDO || (estado == Estado.PREPARANDO && sonarAlPreparar);
    }

    // ---- Textos ----

    private void setEstado(Estado nuevo) {
        estado = nuevo;
        binding.txtEstado.setText(getString(R.string.estado, nuevo.name()));
        Log.d(TAG, "Estado › " + nuevo);
    }

    private void mostrarPosicion(int ms) {
        binding.seek.setProgress(ms);
        binding.txtTiempo.setText(mmss(ms) + " / " + mmss(binding.seek.getMax()));
    }

    private static String mmss(int ms) {
        return String.format(Locale.getDefault(), "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    // ---- Ciclo de vida ----

    @Override
    protected void onStart() {
        super.onStart();
        sonabaAlParar = false;
        handler.post(actualizador);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(actualizador);
        sonabaAlParar = estaSonando();
        sonarAlPreparar = false;              // que no arranque sola en segundo plano
        if (estado == Estado.REPRODUCIENDO) pausar();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(CLAVE_INDICE, indice);
        outState.putInt(CLAVE_POSICION, sePuedeControlar() ? player.getCurrentPosition() : posicionInicial);
        // Solo sigue sonando si se ha girado la pantalla, no si se salió de la app
        outState.putBoolean(CLAVE_SONANDO, isChangingConfigurations() && (sonabaAlParar || estaSonando()));
    }

    @Override
    protected void onDestroy() {
        liberar();
        super.onDestroy();
    }
}
