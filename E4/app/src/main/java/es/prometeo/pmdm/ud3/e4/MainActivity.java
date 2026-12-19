package es.prometeo.pmdm.ud3.e4;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import es.prometeo.pmdm.ud3.e4.databinding.ActivityMainBinding;

/**
 * E4 · Grabadora de notas de voz.
 * Pide el permiso del micrófono al pulsar Grabar, graba en .m4a (MPEG_4 + AAC)
 * con MediaRecorder y reproduce la última nota con MediaPlayer.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E4";

    private ActivityMainBinding binding;
    private MediaRecorder grabador;       // null cuando no se está grabando
    private MediaPlayer reproductor;      // null cuando no se está escuchando
    private File archivo;                 // nota que se está grabando
    private File ultimaNota;              // última nota guardada
    private long inicio;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // El resultado de pedir el permiso llega aquí
    private final ActivityResultLauncher<String> pedirPermiso =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), concedido -> {
                Log.d(TAG, "Permiso del micrófono concedido: " + concedido);
                if (concedido) grabar();
                else binding.txtEstado.setText(R.string.sin_permiso);
            });

    // Cada 100 ms: cronómetro y nivel del micrófono (de 0 a 32767)
    private final Runnable medidor = new Runnable() {
        @Override
        public void run() {
            mostrarTiempo(SystemClock.elapsedRealtime() - inicio);
            binding.barraNivel.setProgress(grabador.getMaxAmplitude());
            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnGrabar.setOnClickListener(v -> {
            if (grabador != null) parar(); else comprobarPermiso();
        });
        binding.btnEscuchar.setOnClickListener(v -> {
            if (reproductor != null) pararEscucha(); else escuchar();
        });

        ultimaNota = buscarUltimaNota();
        if (ultimaNota != null) mostrarNota();
        actualizarBotones();
    }

    // ---- Permiso ----

    private void comprobarPermiso() {
        String permiso = Manifest.permission.RECORD_AUDIO;
        if (ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED) {
            grabar();
        } else if (shouldShowRequestPermissionRationale(permiso)) {
            // Ya lo denegó una vez: primero se explica para qué hace falta
            new AlertDialog.Builder(this)
                    .setTitle(R.string.permiso_titulo)
                    .setMessage(R.string.permiso_explicacion)
                    .setPositiveButton(R.string.continuar, (d, boton) -> pedirPermiso.launch(permiso))
                    .setNegativeButton(R.string.ahora_no, (d, boton) -> binding.txtEstado.setText(R.string.sin_permiso))
                    .show();
        } else {
            pedirPermiso.launch(permiso);
        }
    }

    // ---- Grabar ----

    private void grabar() {
        pararEscucha();
        String fecha = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        // Carpeta propia de la app: no necesita permiso de almacenamiento
        archivo = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "nota_" + fecha + ".m4a");

        grabador = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new MediaRecorder(this) : new MediaRecorder();
        try {
            // El orden es obligatorio: fuente › contenedor › códec › archivo › prepare › start
            grabador.setAudioSource(MediaRecorder.AudioSource.MIC);
            grabador.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            grabador.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            grabador.setOutputFile(archivo.getAbsolutePath());
            grabador.prepare();
            grabador.start();
        } catch (IOException | RuntimeException e) {     // por ejemplo, micrófono ocupado
            Log.e(TAG, "No se pudo grabar", e);
            grabador.release();
            grabador = null;
            archivo.delete();
            binding.txtEstado.setText(R.string.error_grabar);
            return;
        }
        inicio = SystemClock.elapsedRealtime();
        handler.post(medidor);
        binding.txtEstado.setText(R.string.grabando);
        actualizarBotones();
        Log.d(TAG, "Grabando en " + archivo.getAbsolutePath());
    }

    private void parar() {
        handler.removeCallbacks(medidor);                // antes de stop(): usa el grabador
        boolean valida = SystemClock.elapsedRealtime() - inicio >= 1000;
        try {
            grabador.stop();
        } catch (RuntimeException e) {                   // no llegó a grabar nada útil
            Log.w(TAG, "stop() ha fallado: grabación demasiado corta", e);
            valida = false;
        }
        grabador.release();
        grabador = null;
        binding.barraNivel.setProgress(0);

        if (valida) {
            ultimaNota = archivo;
            mostrarNota();
            Log.d(TAG, "Nota guardada: " + archivo.getAbsolutePath() + " (" + archivo.length() / 1024 + " KB)");
        } else {
            archivo.delete();
            mostrarTiempo(0);
            binding.txtEstado.setText(R.string.muy_corta);
        }
        actualizarBotones();
    }

    // ---- Escuchar ----

    private void escuchar() {
        reproductor = new MediaPlayer();
        reproductor.setOnCompletionListener(mp -> pararEscucha());
        try {
            reproductor.setDataSource(ultimaNota.getAbsolutePath());
            reproductor.prepare();                       // archivo local y pequeño: no bloquea
            reproductor.start();
            binding.txtEstado.setText(getString(R.string.escuchando, ultimaNota.getName()));
            Log.d(TAG, "Escuchando " + ultimaNota.getName());
        } catch (IOException e) {
            Log.e(TAG, "No se pudo reproducir la nota", e);
            pararEscucha();
            binding.txtEstado.setText(R.string.error_escuchar);
        }
        actualizarBotones();
    }

    private void pararEscucha() {
        if (reproductor == null) return;
        reproductor.release();
        reproductor = null;
        mostrarNota();
        actualizarBotones();
    }

    // ---- Pantalla ----

    /** Como el nombre lleva la fecha, la última nota es la mayor por orden alfabético. */
    private File buscarUltimaNota() {
        File carpeta = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        File[] notas = carpeta != null ? carpeta.listFiles() : null;
        File ultima = null;
        if (notas != null) {
            for (File f : notas) {
                if (ultima == null || f.getName().compareTo(ultima.getName()) > 0) ultima = f;
            }
        }
        return ultima;
    }

    private void mostrarNota() {
        binding.txtEstado.setText(getString(R.string.nota_guardada, ultimaNota.getName(), ultimaNota.length() / 1024));
    }

    private void mostrarTiempo(long ms) {
        binding.txtCrono.setText(String.format(Locale.getDefault(), "%d:%02d", ms / 60000, ms / 1000 % 60));
    }

    private void actualizarBotones() {
        binding.btnGrabar.setText(grabador != null ? R.string.parar : R.string.grabar);
        binding.btnEscuchar.setEnabled(grabador == null && ultimaNota != null);
        binding.btnEscuchar.setText(reproductor != null ? R.string.parar_escucha : R.string.escuchar);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // En segundo plano no se sigue grabando ni escuchando
        if (grabador != null) {
            Log.d(TAG, "onStop › se para la grabación");
            parar();
        }
        pararEscucha();
    }
}
