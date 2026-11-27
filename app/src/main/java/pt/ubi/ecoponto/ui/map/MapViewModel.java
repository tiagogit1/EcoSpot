package pt.ubi.ecoponto.ui.map;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.ListenerRegistration;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.model.Rota;
import pt.ubi.ecoponto.data.repo.ComunidadeRepository;
import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.local.Concelho;
import pt.ubi.ecoponto.data.repo.EcopontoRepository;
import pt.ubi.ecoponto.ui.common.Evento;
import pt.ubi.ecoponto.util.AreaGeografica;
import pt.ubi.ecoponto.util.Distancia;
import pt.ubi.ecoponto.util.FusaoEcopontos;

/**
 * Estado do mapa. Só trata ecopontos do concelho da Covilhã e junta três fontes:
 * <ol>
 *   <li>Linha da Reciclagem (Grupo EGF): dados oficiais, descarregados uma vez
 *       por semana e guardados no Room;</li>
 *   <li>OpenStreetMap: uma pesquisa semanal pela área do concelho; completa a EGF
 *       com roupa, pilhas e máquinas de depósito;</li>
 *   <li>Comunidade: ecopontos adicionados pelos munícipes (Firestore, tempo real).</li>
 * </ol>
 * O mapa mostra só o que está na zona visível, lido da base de dados local.
 * Rede e disco correm num ExecutorService; a interface recebe tudo por LiveData.
 */
public class MapViewModel extends AndroidViewModel {

    private static final long VALIDADE_MS = TimeUnit.DAYS.toMillis(7);
    // "_covilha": versão dos dados só com o concelho (obriga a nova descarga).
    // "_v2": passou a incluir o contentor do lixo comum (obriga a nova descarga).
    private static final String PREF_EGF = "egf_atualizado_em_covilha_v2";
    private static final String PREF_OSM = "osm_atualizado_em_covilha_v5";

    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final EcopontoRepository repo;
    private final ComunidadeRepository comunidade = new ComunidadeRepository();
    private final SharedPreferences prefs;
    private ListenerRegistration registoComunidade;
    /** Limite do concelho da Covilhã: só se mostram ecopontos lá dentro. */
    public final AreaGeografica concelho;

    public final MutableLiveData<List<Ecoponto>> ecopontos = new MutableLiveData<>(new ArrayList<>());
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> mensagem = new MutableLiveData<>();
    public final MutableLiveData<Rota> rota = new MutableLiveData<>();

    // Acedidos só na thread principal.
    private List<Ecoponto> naZona = new ArrayList<>();
    private final Map<Long, Ecoponto> daComunidade = new LinkedHashMap<>();
    private double[] areaAtual; // minLat, maxLat, minLon, maxLon
    private int consultaAtual;
    private int pedidosEmCurso;
    public boolean dicaMostrada;
    /** Ecopontos onde já se ganhou pontos hoje (para desativar o botão). */
    public final java.util.Set<String> visitadosHoje = new java.util.HashSet<>();

    public MapViewModel(@NonNull Application app) {
        super(app);
        repo = new EcopontoRepository(app);
        concelho = Concelho.area(app);
        prefs = app.getSharedPreferences("ecopontos", Application.MODE_PRIVATE);
        if (!FirebaseApp.getApps(app).isEmpty()) {
            registoComunidade = comunidade.ouvir(lista -> {
                daComunidade.clear();
                for (Ecoponto e : lista) {
                    if (concelho.contem(e.lat, e.lon)) daComunidade.put(e.id, e);
                }
                publicar();
            });
        }
        atualizarEgfSePreciso();
        atualizarOsmSePreciso();
    }

    private void publicar() {
        List<Ecoponto> todos = new ArrayList<>(naZona);
        todos.addAll(daComunidade.values());
        ecopontos.setValue(todos);
    }

    private void avisar(String texto) {
        mensagem.setValue(new Evento<>(texto));
    }

    private String texto(int id) {
        return getApplication().getString(id);
    }

    private void ocupado(int delta) {
        pedidosEmCurso += delta;
        aCarregar.setValue(pedidosEmCurso > 0);
    }

    /**
     * Volta à thread principal. Se o ViewModel já foi destruído entretanto (ex.: saiu
     * do mapa enquanto a rede respondia), o resultado é ignorado: o executor já está
     * desligado e usá-lo outra vez fazia a app ir abaixo (RejectedExecutionException).
     */
    private void naPrincipal(Runnable r) {
        ContextCompat.getMainExecutor(getApplication()).execute(() -> {
            if (!executor.isShutdown()) r.run();
        });
    }

    // ------------------------------------------------------- dados oficiais EGF

    private void atualizarEgfSePreciso() {
        long ultima = prefs.getLong(PREF_EGF, 0);
        if (System.currentTimeMillis() - ultima < VALIDADE_MS) return;
        ocupado(+1);
        executor.execute(() -> {
            boolean tinha = repo.temDadosEgf();
            try {
                int n = repo.atualizarEgf();
                prefs.edit().putLong(PREF_EGF, System.currentTimeMillis()).apply();
                naPrincipal(() -> {
                    if (!tinha) {
                        avisar(getApplication().getResources().getQuantityString(
                                R.plurals.mapa_oficiais_carregados, n, n));
                    }
                    ocupado(-1);
                    reconsultar();
                });
            } catch (IOException | RuntimeException e) {
                naPrincipal(() -> {
                    if (!tinha) {
                        avisar(texto(R.string.mapa_sem_oficiais));
                    }
                    ocupado(-1);
                });
            }
        });
    }

    // ------------------------------------------------------------ zona visível

    /** O mapa parou: mostra os ecopontos desta área (lidos do Room). */
    public void areaVisivel(double minLat, double maxLat, double minLon, double maxLon) {
        // Margem de 30 % para não haver "buracos" ao arrastar um pouco.
        double mLat = (maxLat - minLat) * 0.3, mLon = (maxLon - minLon) * 0.3;
        areaAtual = new double[]{minLat - mLat, maxLat + mLat, minLon - mLon, maxLon + mLon};
        reconsultar();
    }

    private void reconsultar() {
        if (areaAtual == null) return;
        final double[] a = areaAtual;
        final int consulta = ++consultaAtual;
        executor.execute(() -> {
            List<Ecoponto> lista = FusaoEcopontos.fundir(repo.naArea(a[0], a[1], a[2], a[3]));
            naPrincipal(() -> {
                if (consulta != consultaAtual) return; // já há uma consulta mais recente
                naZona = lista;
                publicar();
            });
        });
    }

    // ----------------------------------------------------------- OpenStreetMap

    /**
     * Uma vez por semana, pesquisa no OpenStreetMap todos os locais de
     * reciclagem do concelho (completa a EGF com roupa, pilhas, máquinas…).
     */
    private void atualizarOsmSePreciso() {
        long ultima = prefs.getLong(PREF_OSM, 0);
        if (System.currentTimeMillis() - ultima < VALIDADE_MS) return;
        ocupado(+1);
        executor.execute(() -> {
            try {
                repo.atualizarOsm();
                prefs.edit().putLong(PREF_OSM, System.currentTimeMillis()).apply();
                naPrincipal(() -> {
                    ocupado(-1);
                    reconsultar();
                });
            } catch (IOException | RuntimeException e) {
                naPrincipal(() -> ocupado(-1)); // tenta outra vez na próxima abertura
            }
        });
    }

    // ------------------------------------------------------------ mais próximo

    public interface Resultado<T> {
        void entregar(T valor);
    }

    /**
     * Ecoponto do concelho mais próximo da posição do utilizador, com o
     * material do filtro (null = qualquer). Procura em toda a base de dados
     * local (só tem o concelho), e não só na parte do mapa visível no ecrã.
     */
    public void procurarMaisProximo(double lat, double lon, String material,
                                    Resultado<Ecoponto> resultado) {
        final List<Ecoponto> daCom = new ArrayList<>(daComunidade.values());
        executor.execute(() -> {
            List<Ecoponto> candidatos = new ArrayList<>(FusaoEcopontos.fundir(
                    repo.naArea(concelho.minLat, concelho.maxLat, concelho.minLon, concelho.maxLon)));
            candidatos.addAll(daCom);
            Ecoponto melhor = null;
            double melhorDist = Double.MAX_VALUE;
            for (Ecoponto e : candidatos) {
                if (material != null && (e.tipos == null || !e.tipos.contains(material))) continue;
                double d = Distancia.metros(lat, lon, e.lat, e.lon);
                if (d < melhorDist) {
                    melhorDist = d;
                    melhor = e;
                }
            }
            final Ecoponto r = melhor;
            naPrincipal(() -> resultado.entregar(r));
        });
    }

    // --------------------------------------------------------------- comunidade

    public void adicionarEcoponto(String nome, double lat, double lon, String tipos) {
        if (!concelho.contem(lat, lon)) {
            avisar(texto(R.string.mapa_so_concelho));
            return;
        }
        ocupado(+1);
        comunidade.adicionar(nome, lat, lon, tipos, (v, erro) -> {
            ocupado(-1);
            avisar(erro == null ? texto(R.string.mapa_ecoponto_adicionado)
                    : getApplication().getString(R.string.mapa_ecoponto_falhou, erro));
        });
    }

    // -------------------------------------------------------------------- rota

    public void calcularRota(double latDe, double lonDe, Ecoponto destino) {
        ocupado(+1);
        executor.execute(() -> {
            try {
                Rota r = repo.rota(latDe, lonDe, destino.lat, destino.lon);
                naPrincipal(() -> {
                    rota.setValue(r);
                    ocupado(-1);
                });
            } catch (IOException e) {
                naPrincipal(() -> {
                    avisar(texto(R.string.mapa_rota_falhou));
                    ocupado(-1);
                });
            }
        });
    }

    @Override
    protected void onCleared() {
        if (registoComunidade != null) registoComunidade.remove();
        executor.shutdownNow();
    }
}
