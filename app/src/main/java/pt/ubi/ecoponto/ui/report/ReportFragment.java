package pt.ubi.ecoponto.ui.report;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.databinding.FragmentReportBinding;
import pt.ubi.ecoponto.util.Gamification;
import pt.ubi.ecoponto.util.Imagens;

/** Formulário de reporte: tipo, descrição, fotografia e coordenadas GPS. */
public class ReportFragment extends Fragment {

    private static final String ESTADO_LAT = "lat", ESTADO_LNG = "lng", ESTADO_TEM = "temLocal";

    private FragmentReportBinding b;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler principal = new Handler(Looper.getMainLooper());

    private File ficheiroFoto;
    private boolean temLocal;
    private double lat, lng;

    private final ActivityResultLauncher<Uri> tirarFoto = registerForActivityResult(
            new ActivityResultContracts.TakePicture(), ok -> mostrarFoto());

    private final ActivityResultLauncher<String[]> pedirPermissao = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> obterLocalizacao());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        b = FragmentReportBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        File pasta = new File(requireContext().getCacheDir(), "fotos");
        //noinspection ResultOfMethodCallIgnored
        pasta.mkdirs();
        ficheiroFoto = new File(pasta, "report.jpg");

        b.tipo.setSimpleItems(R.array.tipos_report);

        if (savedInstanceState == null) {
            // Formulário novo: apaga a fotografia de um reporte anterior.
            //noinspection ResultOfMethodCallIgnored
            ficheiroFoto.delete();
        } else {
            // Rotação do ecrã: recupera a fotografia e as coordenadas.
            temLocal = savedInstanceState.getBoolean(ESTADO_TEM);
            lat = savedInstanceState.getDouble(ESTADO_LAT);
            lng = savedInstanceState.getDouble(ESTADO_LNG);
            mostrarFoto();
        }

        b.btnFoto.setOnClickListener(v -> abrirCamara());
        b.btnGps.setOnClickListener(v -> obterLocalizacao());
        b.btnEnviar.setOnClickListener(v -> enviar());

        if (temLocal) mostrarLocal();
        else obterLocalizacao();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(ESTADO_TEM, temLocal);
        outState.putDouble(ESTADO_LAT, lat);
        outState.putDouble(ESTADO_LNG, lng);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }

    // -------------------------------------------------------------- fotografia

    private boolean temFoto() {
        return ficheiroFoto != null && ficheiroFoto.length() > 0;
    }

    private void abrirCamara() {
        // A app de câmara do sistema grava diretamente no nosso ficheiro (via
        // FileProvider), por isso não é precisa a permissão CAMERA.
        Uri uri = FileProvider.getUriForFile(requireContext(),
                requireContext().getPackageName() + ".fileprovider", ficheiroFoto);
        try {
            tirarFoto.launch(uri);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), "Não foi encontrada nenhuma app de câmara.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void mostrarFoto() {
        if (!temFoto()) return;
        executor.execute(() -> {
            try {
                Bitmap bmp = Imagens.ler(ficheiroFoto, 800);
                principal.post(() -> {
                    if (b != null) b.foto.setImageBitmap(bmp);
                });
            } catch (IOException ignored) {
                // fotografia ilegível: o utilizador pode tirar outra
            }
        });
    }

    // ------------------------------------------------------------ localização

    @SuppressLint("MissingPermission")
    private void obterLocalizacao() {
        if (b == null) return;
        boolean fina = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean aproximada = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!fina && !aproximada) {
            if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
                    || !pedidoFeito) {
                pedidoFeito = true;
                pedirPermissao.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION});
            } else {
                b.localizacao.setText("Sem permissão de localização. Ativa-a nas definições "
                        + "do telemóvel para poderes reportar.");
            }
            return;
        }
        b.localizacao.setText(R.string.report_localizacao_a_obter);
        LocationServices.getFusedLocationProviderClient(requireContext())
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(l -> {
                    if (b == null) return;
                    if (l == null) {
                        b.localizacao.setText("Não foi possível obter a localização. "
                                + "Confirma que o GPS está ligado.");
                        return;
                    }
                    guardarLocal(l);
                })
                .addOnFailureListener(e -> {
                    if (b != null) b.localizacao.setText("Erro ao obter a localização.");
                });
    }

    private boolean pedidoFeito;

    private void guardarLocal(Location l) {
        temLocal = true;
        lat = l.getLatitude();
        lng = l.getLongitude();
        mostrarLocal();
    }

    private void mostrarLocal() {
        b.localizacao.setText(String.format(Locale.getDefault(),
                "📍 Localização GPS: %.5f, %.5f", lat, lng));
    }

    // ------------------------------------------------------------------ envio

    private void enviar() {
        String tipo = b.tipo.getText().toString().trim();
        String descricao = b.descricao.getText() == null
                ? "" : b.descricao.getText().toString().trim();

        b.campoTipo.setError(tipo.isEmpty() ? "Escolhe o tipo de ocorrência" : null);
        if (tipo.isEmpty()) return;
        if (!temFoto()) {
            Toast.makeText(requireContext(), "Tira uma fotografia do problema.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!temLocal) {
            Toast.makeText(requireContext(), "Ainda não temos a tua localização GPS.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        ocupado(true);
        final double latEnvio = lat, lngEnvio = lng;
        // A compressão da imagem é pesada: corre em segundo plano.
        executor.execute(() -> {
            String foto;
            try {
                foto = Imagens.paraBase64(Imagens.ler(ficheiroFoto, 800));
            } catch (IOException e) {
                principal.post(() -> terminou("Não foi possível ler a fotografia.", false));
                return;
            }
            principal.post(() -> new UserRepository().criarReport(tipo, descricao,
                    latEnvio, lngEnvio, foto,
                    (comPontos, erro) -> terminou(erro, Boolean.TRUE.equals(comPontos))));
        });
    }

    private void ocupado(boolean sim) {
        if (b == null) return;
        b.progresso.setVisibility(sim ? View.VISIBLE : View.INVISIBLE);
        b.btnEnviar.setEnabled(!sim);
    }

    private void terminou(@Nullable String erro, boolean comPontos) {
        if (b == null || !isAdded()) return;
        ocupado(false);
        if (erro != null) {
            Toast.makeText(requireContext(), "Falha ao enviar: " + erro, Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(requireContext(), comPontos
                ? "Reporte enviado. +" + Gamification.PONTOS_REPORT + " pontos. Obrigado!"
                : "Reporte enviado. Obrigado! (Já atingiste o limite de "
                + Gamification.MAX_REPORTES_PONTOS_DIA + " reportes com pontos hoje.)",
                Toast.LENGTH_LONG).show();
        //noinspection ResultOfMethodCallIgnored
        ficheiroFoto.delete();
        b.foto.setImageDrawable(null);
        b.tipo.setText("", false);
        b.descricao.setText("");
    }
}
