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

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.List;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.ui.common.Convidado;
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

        // Âmbito: concelho ou freguesia do utilizador.
        b.ambito.addOnButtonCheckedListener((g, id, marcado) -> {
            if (!marcado) return;
            boolean freg = id == R.id.ambitoFreguesia;
            if (freg && vm.freguesia.getValue() == null) {
                // Ainda não escolheu freguesia: explica onde se escolhe.
                g.check(R.id.ambitoConcelho);
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.ranking_minha_freguesia)
                        .setMessage(Convidado.ativo(requireContext())
                                ? R.string.ranking_freguesia_convidado : R.string.ranking_freguesia_escolher)
                        .setPositiveButton(R.string.ok, null)
                        .show();
                return;
            }
            vm.filtrarFreguesia(freg);
        });
        vm.freguesia.observe(getViewLifecycleOwner(), f -> b.ambitoFreguesia.setText(
                f == null ? getString(R.string.ranking_minha_freguesia) : f));
        if (Boolean.TRUE.equals(vm.soFreguesia.getValue())) b.ambito.check(R.id.ambitoFreguesia);

        // Tocar num nome: o gestor repõe-no; os outros podem denunciá-lo.
        adaptador.aoTocar(pos -> {
            List<Linha> l = vm.linhas.getValue();
            if (l == null || pos >= l.size() || l.get(pos).id == null) return;
            Linha linha = l.get(pos);
            String eu = com.google.firebase.auth.FirebaseAuth.getInstance().getUid();
            if (linha.id.equals(eu)) return;
            String nome = linha.titulo.replaceFirst("^\\d+\\.º\\s+", "");
            if (Boolean.TRUE.equals(vm.gestor.getValue())) {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(nome)
                        .setMessage(R.string.gestao_repor_nome_texto)
                        .setNegativeButton(R.string.cancelar, null)
                        .setPositiveButton(R.string.gestao_repor, (d, w) -> vm.reporNome(linha.id))
                        .show();
            } else if (Convidado.ativo(requireContext())) {
                Convidado.pedirConta(requireActivity(), R.string.convidado_denunciar);
            } else {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(nome)
                        .setMessage(R.string.ranking_denunciar_texto)
                        .setNegativeButton(R.string.cancelar, null)
                        .setPositiveButton(R.string.ranking_denunciar, (d, w) -> vm.denunciarNome(linha.id, nome))
                        .show();
            }
        });
        vm.aviso.observe(getViewLifecycleOwner(), ev -> {
            String t = ev.porTratar();
            if (t != null) Toast.makeText(requireContext(), t, Toast.LENGTH_LONG).show();
        });

        // Convidado: vê o ranking, mas não tem entrada nem opção de privacidade.
        if (Convidado.ativo(requireContext())) {
            b.aparecer.setVisibility(View.GONE);
            b.iconePrivacidade.setImageResource(R.drawable.ic_oculto);
            b.tituloPrivacidade.setText(R.string.convidado_ranking_titulo);
            b.estadoPrivacidade.setText(R.string.convidado_ranking);
            b.cartaoPrivacidade.setOnClickListener(v ->
                    Convidado.pedirConta(requireActivity(), R.string.convidado_pontos));
            vm.carregar(Periodo.values()[b.separadores.getSelectedTabPosition()], false);
            return;
        }

        // Privacidade: o interruptor mostra o estado guardado no perfil.
        vm.oculto.observe(getViewLifecycleOwner(), this::mostrarPrivacidade);
        vm.aGuardar.observe(getViewLifecycleOwner(), sim -> {
            boolean ocupado = Boolean.TRUE.equals(sim);
            b.aparecer.setEnabled(!ocupado && vm.oculto.getValue() != null);
            b.progresso.setVisibility(ocupado || Boolean.TRUE.equals(vm.aCarregar.getValue())
                    ? View.VISIBLE : View.INVISIBLE);
        });
        vm.erroPrivacidade.observe(getViewLifecycleOwner(), ev -> {
            String e = ev.porTratar();
            if (e != null) {
                Toast.makeText(requireContext(), getString(R.string.ranking_privacidade_erro, e),
                        Toast.LENGTH_LONG).show();
            }
        });
        b.aparecer.setOnCheckedChangeListener((botao, ligado) -> {
            if (!botao.isPressed()) return; // só reage ao toque, não às mudanças feitas pelo código
            if (ligado) {
                vm.definirOculto(false);
            } else {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.ranking_ocultar_titulo)
                        .setMessage(R.string.ranking_ocultar_texto)
                        .setNegativeButton(R.string.cancelar, (d, w) -> b.aparecer.setChecked(true))
                        .setOnCancelListener(d -> b.aparecer.setChecked(true))
                        .setPositiveButton(R.string.ranking_ocultar, (d, w) -> vm.definirOculto(true))
                        .show();
            }
        });

        vm.carregar(Periodo.values()[b.separadores.getSelectedTabPosition()], false);
    }

    private void mostrarPrivacidade(Boolean oculto) {
        if (b == null || oculto == null) return;
        b.aparecer.setEnabled(!Boolean.TRUE.equals(vm.aGuardar.getValue()));
        b.aparecer.setChecked(!oculto);
        b.iconePrivacidade.setImageResource(oculto ? R.drawable.ic_oculto : R.drawable.ic_visivel);
        b.estadoPrivacidade.setText(oculto ? R.string.ranking_oculto_info : R.string.ranking_visivel_info);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
