package pt.ubi.ecoponto.ui.scanner;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.ProdutoCache;
import pt.ubi.ecoponto.data.repo.ProdutoRepository;
import pt.ubi.ecoponto.ui.common.Evento;

/** Estado do scanner de triagem; rede e base de dados correm no ExecutorService. */
public class ScannerViewModel extends AndroidViewModel {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ProdutoRepository repo;

    /** Último produto encontrado (null = nenhum ou o último não existia). */
    public final MutableLiveData<ProdutoCache> resultado = new MutableLiveData<>();
    /** Código procurado que não existe no Open Food Facts (null = não se aplica). */
    public final MutableLiveData<String> naoEncontrado = new MutableLiveData<>();
    public final MutableLiveData<List<ProdutoCache>> historico = new MutableLiveData<>(new ArrayList<>());
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> mensagem = new MutableLiveData<>();
    /** Evita pedir o mesmo código duas vezes seguidas (ex.: duplo toque em "Procurar"). */
    private String aProcurar;

    public ScannerViewModel(@NonNull Application app) {
        super(app);
        repo = new ProdutoRepository(app);
        executor.execute(() -> historico.postValue(repo.historico()));
    }

    public void procurar(String codigo) {
        if (codigo.equals(aProcurar)) return;
        aProcurar = codigo;
        aCarregar.setValue(true);
        executor.execute(() -> {
            try {
                ProdutoCache p = repo.procurar(codigo);
                // Um resultado novo substitui sempre o anterior: nunca fica no ecrã o
                // cartão de outro produto junto à mensagem "não encontrado".
                resultado.postValue(p);
                naoEncontrado.postValue(p == null ? codigo : null);
                if (p != null) historico.postValue(repo.historico());
            } catch (IOException | RuntimeException e) {
                mensagem.postValue(new Evento<>(
                        getApplication().getString(R.string.triagem_sem_ligacao)));
            } finally {
                aProcurar = null;
                aCarregar.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        executor.shutdownNow();
    }
}
