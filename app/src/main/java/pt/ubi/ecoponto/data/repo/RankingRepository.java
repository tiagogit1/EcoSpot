package pt.ubi.ecoponto.data.repo;

import com.google.firebase.firestore.AggregateQuerySnapshot;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import pt.ubi.ecoponto.data.model.Classificado;
import pt.ubi.ecoponto.util.Classificacao;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Ranking: top do período (semana, mês ou desde sempre), no concelho ou na
 * freguesia, e a posição do próprio.
 *
 * Ordenado e limitado no servidor (índices em firestore.indexes.json): cada
 * consulta lê no máximo {@value Classificacao#TOP} documentos, por muitos
 * participantes que haja. A posição de quem fica fora do top é uma contagem
 * (count()), que custa uma leitura por cada 1000 entradas em vez de as descarregar.
 */
public class RankingRepository extends RepositorioNuvem {

    public enum Periodo {SEMANA, MES, GERAL}

    /**
     * Garante que a entrada pública no ranking está igual ao perfil. Chamado ao
     * abrir o ranking, para quem falhou a sincronização no arranque não ficar de fora.
     */
    public void sincronizarRanking(Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (!s.exists() || s.getLong("versao") == null) return null;
                    espelharSeDiferente(t, s, t.get(rankingRef()), new HashMap<>());
                    return null;
                })
                .addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Campo dos pontos de cada período. */
    public static String campoPontos(Periodo p) {
        return p == Periodo.SEMANA ? "pontosSemana" : p == Periodo.MES ? "pontosMes" : "pontos";
    }

    /**
     * Pontos de um perfil (ou entrada do ranking) no período atual: os da semana e do
     * mês só contam se forem da semana e do mês correntes.
     */
    public static long pontosNoPeriodo(DocumentSnapshot s, Periodo p, long agora) {
        if (s == null || !s.exists()) return 0;
        if (p == Periodo.SEMANA && num(s, "semana") != Gamification.semana(agora)) return 0;
        if (p == Periodo.MES && num(s, "mes") != Gamification.mes(agora)) return 0;
        return num(s, campoPontos(p));
    }

    /** Quem conta no período e no âmbito escolhidos, do maior para o menor. */
    private Query classificacao(Periodo p, String freguesia, long agora, long acimaDe) {
        Query q = db.collection("ranking");
        if (freguesia != null) q = q.whereEqualTo("freguesia", freguesia);
        if (p == Periodo.SEMANA) q = q.whereEqualTo("semana", Gamification.semana(agora));
        else if (p == Periodo.MES) q = q.whereEqualTo("mes", Gamification.mes(agora));
        String c = campoPontos(p);
        return q.whereGreaterThan(c, acimaDe).orderBy(c, Query.Direction.DESCENDING);
    }

    /**
     * Top {@value Classificacao#TOP} do período.
     *
     * @param freguesia null = todo o concelho; senão só quem escolheu essa freguesia
     * @param semRede   true = lê só o que está guardado no telemóvel (resposta imediata,
     *                  em vez de esperar que o pedido ao servidor desista)
     */
    public void ranking(Periodo periodo, String freguesia, boolean semRede,
                        Callback<List<Classificado>> cb) {
        long agora = System.currentTimeMillis();
        String c = campoPontos(periodo);
        String eu = uid();
        classificacao(periodo, freguesia, agora, 0).limit(Classificacao.TOP)
                .get(semRede ? Source.CACHE : Source.DEFAULT)
                .addOnSuccessListener(res -> {
                    List<DocumentSnapshot> docs = res.getDocuments();
                    long[] pts = new long[docs.size()];
                    for (int i = 0; i < pts.length; i++) pts[i] = num(docs.get(i), c);
                    int[] pos = Classificacao.posicoes(pts);
                    List<Classificado> lista = new ArrayList<>();
                    for (int i = 0; i < pts.length; i++) {
                        DocumentSnapshot d = docs.get(i);
                        String nome = d.getString("nome");
                        lista.add(new Classificado(d.getId(), nome == null ? PerfilRepository.NOME_OMISSAO : nome,
                                Gamification.nivel(num(d, "pontos")).nome, pts[i], pos[i],
                                d.getId().equals(eu)));
                    }
                    cb.onResult(lista, null);
                })
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /**
     * Posição de quem tem {@code meus} pontos e quantas pessoas pontuaram, com duas
     * contagens no servidor (não descarrega a classificação).
     *
     * @param cb recebe {posição, total}
     */
    public void posicao(Periodo periodo, String freguesia, long meus, Callback<long[]> cb) {
        long agora = System.currentTimeMillis();
        com.google.android.gms.tasks.Task<AggregateQuerySnapshot> acima =
                classificacao(periodo, freguesia, agora, meus).count().get(AggregateSource.SERVER);
        com.google.android.gms.tasks.Task<AggregateQuerySnapshot> total =
                classificacao(periodo, freguesia, agora, 0).count().get(AggregateSource.SERVER);
        com.google.android.gms.tasks.Tasks.whenAllSuccess(acima, total)
                .addOnSuccessListener(r -> cb.onResult(new long[]{
                        acima.getResult().getCount() + 1, total.getResult().getCount()}, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }
}
