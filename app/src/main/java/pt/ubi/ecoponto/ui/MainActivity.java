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
import pt.ubi.ecoponto.data.repo.UserRepository;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FirebaseUser user = FirebaseApp.getApps(this).isEmpty()
                ? null : FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        ActivityMainBinding b = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, false);

        b.navegacao.setOnItemSelectedListener(item -> {
            mostrar(item.getItemId());
            return true;
        });
        // Depois de uma rotação o FragmentManager repõe sozinho o fragmento atual.
        if (savedInstanceState == null) mostrar(R.id.nav_mapa);

        // Conta o uso de hoje para o streak (e cria o perfil no primeiro login).
        // O convidado não tem perfil (nem pontos, nem streak).
        if (savedInstanceState == null && !user.isAnonymous()) registarUso(nomeDe(user), 0);
    }

    /**
     * Regista o uso de hoje (streak) e atualiza a entrada no ranking. Se falhar (por
     * exemplo, sem rede), tenta outra vez até 3 vezes, com espera crescente.
     */
    private void registarUso(String nome, int tentativa) {
        UserRepository repo = new UserRepository();
        repo.registarUsoDiario(nome, (v, erro) -> {
            if (erro == null) {
                // Pontos dos reportes que a Câmara entretanto resolveu.
                repo.reclamarPremiosReportes((n, e) -> {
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
        if (u.getDisplayName() != null && !u.getDisplayName().trim().isEmpty()) {
            return u.getDisplayName().trim();
        }
        // Nunca guardamos o email no perfil público: só a parte antes do @.
        String email = u.getEmail();
        return email == null ? "Munícipe" : email.substring(0, Math.max(1, email.indexOf('@')));
    }
}
