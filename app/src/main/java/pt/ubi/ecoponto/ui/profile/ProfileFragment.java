package pt.ubi.ecoponto.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;

import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.databinding.FragmentProfileBinding;
import pt.ubi.ecoponto.ui.LoginActivity;
import pt.ubi.ecoponto.ui.bulky.BulkyActivity;
import pt.ubi.ecoponto.ui.common.LinhaAdapter;
import pt.ubi.ecoponto.util.Gamification;
import pt.ubi.ecoponto.data.repo.GestaoRepository;
import pt.ubi.ecoponto.ui.gestao.GestaoActivity;

/** Dashboard pessoal: pontos, nível, streak e histórico de reportes. */
public class ProfileFragment extends Fragment {

    private FragmentProfileBinding b;
    private final UserRepository repo = new UserRepository();
    private final LinhaAdapter adaptador = new LinhaAdapter();
    private ListenerRegistration registo;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        b = FragmentProfileBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        b.lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.lista.setAdapter(adaptador);

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) b.email.setText(u.getEmail());
        mostrar(u == null ? null : u.getDisplayName(), 0, 0);

        b.btnVolumosos.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), BulkyActivity.class)));
        b.btnGestao.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), GestaoActivity.class)));
// O botão só aparece a contas registadas em "gestores" (as regras também o garantem).
        new GestaoRepository().souGestor((gestor, erro) -> {
            if (b == null) return;
            if (erro != null) {
                android.widget.Toast.makeText(requireContext(), "souGestor: " + erro,
                        android.widget.Toast.LENGTH_LONG).show();
            }
            if (Boolean.TRUE.equals(gestor)) b.btnGestao.setVisibility(View.VISIBLE);
        });
        b.btnSair.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(requireContext(), LoginActivity.class));
            requireActivity().finish();
        });

        repo.meusReports((linhas, erro) -> {
            if (b == null || linhas == null) return;
            adaptador.definir(linhas);
            b.semReports.setVisibility(linhas.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        // Escuta em tempo real: os pontos atualizam-se assim que mudam na nuvem.
        registo = repo.ouvirPerfil((doc, erro) -> {
            if (b == null || doc == null || !doc.exists()) return;
            Long pontos = doc.getLong("pontos"), streak = doc.getLong("streak");
            mostrar(doc.getString("nome"), pontos == null ? 0 : pontos,
                    streak == null ? 0 : streak);
            mostrarHoje(doc.getLong("dia"), doc.getLong("visitasHoje"), doc.getLong("reportesHoje"));
        });
    }

    @Override
    public void onStop() {
        super.onStop();
        if (registo != null) registo.remove();
        registo = null;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void mostrar(@Nullable String nome, long pontos, long streak) {
        if (nome != null && !nome.isEmpty()) b.nome.setText(nome);
        b.pontos.setText(String.valueOf(pontos));
        b.streak.setText("🔥 " + streak);

        Gamification.Nivel nivel = Gamification.nivel(pontos);
        Gamification.Nivel seguinte = Gamification.proximo(nivel);
        b.nivel.setText("Nível: " + nivel.nome);
        b.progressoNivel.setProgress(Gamification.progresso(pontos));
        b.proximoNivel.setText(seguinte == null
                ? "Chegaste ao nível máximo!"
                : "Faltam " + (seguinte.minimo - pontos) + " pontos para " + seguinte.nome);
    }

    /** Quanto ainda se pode ganhar hoje (os limites são impostos pelo servidor). */
    private void mostrarHoje(@Nullable Long dia, @Nullable Long visitas, @Nullable Long reportes) {
        boolean hoje = dia != null && dia == Gamification.dia(System.currentTimeMillis());
        long v = hoje && visitas != null ? visitas : 0;
        long r = hoje && reportes != null ? reportes : 0;
        b.hoje.setText("Hoje: " + v + "/" + Gamification.MAX_VISITAS_DIA + " visitas · "
                + r + "/" + Gamification.MAX_REPORTES_PONTOS_DIA + " reportes com pontos");
    }
}
