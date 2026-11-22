package pt.ubi.ecoponto.ui.ranking;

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

import com.google.android.material.tabs.TabLayout;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.UserRepository.Periodo;
import pt.ubi.ecoponto.databinding.FragmentRankingBinding;
import pt.ubi.ecoponto.ui.common.LinhaAdapter;

/** Tabela de classificação por semana, mês ou total (estado no RankingViewModel). */
public class RankingFragment extends Fragment {

    private FragmentRankingBinding b;
    private RankingViewModel vm;
    private final LinhaAdapter adaptador = new LinhaAdapter();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        b = FragmentRankingBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(this).get(RankingViewModel.class);
        b.lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.lista.setAdapter(adaptador);

        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_semana));
        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_mes));
        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_geral));
        b.separadores.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                vm.carregar(Periodo.values()[tab.getPosition()], false);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                vm.carregar(Periodo.values()[tab.getPosition()], true); // atualizar
            }
        });

        vm.aCarregar.observe(getViewLifecycleOwner(), sim ->
                b.progresso.setVisibility(Boolean.TRUE.equals(sim) ? View.VISIBLE : View.INVISIBLE));
        vm.linhas.observe(getViewLifecycleOwner(), linhas -> {
            adaptador.definir(linhas);
            b.vazio.setVisibility(linhas.isEmpty() ? View.VISIBLE : View.GONE);
        });
        vm.erro.observe(getViewLifecycleOwner(), ev -> {
            String e = ev.porTratar();
            if (e != null) {
                Toast.makeText(requireContext(), getString(R.string.ranking_erro, e),
                        Toast.LENGTH_LONG).show();
            }
        });

        vm.carregar(Periodo.values()[b.separadores.getSelectedTabPosition()], false);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
