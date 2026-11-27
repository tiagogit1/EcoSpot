package pt.ubi.ecoponto.ui.report;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.PedidosRepository;
import pt.ubi.ecoponto.ui.common.Evento;
import pt.ubi.ecoponto.util.Imagens;

/**
 * Envio de um reporte. Vive no ViewModel para que, se o ecrã rodar a meio do
 * envio, o resultado não se perca (o fragmento novo recebe-o pelo LiveData).
 */
public class ReportViewModel extends AndroidViewModel {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final PedidosRepository repo = new PedidosRepository();

    public final MutableLiveData<Boolean> aEnviar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<Boolean>> enviado = new MutableLiveData<>();
    public final MutableLiveData<Evento<String>> erro = new MutableLiveData<>();

    public ReportViewModel(@NonNull Application app) {
        super(app);
    }

    public void enviar(String tipo, String descricao, double lat, double lng, File foto) {
        if (Boolean.TRUE.equals(aEnviar.getValue())) return;
        aEnviar.setValue(true);
        // A compressão da imagem é pesada: corre em segundo plano.
        executor.execute(() -> {
            String base64;
            try {
                base64 = Imagens.paraBase64(Imagens.ler(foto, 800));
            } catch (IOException e) {
                falhou(getApplication().getString(R.string.report_foto_ilegivel));
                return;
            }
            ContextCompat.getMainExecutor(getApplication()).execute(() ->
                    repo.criarReport(tipo, descricao, lat, lng, base64, (v, e) -> {
                        aEnviar.setValue(false);
                        if (e != null) erro.setValue(new Evento<>(e));
                        else enviado.setValue(new Evento<>(true));
                    }));
        });
    }

    private void falhou(String mensagem) {
        ContextCompat.getMainExecutor(getApplication()).execute(() -> {
            aEnviar.setValue(false);
            erro.setValue(new Evento<>(mensagem));
        });
    }

    @Override
    protected void onCleared() {
        executor.shutdown();
    }
}
