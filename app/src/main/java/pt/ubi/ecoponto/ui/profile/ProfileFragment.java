package pt.ubi.ecoponto.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.ui.common.Convidado;
import pt.ubi.ecoponto.ui.common.EmailPorConfirmar;
import pt.ubi.ecoponto.databinding.FragmentProfileBinding;
import pt.ubi.ecoponto.ui.LoginActivity;
import pt.ubi.ecoponto.ui.bulky.BulkyActivity;
import pt.ubi.ecoponto.ui.common.LinhaAdapter;
import pt.ubi.ecoponto.ui.gestao.GestaoActivity;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Dashboard pessoal: pontos, nível, streak e histórico de reportes (com o estado e
 * a resposta da Câmara, em tempo real). Às contas de gestor mostra também o acesso
 * à gestão de pedidos. O estado está no ProfileViewModel.
 */
public class ProfileFragment extends Fragment {

    private FragmentProfileBinding b;
    private final LinhaAdapter adaptador = new LinhaAdapter();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        if (Convidado.ativo(requireContext())) {
            return Convidado.ecra(inflater, container, requireActivity(),
                    R.string.convidado_perfil_titulo, R.string.convidado_perfil_texto);
        }
        b = FragmentProfileBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        if (b == null) return; // convidado: ecrã sem formulário
        ProfileViewModel vm = new ViewModelProvider(this).get(ProfileViewModel.class);
        b.lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.lista.setAdapter(adaptador);

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) b.email.setText(u.getEmail());
        mostrar(u == null ? null : u.getDisplayName(), 0, 0);

        // Aviso de email por confirmar (as regras não dão pontos sem confirmação).
        b.avisoEmail.setVisibility(u != null && !u.isEmailVerified() ? View.VISIBLE : View.GONE);
        b.btnConfirmarEmail.setOnClickListener(v -> EmailPorConfirmar.mostrar(requireActivity(),
                () -> { if (b != null) b.avisoEmail.setVisibility(View.GONE); }));

        b.btnDefinicoes.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), DefinicoesActivity.class)));
        b.btnVolumosos.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), BulkyActivity.class)));
        b.btnGestao.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), GestaoActivity.class)));
        b.btnSair.setOnClickListener(v -> {
            pt.ubi.ecoponto.util.AvisosWorker.cancelar(requireContext());
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(requireContext(), LoginActivity.class));
            requireActivity().finish();
        });

        vm.perfil.observe(getViewLifecycleOwner(), this::mostrarPerfil);
        vm.reportes.observe(getViewLifecycleOwner(), linhas -> {
            adaptador.definir(linhas);
            b.semReports.setVisibility(linhas.isEmpty() ? View.VISIBLE : View.GONE);
        });
        // O botão só aparece a contas registadas em "gestores" (as regras também o garantem).
        vm.gestor.observe(getViewLifecycleOwner(), sim ->
                b.btnGestao.setVisibility(Boolean.TRUE.equals(sim) ? View.VISIBLE : View.GONE));
        vm.premiados.observe(getViewLifecycleOwner(), ev -> {
            Integer n = ev.porTratar();
            if (n != null) {
                Toast.makeText(requireContext(), getResources().getQuantityString(
                        R.plurals.premios_reportes, n, n, n * Gamification.PONTOS_REPORT),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        // O email pode ter sido confirmado entretanto (ex.: nas Definições).
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (b != null) b.avisoEmail.setVisibility(u != null && !u.isEmailVerified() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void mostrarPerfil(DocumentSnapshot doc) {
        Long pontos = doc.getLong("pontos"), streak = doc.getLong("streak");
        mostrar(doc.getString("nome"), pontos == null ? 0 : pontos, streak == null ? 0 : streak);
        mostrarHoje(doc.getLong("dia"), doc.getLong("visitasHoje"), doc.getLong("reportesHoje"));
    }

    private void mostrar(@Nullable String nome, long pontos, long streak) {
        if (nome != null && !nome.isEmpty()) b.nome.setText(nome);
        b.pontos.setText(String.valueOf(pontos));
        b.streak.setText(getString(R.string.perfil_streak_valor, streak));

        Gamification.Nivel nivel = Gamification.nivel(pontos);
        Gamification.Nivel seguinte = Gamification.proximo(nivel);
        b.nivel.setText(getString(R.string.perfil_nivel, getString(nivel.texto)));
        b.progressoNivel.setProgress(Gamification.progresso(pontos));
        b.proximoNivel.setText(seguinte == null
                ? getString(R.string.perfil_nivel_maximo)
                : getResources().getQuantityString(R.plurals.perfil_faltam,
                (int) (seguinte.minimo - pontos), (int) (seguinte.minimo - pontos), getString(seguinte.texto)));
    }

    /** Quanto ainda se pode ganhar hoje (os limites são impostos pelo servidor). */
    private void mostrarHoje(@Nullable Long dia, @Nullable Long visitas, @Nullable Long reportes) {
        boolean hoje = dia != null && dia == Gamification.dia(System.currentTimeMillis());
        long v = hoje && visitas != null ? visitas : 0;
        long r = hoje && reportes != null ? reportes : 0;
        b.hoje.setText(getString(R.string.perfil_hoje, v, Gamification.MAX_VISITAS_DIA,
                r, Gamification.MAX_REPORTES_PONTOS_DIA));
    }
}
