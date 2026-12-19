package es.prometeo.pmdm.ud3.e3;

import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.Arrays;
import java.util.Collections;

import es.prometeo.pmdm.ud3.e3.databinding.ActivityMainBinding;

/**
 * E3 · Reproductor de vídeo con Media3 ExoPlayer.
 * Lista con un vídeo local (con subtítulos) y otro en red, estado en español,
 * mensaje de error con Reintentar y posición conservada al girar la pantalla.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E3";
    private static final String URL_RED = "https://storage.googleapis.com/exoplayer-test-media-0/BigBuckBunny_320x180.mp4";
    private static final String CLAVE_INDICE = "indice";
    private static final String CLAVE_POSICION = "posicion";
    private static final String CLAVE_REPRODUCIR = "reproducir";

    private ActivityMainBinding binding;
    private ExoPlayer player;

    // Lo que hay que recordar para continuar donde se quedó
    private int indice = 0;
    private long posicion = 0L;
    private boolean reproducir = true;

    private final Player.Listener escucha = new Player.Listener() {
        @Override
        public void onPlaybackStateChanged(int playbackState) {
            Log.d(TAG, "Estado › " + nombreEstado(playbackState));
            mostrarEstado();
        }

        @Override
        public void onPlayerError(@NonNull PlaybackException error) {
            Log.e(TAG, "Error › " + error.getErrorCodeName(), error);
            mostrarEstado();
        }

        @Override
        public void onMediaItemTransition(@Nullable MediaItem mediaItem, int reason) {
            mostrarTitulo(mediaItem);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (savedInstanceState != null) {          // se ha girado la pantalla
            indice = savedInstanceState.getInt(CLAVE_INDICE);
            posicion = savedInstanceState.getLong(CLAVE_POSICION);
            reproducir = savedInstanceState.getBoolean(CLAVE_REPRODUCIR);
        }

        binding.btnAnterior.setOnClickListener(v -> {
            player.seekToPreviousMediaItem();
            prepararSiHaceFalta();
        });
        binding.btnSiguiente.setOnClickListener(v -> {
            player.seekToNextMediaItem();
            prepararSiHaceFalta();
        });
        binding.btnReintentar.setOnClickListener(v -> {
            Log.d(TAG, "Reintentar");
            prepararSiHaceFalta();
            player.play();
        });
    }

    // ---- Ciclo de vida: crear en onStart, liberar en onStop ----

    @Override
    protected void onStart() {
        super.onStart();
        player = new ExoPlayer.Builder(this).build();
        binding.playerView.setPlayer(player);
        player.addListener(escucha);
        player.setMediaItems(Arrays.asList(videoLocal(), videoRed()), indice, posicion);
        player.setPlayWhenReady(reproducir);
        player.prepare();                          // IDLE › BUFFERING › READY
    }

    @Override
    protected void onStop() {
        super.onStop();
        recordarPosicion();
        player.removeListener(escucha);
        binding.playerView.setPlayer(null);
        player.release();
        player = null;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Antes de Android 9 este método llega antes que onStop(), con el reproductor aún vivo
        recordarPosicion();
        outState.putInt(CLAVE_INDICE, indice);
        outState.putLong(CLAVE_POSICION, posicion);
        outState.putBoolean(CLAVE_REPRODUCIR, reproducir);
    }

    private void recordarPosicion() {
        if (player == null) return;
        indice = player.getCurrentMediaItemIndex();
        posicion = player.getCurrentPosition();
        reproducir = player.getPlayWhenReady();
    }

    // ---- Contenido ----

    private Uri uriRecurso(int resId) {
        return Uri.parse("android.resource://" + getPackageName() + "/" + resId);
    }

    private MediaItem videoLocal() {
        MediaItem.SubtitleConfiguration subtitulos =
                new MediaItem.SubtitleConfiguration.Builder(uriRecurso(R.raw.subtitulos))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage("es")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)   // activos sin tocar nada
                        .build();
        return new MediaItem.Builder()
                .setUri(uriRecurso(R.raw.video_prueba))
                .setSubtitleConfigurations(Collections.singletonList(subtitulos))
                .setMediaMetadata(new MediaMetadata.Builder().setTitle(getString(R.string.titulo_local)).build())
                .build();
    }

    private MediaItem videoRed() {
        return new MediaItem.Builder()
                .setUri(URL_RED)
                .setMediaMetadata(new MediaMetadata.Builder().setTitle(getString(R.string.titulo_red)).build())
                .build();
    }

    /** Tras un error el reproductor vuelve a IDLE: hay que llamar otra vez a prepare(). */
    private void prepararSiHaceFalta() {
        if (player.getPlaybackState() == Player.STATE_IDLE) player.prepare();
    }

    // ---- Textos ----

    private void mostrarTitulo(@Nullable MediaItem item) {
        binding.txtTitulo.setText(item != null ? item.mediaMetadata.title : "");
        binding.btnAnterior.setEnabled(player.hasPreviousMediaItem());
        binding.btnSiguiente.setEnabled(player.hasNextMediaItem());
    }

    /** Si hay un error se muestra el error, porque el paso a IDLE llegaría a taparlo. */
    private void mostrarEstado() {
        PlaybackException error = player.getPlayerError();
        if (error != null) {
            binding.txtEstado.setText(getString(R.string.error, mensajeError(error)));
            binding.btnReintentar.setVisibility(View.VISIBLE);
        } else {
            binding.txtEstado.setText(getString(R.string.estado, nombreEstado(player.getPlaybackState())));
            binding.btnReintentar.setVisibility(View.GONE);
        }
    }

    private String nombreEstado(int estado) {
        switch (estado) {
            case Player.STATE_BUFFERING: return getString(R.string.cargando);
            case Player.STATE_READY: return getString(R.string.listo);
            case Player.STATE_ENDED: return getString(R.string.terminado);
            default: return getString(R.string.sin_preparar);   // STATE_IDLE
        }
    }

    private String mensajeError(PlaybackException error) {
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
                return getString(R.string.error_red);
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
                return getString(R.string.error_servidor);
            case PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND:
                return getString(R.string.error_no_encontrado);
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return getString(R.string.error_formato);
            default:
                return getString(R.string.error_otro, error.getErrorCodeName());
        }
    }
}
