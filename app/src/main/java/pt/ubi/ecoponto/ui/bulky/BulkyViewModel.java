package pt.ubi.ecoponto.ui.bulky;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.data.repo.PedidosRepository;
import pt.ubi.ecoponto.ui.common.Evento;

/**
 * Pedidos de recolha de volumosos: a lista (em tempo real) e o envio vivem aqui,
 * por isso rodar o ecrã a meio de um pedido não o perde.
 */
public class BulkyViewModel extends ViewModel {

    private final PedidosRepository repo = new PedidosRepository();
    private final ListenerRegistration registo;

    public final MutableLiveData<List<Linha>> pedidos = new MutableLiveData<>();
    public final MutableLiveData<Boolean> aEnviar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<Boolean>> enviado = new MutableLiveData<>();
    public final MutableLiveData<Evento<String>> erro = new MutableLiveData<>();

    public BulkyViewModel() {
        registo = repo.ouvirMinhasRecolhas((linhas, e) -> {
            if (linhas != null) pedidos.setValue(linhas);
        });
    }

    public void pedir(String tipo, String descricao, String morada, String data) {
        if (Boolean.TRUE.equals(aEnviar.getValue())) return;
        aEnviar.setValue(true);
        repo.criarRecolha(tipo, descricao, morada, data, (v, e) -> {
            aEnviar.setValue(false);
            if (e != null) erro.setValue(new Evento<>(e));
            else enviado.setValue(new Evento<>(true)); // a lista atualiza-se sozinha
        });
    }

    @Override
    protected void onCleared() {
        registo.remove();
    }
}
