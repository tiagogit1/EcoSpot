package pt.ubi.ecoponto.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.PerfilRepository;
import pt.ubi.ecoponto.data.repo.PontosRepository;
import pt.ubi.ecoponto.databinding.ActivityMainBinding;
import pt.ubi.ecoponto.util.Gamification;
import pt.ubi.ecoponto.ui.common.Ecra;
import pt.ubi.ecoponto.ui.map.MapFragment;
import pt.ubi.ecoponto.ui.profile.ProfileFragment;
import pt.ubi.ecoponto.ui.ranking.RankingFragment;
import pt.ubi.ecoponto.ui.report.ReportFragment;
import pt.ubi.ecoponto.ui.scanner.ScannerFragment;

/** Ecrã principal: navegação inferior entre os cinco separadores. */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding b;
    private android.net.ConnectivityManager.NetworkCallback redeCallback;
    private pt.ubi.ecoponto.util.AvisosAoVivo avisos;

    /** Pedido da permissão de notificações (Android 13+), feito uma única vez. */
    private final androidx.activity.result.ActivityResultLauncher<String> pedirNotificacoes =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts
                    .RequestPermission(), dada -> { });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.activity.EdgeToEdge.enable(this);

        FirebaseUser user = FirebaseApp.getApps(this).isEmpty()
                ? null : FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, false);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(b.navegacao, (v, insets) -> {
            boolean teclado = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
            v.setVisibility(teclado ? android.view.View.GONE : android.view.View.VISIBLE);
            int barraSistema = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), barraSistema);
            return insets;
        });

        b.navegacao.setOnItemSelectedListener(item -> {
            mostrar(item.getItemId());
            return true;
        });
        // Depois de uma rotação o FragmentManager repõe sozinho o fragmento atual.
        if (savedInstanceState == null) mostrar(R.id.nav_mapa);

        // Conta o uso de hoje para o streak (e cria o perfil no primeiro login).
        // O convidado não tem perfil (nem pontos, nem streak).
        if (savedInstanceState == null && !user.isAnonymous()) registarUso(nomeDe(user), 0);

        if (!user.isAnonymous()) {
            // Atualiza o estado do email (pode ter sido confirmado noutro dispositivo).
            if (!user.isEmailVerified()) {
                user.reload().addOnSuccessListener(v -> {
                    FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
                    if (u != null && u.isEmailVerified()) u.getIdToken(true);
                });
            }
            // Avisos quando a Câmara responde.
            pt.ubi.ecoponto.util.AvisosWorker.agendar(this);
            // Com a app aberta, os avisos chegam logo (sem esperar pelos 15 minutos).
            avisos = new pt.ubi.ecoponto.util.AvisosAoVivo(this);
            avisos.comecar();
            pedirPermissaoNotificacoes();
        }
    }

    private void pedirPermissaoNotificacoes() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return;
        if (androidx.core.content.ContextCompat.checkSelfPermission(this,
                android.Manifest.permission.POST_NOTIFICATIONS)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences p = getSharedPreferences("definicoes", MODE_PRIVATE);
        if (p.getBoolean("notificacoes_pedidas", false)) return;
        p.edit().putBoolean("notificacoes_pedidas", true).apply();
        pedirNotificacoes.launch(android.Manifest.permission.POST_NOTIFICATIONS);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (avisos != null) avisos.parar();
    }

    // ------------------------------------------------------------ modo offline

    @Override
    protected void onStart() {
        super.onStart();
        if (b == null) return;
        android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
        mostrarRede(cm.getActiveNetwork() != null);
        redeCallback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@androidx.annotation.NonNull android.net.Network n) {
                runOnUiThread(() -> mostrarRede(true));
            }

            @Override
            public void onLost(@androidx.annotation.NonNull android.net.Network n) {
                runOnUiThread(() -> mostrarRede(cm.getActiveNetwork() != null));
            }
        };
        cm.registerDefaultNetworkCallback(redeCallback);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (redeCallback != null) {
            getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(redeCallback);
            redeCallback = null;
        }
    }

    private void mostrarRede(boolean temRede) {
        if (b != null) b.semRede.setVisibility(temRede ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    /**
     * Regista o uso de hoje (streak) e atualiza a entrada no ranking. Se falhar (por
     * exemplo, sem rede), tenta outra vez até 3 vezes, com espera crescente.
     */
    private void registarUso(String nome, int tentativa) {
        PerfilRepository repo = new PerfilRepository();
        repo.registarUsoDiario(nome, (v, erro) -> {
            if (erro == null) {
                // Contas antigas com o nome tirado do email passam a "Munícipe".
                repo.corrigirNomeDoEmail((mudou, e) -> {
                    if (Boolean.TRUE.equals(mudou) && !isFinishing()) {
                        Toast.makeText(this, R.string.nome_email_corrigido, Toast.LENGTH_LONG).show();
                    }
                });
                // Pontos dos reportes que a Câmara entretanto resolveu.
                new PontosRepository().reclamarPremiosReportes((n, e) -> {
                    if (n != null && n > 0 && !isFinishing()) {
                        Toast.makeText(this, getResources().getQuantityString(
                                R.plurals.premios_reportes, n, n, n * Gamification.PONTOS_REPORT),
                                Toast.LENGTH_LONG).show();
                    }
                });
                return;
            }
            Log.w("EcoSpot", "Falha a registar o uso diário (tentativa " + (tentativa + 1) + "): " + erro);
            if (tentativa < 2 && !isFinishing()) {
                new Handler(Looper.getMainLooper()).postDelayed(
                        () -> registarUso(nome, tentativa + 1), 5000L * (tentativa + 1));
            }
        });
    }

    private void mostrar(int idMenu) {
        Fragment atual = getSupportFragmentManager().findFragmentById(R.id.conteudo);
        Fragment novo;
        if (idMenu == R.id.nav_reportar) {
            if (atual instanceof ReportFragment) return;
            novo = new ReportFragment();
        } else if (idMenu == R.id.nav_triagem) {
            if (atual instanceof ScannerFragment) return;
            novo = new ScannerFragment();
        } else if (idMenu == R.id.nav_ranking) {
            if (atual instanceof RankingFragment) return;
            novo = new RankingFragment();
        } else if (idMenu == R.id.nav_perfil) {
            if (atual instanceof ProfileFragment) return;
            novo = new ProfileFragment();
        } else {
            if (atual instanceof MapFragment) return;
            novo = new MapFragment();
        }
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.conteudo, novo)
                .commit();
    }

    private static String nomeDe(FirebaseUser u) {
        // As regras só aceitam nomes válidos (letras, 3 a 24): o nome da conta Google
        // pode não servir (ex.: muito longo), por isso adapta-se ou usa-se "Munícipe".
        if (u.getDisplayName() != null && !u.getDisplayName().trim().isEmpty()) {
            return pt.ubi.ecoponto.util.NomePublico.sugerir(u.getDisplayName());
        }
        // Nunca se usa o email (nem parte dele) no ranking público: é um dado pessoal.
        return PerfilRepository.NOME_OMISSAO;
    }
}
