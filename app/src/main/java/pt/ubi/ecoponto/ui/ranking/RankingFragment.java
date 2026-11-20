package pt.ubi.ecoponto.ui.ranking;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.tabs.TabLayout;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.databinding.FragmentRankingBinding;
import pt.ubi.ecoponto.ui.common.LinhaAdapter;

/** Tabela de classificação por semana, mês ou total. */
public class RankingFragment extends Fragment {

    private FragmentRankingBinding b;
    private final LinhaAdapter adaptador = new LinhaAdapter();
    private final UserRepository repo = new UserRepository();
    private int pedidoAtual;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        b = FragmentRankingBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        b.lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.lista.setAdapter(adaptador);

        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_semana));
        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_mes));
        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_geral));
        b.separadores.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                carregar(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                carregar(tab.getPosition());
            }
        });
        carregar(0);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void carregar(int posicao) {
        final int pedido = ++pedidoAtual;
        b.progresso.setVisibility(View.VISIBLE);
        repo.ranking(UserRepository.Periodo.values()[posicao], (linhas, erro) -> {
            // Ignora respostas atrasadas de um separador que já não está selecionado.
            if (b == null || pedido != pedidoAtual) return;
            b.progresso.setVisibility(View.INVISIBLE);
            if (erro != null) {
                Toast.makeText(requireContext(), "Erro ao carregar o ranking: " + erro,
                        Toast.LENGTH_LONG).show();
                return;
            }
            adaptador.definir(linhas);
            b.vazio.setVisibility(linhas.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }
}
