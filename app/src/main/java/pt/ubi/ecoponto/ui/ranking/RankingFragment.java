package pt.ubi.ecoponto.ui.ranking;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Classificado;
import pt.ubi.ecoponto.data.repo.RankingRepository.Periodo;
import pt.ubi.ecoponto.databinding.FragmentRankingBinding;
import pt.ubi.ecoponto.ui.common.Convidado;

/**
 * Classificação por semana, mês ou desde sempre, no concelho ou na freguesia, com
 * a posição do próprio (mesmo fora do top) e quanto falta para subir. O estado
 * está no RankingViewModel.
 */
public class RankingFragment extends Fragment {

    private FragmentRankingBinding b;
    private RankingViewModel vm;
    private ClassificadoAdapter adaptador;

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
        boolean convidado = Convidado.ativo(requireContext());

        adaptador = new ClassificadoAdapter(this::tocou);
        b.lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.lista.setAdapter(adaptador);

        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_semana));
        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_mes));
        b.separadores.addTab(b.separadores.newTab().setText(R.string.ranking_geral));
        b.separadores.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                vm.carregar(periodo(), false);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                vm.carregar(periodo(), true);
            }
        });
        b.btnAtualizar.setOnClickListener(v -> vm.carregar(periodo(), true));

        vm.aCarregar.observe(getViewLifecycleOwner(), sim -> mostrarProgresso());
        vm.lista.observe(getViewLifecycleOwner(), l -> {
            adaptador.submitList(l);
            mostrarVazio();
        });
        vm.semRede.observe(getViewLifecycleOwner(), sim -> {
            b.avisoSemRede.setVisibility(Boolean.TRUE.equals(sim) ? View.VISIBLE : View.GONE);
            mostrarVazio();
        });
        vm.erro.observe(getViewLifecycleOwner(), ev -> {
            String e = ev.porTratar();
            if (e != null) {
                Toast.makeText(requireContext(), getString(R.string.ranking_erro, e),
                        Toast.LENGTH_LONG).show();
            }
        });
        vm.aviso.observe(getViewLifecycleOwner(), ev -> {
            String t = ev.porTratar();
            if (t != null) Toast.makeText(requireContext(), t, Toast.LENGTH_LONG).show();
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
                        .setMessage(convidado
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

        if (convidado) {
            // Vê o ranking, mas não tem posição nem opção de privacidade.
            b.blocoPosicao.setVisibility(View.GONE);
            b.divisorPosicao.setVisibility(View.GONE);
            b.aparecer.setVisibility(View.GONE);
            b.iconePrivacidade.setImageResource(R.drawable.ic_oculto);
            b.tituloPrivacidade.setText(R.string.convidado_ranking_titulo);
            b.estadoPrivacidade.setText(R.string.convidado_ranking);
            b.cartaoPrivacidade.setOnClickListener(v ->
                    Convidado.pedirConta(requireActivity(), R.string.convidado_pontos));
        } else {
            vm.minha.observe(getViewLifecycleOwner(), this::mostrarPosicao);
            vm.oculto.observe(getViewLifecycleOwner(), this::mostrarPrivacidade);
            vm.aGuardar.observe(getViewLifecycleOwner(), sim -> {
                b.aparecer.setEnabled(!Boolean.TRUE.equals(sim) && vm.oculto.getValue() != null);
                mostrarProgresso();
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
        }

        vm.carregar(periodo(), false);
    }

    private Periodo periodo() {
        int i = b.separadores.getSelectedTabPosition();
        return Periodo.values()[Math.max(0, i)];
    }

    @StringRes
    private int textoPeriodo() {
        switch (periodo()) {
            case SEMANA: return R.string.ranking_periodo_semana;
            case MES: return R.string.ranking_periodo_mes;
            default: return R.string.ranking_periodo_geral;
        }
    }

    private void mostrarVazio() {
        java.util.List<Classificado> l = vm.lista.getValue();
        boolean vazia = l != null && l.isEmpty();
        b.vazio.setVisibility(vazia ? View.VISIBLE : View.GONE);
        b.vazio.setText(Boolean.TRUE.equals(vm.semRede.getValue())
                ? R.string.ranking_sem_rede_vazio : R.string.ranking_vazio);
    }

    private void mostrarProgresso() {
        boolean ocupado = Boolean.TRUE.equals(vm.aCarregar.getValue())
                || Boolean.TRUE.equals(vm.aGuardar.getValue());
        b.progresso.setVisibility(ocupado ? View.VISIBLE : View.INVISIBLE);
    }

    /** Cartão "A tua posição". */
    private void mostrarPosicao(@Nullable RankingViewModel.MinhaPosicao m) {
        if (b == null || m == null) return;
        String periodo = getString(textoPeriodo());
        b.minhaMeta.setVisibility(View.GONE);
        if (m.oculto) {
            b.minhaPosicao.setText(R.string.ranking_sem_posicao);
            b.minhaInfo.setText(R.string.ranking_oculto_posicao);
            return;
        }
        if (m.pontos <= 0) {
            b.minhaPosicao.setText(R.string.ranking_sem_posicao);
            b.minhaInfo.setText(getString(R.string.ranking_sem_pontos, periodo));
            return;
        }
        b.minhaPosicao.setText(m.posicao > 0
                ? getString(R.string.ranking_posicao, (int) m.posicao)
                : getString(R.string.ranking_sem_posicao));
        b.minhaInfo.setText(m.total > 0
                ? getString(R.string.ranking_info_total, (int) m.total, (int) m.pontos, periodo)
                : getString(R.string.ranking_info_pontos, (int) m.pontos, periodo));
        if (m.objetivo != null) {
            b.minhaMeta.setText(getString(R.string.ranking_meta,
                    (int) m.objetivo.pontos, m.objetivo.posicao));
            b.minhaMeta.setVisibility(View.VISIBLE);
        } else if (m.posicao == 1) {
            b.minhaMeta.setText(R.string.ranking_lider);
            b.minhaMeta.setVisibility(View.VISIBLE);
        }
    }

    private void mostrarPrivacidade(Boolean oculto) {
        if (b == null || oculto == null) return;
        b.aparecer.setEnabled(!Boolean.TRUE.equals(vm.aGuardar.getValue()));
        b.aparecer.setChecked(!oculto);
        b.iconePrivacidade.setImageResource(oculto ? R.drawable.ic_oculto : R.drawable.ic_visivel);
        b.estadoPrivacidade.setText(oculto ? R.string.ranking_oculto_info : R.string.ranking_visivel_info);
    }

    /** Tocar num nome: o gestor repõe-no; os outros podem denunciá-lo. */
    private void tocou(Classificado c) {
        if (Boolean.TRUE.equals(vm.gestor.getValue())) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(c.nome)
                    .setMessage(R.string.gestao_repor_nome_texto)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.gestao_repor, (d, w) -> vm.reporNome(c.uid))
                    .show();
        } else if (Convidado.ativo(requireContext())) {
            Convidado.pedirConta(requireActivity(), R.string.convidado_denunciar);
        } else {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(c.nome)
                    .setMessage(R.string.ranking_denunciar_texto)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.ranking_denunciar, (d, w) -> vm.denunciarNome(c.uid, c.nome))
                    .show();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }
}
