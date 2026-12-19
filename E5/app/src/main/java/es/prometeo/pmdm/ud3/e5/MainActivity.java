package es.prometeo.pmdm.ud3.e5;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.SeekBar;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import es.prometeo.pmdm.ud3.e5.databinding.ActivityMainBinding;

/**
 * E5 · Editor de fotos.
 * Carga reducida, gris, brillo y contraste con una sola ColorMatrix, rotación,
 * comparación de JPEG, PNG y WebP, y guardado en la galería con MediaStore.
 */
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "E5";
    private static final int LADO_MAXIMO = 1080;
    private static final String CLAVE_URI = "uri";
    private static final String CLAVE_GRADOS = "grados";

    private ActivityMainBinding binding;
    private Uri uriFoto;
    private int grados = 0;
    private Bitmap foto;      // reducida y rotada, SIN filtros: los filtros se calculan siempre desde aquí

    // Selector de fotos del sistema: no necesita permisos
    private final ActivityResultLauncher<PickVisualMediaRequest> elegirFoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) cargar(uri, 0); else Log.d(TAG, "No se eligió ninguna foto");
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnElegir.setOnClickListener(v -> elegirFoto.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build()));
        binding.btnRotar.setOnClickListener(v -> {
            if (foto == null) return;
            grados = (grados + 90) % 360;
            foto = rotar(foto, 90f);
            mostrarFoto();
        });
        binding.btnComparar.setOnClickListener(v -> { if (foto != null) comparar(); });
        binding.btnGuardar.setOnClickListener(v -> { if (foto != null) guardar(); });

        binding.swGris.setOnCheckedChangeListener((boton, activado) -> aplicarAjustes());
        SeekBar.OnSeekBarChangeListener escucha = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                aplicarAjustes();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { }
            @Override public void onStopTrackingTouch(SeekBar sb) { }
        };
        binding.seekBrillo.setOnSeekBarChangeListener(escucha);
        binding.seekContraste.setOnSeekBarChangeListener(escucha);
        binding.seekCalidad.setOnSeekBarChangeListener(escucha);
        aplicarAjustes();

        if (savedInstanceState != null && savedInstanceState.getString(CLAVE_URI) != null) {
            cargar(Uri.parse(savedInstanceState.getString(CLAVE_URI)), savedInstanceState.getInt(CLAVE_GRADOS));
        } else {
            cargar(Uri.parse("android.resource://" + getPackageName() + "/" + R.drawable.paisaje), 0);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);      // las barras y el interruptor se guardan solos
        if (uriFoto != null) outState.putString(CLAVE_URI, uriFoto.toString());
        outState.putInt(CLAVE_GRADOS, grados);
    }

    // ---- 1. Cargar reducida, en dos pasadas ----

    private void cargar(Uri uri, int gradosIniciales) {
        try {
            BitmapFactory.Options opciones = new BitmapFactory.Options();
            opciones.inJustDecodeBounds = true;                 // 1.ª pasada: solo mide
            decodificar(uri, opciones);
            opciones.inSampleSize = muestreo(opciones.outWidth, opciones.outHeight);
            Log.d(TAG, "Original " + opciones.outWidth + "x" + opciones.outHeight
                    + " › inSampleSize=" + opciones.inSampleSize);

            opciones.inJustDecodeBounds = false;                // 2.ª pasada: carga reducida
            Bitmap bmp = decodificar(uri, opciones);
            if (bmp == null) throw new IOException("Formato de imagen no reconocido");

            uriFoto = uri;
            grados = gradosIniciales;
            foto = grados == 0 ? bmp : rotar(bmp, grados);
            binding.txtResultado.setText("");
            mostrarFoto();
            Log.d(TAG, "Cargada a " + foto.getWidth() + "x" + foto.getHeight());
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "No se pudo abrir la foto", e);
            binding.txtResultado.setText(R.string.error_cargar);
        }
    }

    private Bitmap decodificar(Uri uri, BitmapFactory.Options opciones) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, opciones);
        }
    }

    /** Potencia de 2 que deja el lado mayor por debajo de LADO_MAXIMO. */
    private static int muestreo(int ancho, int alto) {
        int n = 1;
        while (Math.max(ancho, alto) / n >= LADO_MAXIMO) n *= 2;
        return n;
    }

    // ---- 2. Filtros y rotación ----

    private int brillo() { return binding.seekBrillo.getProgress() - 100; }                  // -100 a 100
    private float contraste() { return 0.5f + binding.seekContraste.getProgress() / 100f; }  // 0,5 a 2
    private int calidad() { return binding.seekCalidad.getProgress() + 5; }                  // 5 a 100

    /** Brillo, contraste y gris en una sola matriz: cada fila calcula un canal (R, G, B, A). */
    private ColorMatrix matriz() {
        float c = contraste();
        float t = (1f - c) * 128f + brillo();      // el gris medio (128) no cambia con el contraste
        ColorMatrix m = new ColorMatrix(new float[]{
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f});
        if (binding.swGris.isChecked()) {
            ColorMatrix gris = new ColorMatrix();
            gris.setSaturation(0f);
            m.postConcat(gris);
        }
        return m;
    }

    /** En pantalla basta con poner el filtro en la vista: no se crea un Bitmap en cada movimiento. */
    private void aplicarAjustes() {
        binding.img.setColorFilter(new ColorMatrixColorFilter(matriz()));
        binding.txtBrillo.setText(getString(R.string.brillo, brillo()));
        binding.txtContraste.setText(getString(R.string.contraste, contraste()));
        binding.txtCalidad.setText(getString(R.string.calidad, calidad()));
    }

    /** Para exportar sí se dibuja un Bitmap nuevo con los filtros ya aplicados. */
    private Bitmap fotoFiltrada() {
        Bitmap salida = Bitmap.createBitmap(foto.getWidth(), foto.getHeight(), Bitmap.Config.ARGB_8888);
        Paint pincel = new Paint();
        pincel.setColorFilter(new ColorMatrixColorFilter(matriz()));
        new Canvas(salida).drawBitmap(foto, 0f, 0f, pincel);
        return salida;
    }

    private static Bitmap rotar(Bitmap src, float angulo) {
        Matrix m = new Matrix();
        m.postRotate(angulo);
        return Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
    }

    private void mostrarFoto() {
        binding.img.setImageBitmap(foto);
        binding.txtInfo.setText(getString(R.string.info, foto.getWidth(), foto.getHeight(), foto.getByteCount() / 1024));
    }

    // ---- 3. Comparar formatos ----

    @SuppressWarnings("deprecation")
    private void comparar() {
        Bitmap bmp = fotoFiltrada();
        Bitmap.CompressFormat webp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
        String informe = medir("JPEG", Bitmap.CompressFormat.JPEG, bmp) + "\n"
                + medir("PNG", Bitmap.CompressFormat.PNG, bmp) + "\n"     // PNG ignora la calidad
                + medir("WebP", webp, bmp);
        binding.txtResultado.setText(informe);
        Log.d(TAG, "Calidad " + calidad() + "\n" + informe);
    }

    private String medir(String nombre, Bitmap.CompressFormat formato, Bitmap bmp) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        long t0 = SystemClock.elapsedRealtime();
        bmp.compress(formato, calidad(), salida);
        long ms = SystemClock.elapsedRealtime() - t0;
        return getString(R.string.fila_formato, nombre, salida.size() / 1024, ms);
    }

    // ---- 4. Guardar en la galería ----

    private void guardar() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            binding.txtResultado.setText(R.string.solo_android10);
            return;
        }
        String nombre = "UD3_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".jpg";
        ContentValues datos = new ContentValues();
        datos.put(MediaStore.Images.Media.DISPLAY_NAME, nombre);
        datos.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        datos.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UD3");
        datos.put(MediaStore.Images.Media.IS_PENDING, 1);      // oculta hasta terminar de escribir

        Uri destino = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, datos);
        if (destino == null) {
            binding.txtResultado.setText(R.string.error_guardar);
            return;
        }
        try (OutputStream out = getContentResolver().openOutputStream(destino)) {
            if (out == null || !fotoFiltrada().compress(Bitmap.CompressFormat.JPEG, calidad(), out)) {
                throw new IOException("No se pudo escribir la imagen");
            }
        } catch (IOException e) {
            Log.e(TAG, "No se pudo guardar", e);
            getContentResolver().delete(destino, null, null);  // no dejar un archivo a medias
            binding.txtResultado.setText(R.string.error_guardar);
            return;
        }
        datos.clear();
        datos.put(MediaStore.Images.Media.IS_PENDING, 0);      // ya se puede ver en la galería
        getContentResolver().update(destino, datos, null, null);
        binding.txtResultado.setText(getString(R.string.guardada, nombre));
        Log.d(TAG, "Guardada en " + destino);
    }
}
