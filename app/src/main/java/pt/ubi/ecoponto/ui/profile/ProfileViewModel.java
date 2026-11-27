package pt.ubi.ecoponto.ui.profile;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.data.repo.GestaoRepository;
import pt.ubi.ecoponto.data.repo.PedidosRepository;
import pt.ubi.ecoponto.data.repo.PerfilRepository;
import pt.ubi.ecoponto.data.repo.PontosRepository;
import pt.ubi.ecoponto.ui.common.Evento;

/**
 * Estado do perfil. Os ouvintes em tempo real do Firestore vivem aqui (e não no
 * fragmento): sobrevivem à rotação e são removidos em onCleared().
 */
public class ProfileViewModel extends ViewModel {

    private final PontosRepository pontos = new PontosRepository();
    private final ListenerRegistration registoPerfil;
    private final ListenerRegistration registoReports;

    public final MutableLiveData<DocumentSnapshot> perfil = new MutableLiveData<>();
    public final MutableLiveData<List<Linha>> reportes = new MutableLiveData<>();
    public final MutableLiveData<Boolean> gestor = new MutableLiveData<>(false);
    /** Número de reportes que acabaram de ser premiados (+10 cada). */
    public final MutableLiveData<Evento<Integer>> premiados = new MutableLiveData<>();

    public ProfileViewModel() {
        registoPerfil = new PerfilRepository().ouvirPerfil((doc, e) -> {
            if (doc != null && doc.exists()) perfil.setValue(doc);
        });
        registoReports = new PedidosRepository().ouvirMeusReports((linhas, e) -> {
            if (linhas == null) return;
            reportes.setValue(linhas);
            // Quando a Câmara resolve um reporte, os pontos chegam logo. Só abre
            // transações para reportes resolvidos ainda não tratados (nada de leituras
            // nem escritas a cada mudança da lista).
            List<String> resolvidos = new java.util.ArrayList<>();
            for (Linha l : linhas) {
                if ("Resolvido".equals(l.extra) && l.id != null
                        && !PedidosRepository.TIPO_DENUNCIA_NOME.equals(l.titulo)) resolvidos.add(l.id);
            }
            pontos.reclamarPremios(resolvidos, (n, erro) -> {
                if (n != null && n > 0) premiados.setValue(new Evento<>(n));
            });
        });
        // Em caso de erro (ex.: sem rede) fica simplesmente em modo munícipe.
        new GestaoRepository().souGestor((sim, e) -> gestor.setValue(Boolean.TRUE.equals(sim)));
    }

    @Override
    protected void onCleared() {
        registoPerfil.remove();
        registoReports.remove();
    }
}
