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
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.ListenerRegistration;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import pt.ubi.ecoponto.util.Rotulos;
import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Contacto;
import pt.ubi.ecoponto.data.repo.ContactosRepository;
import pt.ubi.ecoponto.databinding.FragmentReportBinding;
import pt.ubi.ecoponto.ui.common.ContactosCartao;
import pt.ubi.ecoponto.ui.common.Convidado;
import pt.ubi.ecoponto.ui.common.EmailPorConfirmar;
import pt.ubi.ecoponto.util.Contactos;
import pt.ubi.ecoponto.util.Gamification;
import pt.ubi.ecoponto.util.Imagens;

/** Formulário de reporte: tipo, descrição, fotografia e coordenadas GPS. */
public class ReportFragment extends Fragment {

    private java.util.List<Contacto> contactos = Collections.emptyList();
    @Nullable private ListenerRegistration registoContactos;

    private static final String ESTADO_LAT = "lat", ESTADO_LNG = "lng", ESTADO_TEM = "temLocal";

    private FragmentReportBinding b;
    private ReportViewModel vm;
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
        if (Convidado.ativo(requireContext())) {
            return Convidado.ecra(inflater, container, requireActivity(),
                    R.string.convidado_reportar_titulo, R.string.convidado_reportar_texto);
        }
        b = FragmentReportBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        if (b == null) return; // convidado: ecrã sem formulário
        vm = new ViewModelProvider(this).get(ReportViewModel.class);
        vm.aEnviar.observe(getViewLifecycleOwner(), this::ocupado);
        vm.enviado.observe(getViewLifecycleOwner(), ev -> {
            if (ev.porTratar() != null) enviadoComSucesso();
        });
        vm.erro.observe(getViewLifecycleOwner(), ev -> {
            String e = ev.porTratar();
            if (e != null) {
                Toast.makeText(requireContext(), getString(R.string.report_falha, e),
                        Toast.LENGTH_LONG).show();
            }
        });

        File pasta = new File(requireContext().getCacheDir(), "fotos");
        //noinspection ResultOfMethodCallIgnored
        pasta.mkdirs();
        ficheiroFoto = new File(pasta, "report.jpg");

        b.tipo.setSimpleItems(R.array.tipos_report);
        mostrarContactos();
        b.tipo.setOnItemClickListener((pai, v, pos, id) -> mostrarContactos());
        registoContactos = new ContactosRepository().ouvir(requireContext(), (l, e) -> {
            contactos = l;
            mostrarContactos();
        });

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
        b.areaFoto.setOnClickListener(v -> abrirCamara());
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

    /** Contactos de quem trata do tipo escolhido, para casos urgentes. */
    private void mostrarContactos() {
        if (b == null) return;
        String tipo = tipoEscolhido();
        ContactosCartao.mostrar(b.contactosTipo, R.string.contactos_quem_trata,
                R.string.contactos_quem_trata_info, tipo.isEmpty() ? Collections.emptyList()
                        : Contactos.doTema(contactos, Contactos.temaReporte(tipo)));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (registoContactos != null) registoContactos.remove();
        registoContactos = null;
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
                    if (b == null) return;
                    b.foto.setImageBitmap(bmp);
                    b.semFoto.setVisibility(View.GONE);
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
                b.localizacao.setText(R.string.report_sem_permissao_gps);
            }
            return;
        }
        b.localizacao.setText(R.string.report_localizacao_a_obter);
        LocationServices.getFusedLocationProviderClient(requireContext())
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(l -> {
                    if (b == null) return;
                    if (l == null) {
                        b.localizacao.setText(R.string.report_gps_desligado);
                        return;
                    }
                    guardarLocal(l);
                })
                .addOnFailureListener(e -> {
                    if (b != null) b.localizacao.setText(R.string.report_gps_erro);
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
        b.localizacao.setText(getString(R.string.report_localizacao, lat, lng));
    }

    // ------------------------------------------------------------------ envio

    private void enviar() {
        if (!EmailPorConfirmar.verificar(requireActivity())) return;
        String tipo = tipoEscolhido();
        String descricao = b.descricao.getText() == null
                ? "" : b.descricao.getText().toString().trim();

        b.campoTipo.setError(tipo.isEmpty() ? getString(R.string.report_erro_tipo) : null);
        if (tipo.isEmpty()) return;
        if (!temFoto()) {
            Toast.makeText(requireContext(), R.string.report_erro_foto, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!temLocal) {
            Toast.makeText(requireContext(), R.string.report_erro_gps, Toast.LENGTH_SHORT).show();
            return;
        }

        vm.enviar(tipo, descricao, lat, lng, ficheiroFoto);
    }

    /** Tipo escolhido, sempre em português (é o que se guarda e o que os contactos usam). */
    private String tipoEscolhido() {
        return Rotulos.valor(getResources(), R.array.tipos_report, R.array.valores_tipos_report,
                b.tipo.getText().toString().trim());
    }

    private void ocupado(Boolean sim) {
        if (b == null) return;
        boolean ocupado = Boolean.TRUE.equals(sim);
        b.progresso.setVisibility(ocupado ? View.VISIBLE : View.INVISIBLE);
        b.btnEnviar.setEnabled(!ocupado);
    }

    private void enviadoComSucesso() {
        if (b == null || !isAdded()) return;
        Toast.makeText(requireContext(), getString(R.string.report_enviado,
                Gamification.PONTOS_REPORT), Toast.LENGTH_LONG).show();
        //noinspection ResultOfMethodCallIgnored
        ficheiroFoto.delete();
        b.foto.setImageDrawable(null);
        b.semFoto.setVisibility(View.VISIBLE);
        b.tipo.setText("", false);
        mostrarContactos();
        b.descricao.setText("");
    }
}
