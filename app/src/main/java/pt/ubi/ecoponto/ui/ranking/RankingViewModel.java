package pt.ubi.ecoponto.ui.ranking;

import android.app.Application;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Classificado;
import pt.ubi.ecoponto.data.repo.GestaoRepository;
import pt.ubi.ecoponto.data.repo.EspelhoRanking;
import pt.ubi.ecoponto.data.repo.PedidosRepository;
import pt.ubi.ecoponto.data.repo.PerfilRepository;
import pt.ubi.ecoponto.data.repo.RankingRepository;
import pt.ubi.ecoponto.data.repo.RankingRepository.Periodo;
import pt.ubi.ecoponto.ui.common.Evento;
import pt.ubi.ecoponto.util.Classificacao;

/**
 * Estado do ranking. Sobrevive à rotação e guarda cada combinação de período e
 * âmbito durante {@link #VALIDADE_MS}, para trocar de separador sem voltar a ler.
 * Quando os pontos do próprio mudam (ex.: acabou de visitar um ecoponto), a cache
 * é descartada e a classificação volta a ser pedida.
 */
public class RankingViewModel extends AndroidViewModel {

    /** Tempo durante o qual uma classificação já lida é reutilizada. */
    static final long VALIDADE_MS = 60_000L;

    /** O que o cartão "A tua posição" mostra. */
    public static final class MinhaPosicao {
        public final boolean oculto;
        /** Pontos no período (0 = ainda não pontuou). */
        public final long pontos;
        /** Posição (0 = ainda a contar ou sem rede). */
        public final long posicao;
        /** Quantas pessoas pontuaram no período (0 = desconhecido). */
        public final long total;
        /** Pontos que faltam para subir, ou null se está em 1.º. */
        @Nullable public final Classificacao.Objetivo objetivo;

        MinhaPosicao(boolean oculto, long pontos, long posicao, long total,
                     @Nullable Classificacao.Objetivo objetivo) {
            this.oculto = oculto;
            this.pontos = pontos;
            this.posicao = posicao;
            this.total = total;
            this.objetivo = objetivo;
        }
    }

    private static final class Resultado {
        final List<Classificado> lista;
        final long lidoEm = System.currentTimeMillis();
        @Nullable MinhaPosicao minha;

        Resultado(List<Classificado> lista) {
            this.lista = lista;
        }

        boolean valido() {
            return System.currentTimeMillis() - lidoEm < VALIDADE_MS;
        }
    }

    private final RankingRepository repo = new RankingRepository();
    private final PerfilRepository perfis = new PerfilRepository();
    private final Map<String, Resultado> cache = new HashMap<>();
    private final boolean convidado;
    @Nullable private final ListenerRegistration registoPerfil;
    /** Quando a rede volta, troca a lista guardada pela do servidor. */
    private final ConnectivityManager.NetworkCallback redeVoltou = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onAvailable(@NonNull android.net.Network n) {
            androidx.core.content.ContextCompat.getMainExecutor(getApplication()).execute(() -> {
                if (Boolean.TRUE.equals(semRede.getValue()) && periodo != null) pedir();
            });
        }
    };

    /** Perfil do próprio (null = convidado ou perfil ainda por criar). */
    @Nullable private DocumentSnapshot perfil;
    private boolean perfilLido;
    /** Pontos, privacidade e freguesia do último perfil: se mudarem, recarrega. */
    @Nullable private String assinatura;
    private boolean sincronizado;
    /** Período pedido pelo ecrã (null = ainda nenhum). */
    @Nullable private Periodo periodo;

    public final MutableLiveData<List<Classificado>> lista = new MutableLiveData<>();
    /** null = convidado (não tem posição). */
    public final MutableLiveData<MinhaPosicao> minha = new MutableLiveData<>();
    public final MutableLiveData<Boolean> aCarregar = new MutableLiveData<>(false);
    public final MutableLiveData<Evento<String>> erro = new MutableLiveData<>();
    /** true = sem rede: a lista é a última guardada no telemóvel (pode estar desatualizada). */
    public final MutableLiveData<Boolean> semRede = new MutableLiveData<>(false);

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

    public RankingViewModel(@NonNull Application app) {
        super(app);
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        convidado = u == null || u.isAnonymous();
        if (convidado) {
            perfilLido = true;
            registoPerfil = null;
        } else {
            registoPerfil = perfis.ouvirPerfil((doc, e) -> aoMudarPerfil(doc));
            new GestaoRepository().souGestor((sim, e) -> gestor.setValue(Boolean.TRUE.equals(sim)));
        }
        ConnectivityManager cm = app.getSystemService(ConnectivityManager.class);
        if (cm != null) cm.registerDefaultNetworkCallback(redeVoltou);
    }

    @Override
    protected void onCleared() {
        if (registoPerfil != null) registoPerfil.remove();
        ConnectivityManager cm = getApplication().getSystemService(ConnectivityManager.class);
        if (cm != null) cm.unregisterNetworkCallback(redeVoltou);
    }

    private void aoMudarPerfil(@Nullable DocumentSnapshot doc) {
        perfil = doc != null && doc.exists() ? doc : null;
        perfilLido = true;
        oculto.setValue(EspelhoRanking.ocultoNoRanking(perfil));
        String f = perfil == null ? null : perfil.getString("freguesia");
        if (f != null && !f.equals(freguesia.getValue())) freguesia.setValue(f);

        String nova = assinatura(perfil);
        if (nova.equals(assinatura)) return; // ex.: só mudou o streak
        assinatura = nova;
        cache.clear();
        if (periodo != null) pedir();
    }

    private static String assinatura(@Nullable DocumentSnapshot s) {
        if (s == null) return "";
        return s.get("pontos") + "|" + s.get("semana") + "|" + s.get("pontosSemana") + "|"
                + s.get("mes") + "|" + s.get("pontosMes") + "|"
                + EspelhoRanking.ocultoNoRanking(s) + "|" + s.get("freguesia");
    }

    @Nullable
    private String ambito() {
        return Boolean.TRUE.equals(soFreguesia.getValue()) ? freguesia.getValue() : null;
    }

    private String chave() {
        return periodo + "|" + ambito();
    }

    /** @param forcar true para ignorar a cache (botão de atualizar) */
    public void carregar(Periodo p, boolean forcar) {
        periodo = p;
        Resultado r = cache.get(chave());
        if (!forcar && r != null && r.valido()) {
            aCarregar.setValue(false);
            lista.setValue(r.lista);
            if (r.minha != null || convidado) minha.setValue(r.minha);
            else pedirPosicao(chave(), r, false);
            return;
        }
        if (!perfilLido) {
            aCarregar.setValue(true); // o primeiro perfil que chegar faz o pedido
            return;
        }
        pedir();
    }

    /** Alterna entre todo o concelho e a freguesia do utilizador. */
    public void filtrarFreguesia(boolean sim) {
        if (sim == Boolean.TRUE.equals(soFreguesia.getValue())) return;
        soFreguesia.setValue(sim);
        if (periodo != null) carregar(periodo, false);
    }

    private boolean temRede() {
        ConnectivityManager cm = getApplication().getSystemService(ConnectivityManager.class);
        NetworkCapabilities c = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    private void pedir() {
        aCarregar.setValue(true);
        if (!temRede()) {
            // Sem rede: nem sincronização (uma transação ficava à espera) nem contagens.
            pedirLista(true);
        } else if (!convidado && !sincronizado && perfil != null) {
            // Garante a própria entrada (se o arranque falhou). Só escreve se for preciso.
            sincronizado = true;
            repo.sincronizarRanking((v, e) -> pedirLista(false));
        } else {
            pedirLista(false);
        }
    }

    private void pedirLista(boolean offline) {
        final String pedido = chave();
        final Periodo p = periodo;
        repo.ranking(p, ambito(), offline, (l, e) -> {
            if (!pedido.equals(chave())) return; // resposta atrasada de outro separador
            aCarregar.setValue(false);
            semRede.setValue(offline);
            if (e != null) {
                if (offline) {
                    lista.setValue(java.util.Collections.emptyList()); // nada guardado
                } else {
                    erro.setValue(new Evento<>(e));
                }
                return;
            }
            Resultado r = new Resultado(l);
            // O que veio da cache não fica guardado como resposta válida: com rede, pede-se outra vez.
            if (!offline) cache.put(pedido, r);
            lista.setValue(l);
            pedirPosicao(pedido, r, offline);
        });
    }

    /** Posição do próprio: da lista, se estiver no top; contada no servidor, se não. */
    private void pedirPosicao(String pedido, Resultado r, boolean offline) {
        if (convidado) {
            minha.setValue(null);
            return;
        }
        if (perfil == null || EspelhoRanking.ocultoNoRanking(perfil)) {
            r.minha = new MinhaPosicao(perfil != null, 0, 0, 0, null);
            minha.setValue(r.minha);
            return;
        }
        Periodo p = periodo;
        long meus = RankingRepository.pontosNoPeriodo(perfil, p, System.currentTimeMillis());
        long[] pts = new long[r.lista.size()];
        long naLista = 0;
        for (int i = 0; i < pts.length; i++) {
            Classificado c = r.lista.get(i);
            pts[i] = c.pontos;
            if (c.eu) naLista = c.posicao;
        }
        if (meus <= 0) {
            r.minha = new MinhaPosicao(false, 0, 0, 0, null);
            minha.setValue(r.minha);
            return;
        }
        Classificacao.Objetivo objetivo = Classificacao.objetivo(pts, meus);
        // Enquanto conta, mostra o que já se sabe (a posição, se está no top).
        minha.setValue(new MinhaPosicao(false, meus, naLista, 0, objetivo));
        if (offline) return; // a contagem é feita no servidor
        repo.posicao(p, ambito(), meus, (v, e) -> {
            if (!pedido.equals(chave())) return;
            if (v == null) return; // sem rede: fica o que já se sabia
            r.minha = new MinhaPosicao(false, meus, v[0], v[1], objetivo);
            minha.setValue(r.minha);
        });
    }

    /** Gestor: repõe "Munícipe" no nome denunciado. */
    public void reporNome(String uid) {
        new GestaoRepository().reporNome(uid, (v, e) -> {
            aviso.setValue(new Evento<>(e == null ? getApplication().getString(R.string.ranking_nome_reposto) : e));
            if (e == null && periodo != null) {
                cache.clear();
                carregar(periodo, true);
            }
        });
    }

    /** Munícipe: denuncia um nome impróprio à Câmara (fica na lista da gestão). */
    public void denunciarNome(String uid, String nome) {
        new PedidosRepository().denunciarNome(uid, nome, (nova, e) -> aviso.setValue(new Evento<>(e != null ? e
                : Boolean.TRUE.equals(nova) ? getApplication().getString(R.string.ranking_denuncia_ok)
                : getApplication().getString(R.string.ranking_denuncia_repetida))));
    }

    /**
     * Liga/desliga a presença no ranking. A classificação volta a ser pedida
     * sozinha quando o perfil muda (ver {@link #aoMudarPerfil}).
     */
    public void definirOculto(boolean sim) {
        aGuardar.setValue(true);
        perfis.definirOcultoRanking(sim, (v, e) -> {
            aGuardar.setValue(false);
            if (e != null) {
                erroPrivacidade.setValue(new Evento<>(e));
                oculto.setValue(oculto.getValue()); // repõe o interruptor
            }
        });
    }
}
