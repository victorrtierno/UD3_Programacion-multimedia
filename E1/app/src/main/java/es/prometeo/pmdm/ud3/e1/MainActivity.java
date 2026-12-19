package es.prometeo.pmdm.ud3.e1;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Bundle;
import android.util.Log;
import android.widget.SeekBar;

import androidx.appcompat.app.AppCompatActivity;

import es.prometeo.pmdm.ud3.e1.databinding.ActivityMainBinding;

/**
 * E1 · Botonera de sonidos.
 * Tres efectos con un único SoundPool y música de fondo en bucle con MediaPlayer.
 * Los recursos de audio se crean en onStart() y se liberan en onStop().
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E1";

    private ActivityMainBinding binding;

    private SoundPool soundPool;
    private int idBeep, idBoing, idTambor;
    private int efectosListos;

    private MediaPlayer musica;
    private int posicionMusica = 0;   // para seguir por donde iba al volver a la app

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnBeep.setOnClickListener(v -> sonarEfecto(idBeep));
        binding.btnBoing.setOnClickListener(v -> sonarEfecto(idBoing));
        binding.btnTambor.setOnClickListener(v -> sonarEfecto(idTambor));
        binding.btnMusica.setOnClickListener(v -> alternarMusica());

        // Las dos barras comparten escuchador: al mover cualquiera se refrescan textos y volumen
        SeekBar.OnSeekBarChangeListener escucha = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                mostrarAjustes();
                aplicarVolumen();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        };
        binding.seekVelocidad.setOnSeekBarChangeListener(escucha);
        binding.seekVolumen.setOnSeekBarChangeListener(escucha);
        binding.swSilencio.setOnCheckedChangeListener((boton, activado) -> {
            Log.d(TAG, "Silencio: " + activado);
            aplicarVolumen();
        });
        mostrarAjustes();
    }

    // ---- Ciclo de vida: crear en onStart, liberar en onStop ----

    @Override
    protected void onStart() {
        super.onStart();
        Log.d(TAG, "onStart › se crea el SoundPool");
        crearSoundPool();
    }

    @Override
    protected void onStop() {
        super.onStop();
        soundPool.release();
        soundPool = null;
        if (musica != null) {
            posicionMusica = musica.getCurrentPosition();
            musica.release();
            musica = null;
            mostrarMusica(getString(R.string.play), "en pausa");
        }
        Log.d(TAG, "onStop › SoundPool y MediaPlayer liberados");
    }

    // ---- Efectos ----

    private void crearSoundPool() {
        AudioAttributes atributos = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        soundPool = new SoundPool.Builder()
                .setMaxStreams(5)          // hasta 5 efectos sonando a la vez
                .setAudioAttributes(atributos)
                .build();

        efectosListos = 0;
        binding.txtEfectos.setText(R.string.efectos_cargando);
        // load() es asíncrono: este aviso llega cuando cada efecto ya se puede usar
        soundPool.setOnLoadCompleteListener((pool, id, status) -> {
            Log.d(TAG, "Efecto " + id + " cargado (status=" + status + ")");
            if (status == 0) efectosListos++;
            binding.txtEfectos.setText(getString(R.string.efectos_listos, efectosListos));
        });
        idBeep = soundPool.load(this, R.raw.efecto_beep, 1);
        idBoing = soundPool.load(this, R.raw.efecto_boing, 1);
        idTambor = soundPool.load(this, R.raw.efecto_tambor, 1);
    }

    private void sonarEfecto(int id) {
        if (soundPool == null || binding.swSilencio.isChecked()) return;
        // play(id, volumenIzq, volumenDer, prioridad, repeticiones, velocidad)
        soundPool.play(id, 1f, 1f, 1, 0, velocidad());
    }

    /** La barra va de 0 a 30 y cada paso son 0,05: de 0,5x a 2,0x. */
    private float velocidad() {
        return 0.5f + binding.seekVelocidad.getProgress() * 0.05f;
    }

    // ---- Música ----

    private void alternarMusica() {
        if (musica != null && musica.isPlaying()) {
            musica.pause();
            mostrarMusica(getString(R.string.play), "en pausa");
            return;
        }
        if (musica == null) {
            musica = MediaPlayer.create(this, R.raw.pista2);   // ya viene preparado
            if (musica == null) {                              // create() devuelve null si falla
                Log.e(TAG, "No se pudo abrir pista2");
                mostrarMusica(getString(R.string.play), "no disponible");
                return;
            }
            musica.setLooping(true);
            musica.seekTo(posicionMusica);
        }
        aplicarVolumen();
        musica.start();
        mostrarMusica(getString(R.string.pausa), "sonando en bucle");
    }

    /** Pasa de 0-100 (barra) a 0-1 (MediaPlayer). Con Silencio el volumen es siempre 0. */
    private void aplicarVolumen() {
        if (musica == null) return;
        float vol = binding.swSilencio.isChecked() ? 0f : binding.seekVolumen.getProgress() / 100f;
        musica.setVolume(vol, vol);
    }

    // ---- Textos ----

    private void mostrarAjustes() {
        binding.txtVelocidad.setText(getString(R.string.velocidad, velocidad()));
        binding.txtVolumen.setText(getString(R.string.volumen, binding.seekVolumen.getProgress()));
    }

    private void mostrarMusica(String textoBoton, String estado) {
        binding.btnMusica.setText(textoBoton);
        binding.txtMusica.setText(getString(R.string.musica_estado, estado));
        Log.d(TAG, "Música › " + estado);
    }
}
