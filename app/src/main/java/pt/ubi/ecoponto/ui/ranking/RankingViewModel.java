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

    private final ListenerRegistration perfil = repo.ouvirPerfil((doc, e) -> {
        if (doc != null && doc.exists()) oculto.setValue(UserRepository.ocultoNoRanking(doc));
    });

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
        repo.ranking(periodo, (lista, e) -> {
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
