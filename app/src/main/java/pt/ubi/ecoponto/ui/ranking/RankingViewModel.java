package pt.ubi.ecoponto.ui.ranking;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.google.firebase.firestore.ListenerRegistration;

import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.data.repo.UserRepository.Periodo;
import pt.ubi.ecoponto.ui.common.Evento;

/**
 * Estado do ranking: sobrevive à rotação do ecrã e guarda cada período já
 * carregado, para trocar de separador sem voltar a pedir à base de dados.
 */
public class RankingViewModel extends ViewModel {

    private final UserRepository repo = new UserRepository();
    private final Map<Periodo, List<Linha>> cache = new EnumMap<>(Periodo.class);
    private boolean sincronizado;
    private Periodo pedido;

    public final MutableLiveData<List<Linha>> linhas = new MutableLiveData<>();
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> erro = new MutableLiveData<>();
    /** true = o utilizador escolheu não aparecer no ranking (null = ainda a ler). */
    public final MutableLiveData<Boolean> oculto = new MutableLiveData<>();
    public final MutableLiveData<Boolean> aGuardar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> erroPrivacidade = new MutableLiveData<>();

    /** Freguesia escolhida no perfil (null = nenhuma). */
    public final MutableLiveData<String> freguesia = new MutableLiveData<>();
    /** true = mostra só a freguesia do utilizador. */
    public final MutableLiveData<Boolean> soFreguesia = new MutableLiveData<>(false);
    /** true = conta de gestor (pode repor nomes denunciados). */
    public final MutableLiveData<Boolean> gestor = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> aviso = new MutableLiveData<>();

    private final ListenerRegistration perfil = repo.ouvirPerfil((doc, e) -> {
        if (doc != null && doc.exists()) {
            oculto.setValue(UserRepository.ocultoNoRanking(doc));
            String f = doc.getString("freguesia");
            if (f != null && !f.equals(freguesia.getValue())) {
                freguesia.setValue(f);
                if (Boolean.TRUE.equals(soFreguesia.getValue())) recarregar();
            }
        }
    });

    public RankingViewModel() {
        new pt.ubi.ecoponto.data.repo.GestaoRepository().souGestor(
                (sim, e) -> gestor.setValue(Boolean.TRUE.equals(sim)));
    }

    /** Alterna entre todo o concelho e a freguesia do utilizador. */
    public void filtrarFreguesia(boolean sim) {
        if (sim == Boolean.TRUE.equals(soFreguesia.getValue())) return;
        soFreguesia.setValue(sim);
        recarregar();
    }

    private void recarregar() {
        cache.clear();
        if (pedido != null) carregar(pedido, true);
    }

    /** Gestor: repõe "Munícipe" no nome denunciado. */
    public void reporNome(String uid) {
        new pt.ubi.ecoponto.data.repo.GestaoRepository().reporNome(uid, (v, e) -> {
            aviso.setValue(new Evento<>(e == null ? "Nome reposto." : e));
            if (e == null) recarregar();
        });
    }

    /** Munícipe: denuncia um nome impróprio à Câmara (fica na lista da gestão). */
    public void denunciarNome(String uid, String nome) {
        repo.denunciarNome(uid, nome, (v, e) -> aviso.setValue(new Evento<>(e == null
                ? "Obrigado. A Câmara vai analisar o nome." : e)));
    }

    @Override
    protected void onCleared() {
        perfil.remove();
    }

    /** Liga/desliga a presença no ranking e volta a carregar as posições. */
    public void definirOculto(boolean sim) {
        aGuardar.setValue(true);
        repo.definirOcultoRanking(sim, (v, e) -> {
            aGuardar.setValue(false);
            if (e != null) {
                erroPrivacidade.setValue(new Evento<>(e));
                oculto.setValue(oculto.getValue()); // repõe o interruptor
                return;
            }
            cache.clear();
            if (pedido != null) carregar(pedido, true);
        });
    }

    /** @param forcar true para ignorar a cache (ex.: tocar outra vez no separador) */
    public void carregar(Periodo periodo, boolean forcar) {
        pedido = periodo;
        List<Linha> guardadas = cache.get(periodo);
        if (guardadas != null && !forcar) {
            linhas.setValue(guardadas);
            return;
        }
        aCarregar.setValue(true);
        if (!sincronizado) {
            // Garante que a própria entrada está atualizada (caso o arranque tenha falhado).
            repo.sincronizarRanking((v, e) -> {
                sincronizado = true;
                pedir(periodo);
            });
        } else {
            pedir(periodo);
        }
    }

    private void pedir(Periodo periodo) {
        String f = Boolean.TRUE.equals(soFreguesia.getValue()) ? freguesia.getValue() : null;
        repo.ranking(periodo, f, (lista, e) -> {
            if (periodo != pedido) return; // resposta atrasada de outro separador
            aCarregar.setValue(false);
            if (e != null) {
                erro.setValue(new Evento<>(e));
                return;
            }
            cache.put(periodo, lista);
            linhas.setValue(lista);
        });
    }
}
