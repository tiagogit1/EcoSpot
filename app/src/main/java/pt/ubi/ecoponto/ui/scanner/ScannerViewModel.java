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

    public final MutableLiveData<ProdutoCache> resultado = new MutableLiveData<>();
    public final MutableLiveData<List<ProdutoCache>> historico = new MutableLiveData<>(new ArrayList<>());
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> mensagem = new MutableLiveData<>();

    public ScannerViewModel(@NonNull Application app) {
        super(app);
        repo = new ProdutoRepository(app);
        executor.execute(() -> historico.postValue(repo.historico()));
    }

    public void procurar(String codigo) {
        aCarregar.setValue(true);
        executor.execute(() -> {
            try {
                ProdutoCache p = repo.procurar(codigo);
                if (p == null) {
                    mensagem.postValue(new Evento<>(
                            getApplication().getString(R.string.triagem_nao_encontrado, codigo)));
                } else {
                    resultado.postValue(p);
                    historico.postValue(repo.historico());
                }
            } catch (IOException | RuntimeException e) {
                mensagem.postValue(new Evento<>(
                        getApplication().getString(R.string.triagem_sem_ligacao)));
            } finally {
                aCarregar.postValue(false);
            }
        });
    }

    @Override
    protected void onCleared() {
        executor.shutdownNow();
    }
}
