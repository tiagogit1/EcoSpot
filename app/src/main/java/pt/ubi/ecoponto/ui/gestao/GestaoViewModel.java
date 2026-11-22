package pt.ubi.ecoponto.ui.gestao;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;

import pt.ubi.ecoponto.data.repo.GestaoRepository;
import pt.ubi.ecoponto.data.repo.GestaoRepository.Pedido;
import pt.ubi.ecoponto.ui.common.Evento;

/** Estado da lista de pedidos do gestor: sobrevive à rotação do ecrã. */
public class GestaoViewModel extends ViewModel {

    private final GestaoRepository repo = new GestaoRepository();

    public String colecao = GestaoRepository.REPORTES;
    public final MutableLiveData<List<Pedido>> pedidos = new MutableLiveData<>();
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> erro = new MutableLiveData<>();

    public void carregar(String novaColecao) {
        colecao = novaColecao;
        aCarregar.setValue(true);
        final String pedida = novaColecao;
        repo.porTratar(pedida, (lista, e) -> {
            if (!pedida.equals(colecao)) return; // mudou de separador entretanto
            aCarregar.setValue(false);
            if (e != null) erro.setValue(new Evento<>(e));
            else pedidos.setValue(lista);
        });
    }
}
