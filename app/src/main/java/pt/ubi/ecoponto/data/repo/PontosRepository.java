package pt.ubi.ecoponto.data.repo;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Pontos: +20 por visita a um ecoponto e +10 por reporte resolvido pela Câmara.
 * A app prepara exatamente as alterações que o servidor (firestore.rules) aceita:
 * valores fixos, limites diários e o registo que justifica os pontos na mesma
 * transação. O dia, a semana e o mês usam as mesmas fórmulas das regras.
 */
public class PontosRepository extends RepositorioNuvem {

    /**
     * Prepara a soma de pontos: total, semana e mês correntes, e os contadores do
     * dia (que voltam a zero quando o dia muda). Tem de bater certo com somaPontos()
     * nas regras do Firestore.
     */
    private static Map<String, Object> somaPontos(DocumentSnapshot s, int n, long agora,
                                                  int maisVisitas, int maisReportes) {
        long hoje = Gamification.dia(agora);
        long semana = Gamification.semana(agora);
        long mes = Gamification.mes(agora);
        boolean mesmoDia = s.getLong("dia") != null && s.getLong("dia") == hoje;
        boolean mesmaSemana = s.getLong("semana") != null && s.getLong("semana") == semana;
        boolean mesmoMes = s.getLong("mes") != null && s.getLong("mes") == mes;

        Map<String, Object> d = new HashMap<>();
        d.put("pontos", num(s, "pontos") + n);
        d.put("semana", semana);
        d.put("pontosSemana", (mesmaSemana ? num(s, "pontosSemana") : 0) + n);
        d.put("mes", mes);
        d.put("pontosMes", (mesmoMes ? num(s, "pontosMes") : 0) + n);
        d.put("dia", hoje);
        d.put("visitasHoje", (mesmoDia ? num(s, "visitasHoje") : 0) + maisVisitas);
        d.put("reportesHoje", (mesmoDia ? num(s, "reportesHoje") : 0) + maisReportes);
        return d;
    }

    private static long contadorHoje(DocumentSnapshot s, String campo, long hoje) {
        Long dia = s.getLong("dia");
        return dia != null && dia == hoje ? num(s, campo) : 0;
    }

    /**
     * Visita a um ecoponto: +20 pontos, no máximo uma vez por ecoponto por dia e
     * {@value Gamification#MAX_VISITAS_DIA} visitas por dia. O registo da visita e
     * os pontos são escritos juntos, numa transação (o servidor exige as duas coisas).
     */
    public void checkin(Ecoponto e, double lat, double lng, Callback<Void> cb) {
        if (e.soLixoComum() || EcopontoRepository.LIXO_COMUM.equals(e.tipos)) {
            cb.onResult(null, "Contentores do lixo comum não dão pontos.");
            return;
        }
        if (e.comunidade || e.id <= 0) {
            cb.onResult(null, "Ecopontos adicionados pela comunidade não dão pontos.");
            return;
        }
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (s.getLong("versao") == null) throw recusa("Perfil a ser preparado. Tenta outra vez.");
                    long agora = System.currentTimeMillis();
                    long hoje = Gamification.dia(agora);
                    if (contadorHoje(s, "visitasHoje", hoje) >= Gamification.MAX_VISITAS_DIA) {
                        throw recusa("Já fizeste " + Gamification.MAX_VISITAS_DIA
                                + " visitas com pontos hoje. Volta amanhã!");
                    }
                    String id = e.id + "_" + hoje;
                    DocumentReference visita = ref.collection("checkins").document(id);
                    if (t.get(visita).exists()) {
                        throw recusa("Já ganhaste pontos neste ecoponto hoje. Volta amanhã!");
                    }
                    Map<String, Object> v = new HashMap<>();
                    v.put("ecopontoId", e.id);
                    v.put("nome", e.nome);
                    v.put("dia", hoje);
                    v.put("lat", lat);
                    v.put("lng", lng);
                    v.put("criadoEm", FieldValue.serverTimestamp());
                    t.set(visita, v);

                    Map<String, Object> d = somaPontos(s, Gamification.PONTOS_CHECKIN, agora, 1, 0);
                    d.put("ultimaVisita", id);
                    t.update(ref, d);
                    espelhar(t, s, d);
                    return null;
                }).addOnSuccessListener(x -> cb.onResult(null, null))
                .addOnFailureListener(ex -> cb.onResult(null, mensagem(ex)));
    }

    // Partilhados por todas as instâncias: o MainActivity (no arranque) e o perfil
    // (quando a Câmara resolve um reporte) pedem os prémios sem se atropelarem.
    private static boolean aReclamar;

    /** Reportes já tratados nesta sessão (premiados agora ou antes): não se pedem outra vez. */
    private static final java.util.Set<String> TRATADOS = new java.util.HashSet<>();

    /**
     * Dá os +10 pontos dos reportes que a Câmara já resolveu e que ainda não foram
     * premiados (no máximo {@value Gamification#MAX_REPORTES_PONTOS_DIA} por dia).
     * Cada prémio é um documento reports/{id}/premio/p, que só pode existir uma vez.
     * Usado no arranque: lê os reportes resolvidos do utilizador.
     *
     * @param cb recebe o número de reportes premiados agora
     */
    public void reclamarPremiosReportes(Callback<Integer> cb) {
        if (aReclamar) return;
        aReclamar = true;
        db.collection("reports").whereEqualTo("uid", uid())
                .whereEqualTo("estado", "Resolvido").get()
                .addOnSuccessListener(q -> {
                    List<String> ids = new ArrayList<>();
                    for (DocumentSnapshot d : q.getDocuments()) {
                        // Denunciar nomes não dá pontos (senão era uma forma de os ganhar).
                        if (!PedidosRepository.TIPO_DENUNCIA_NOME.equals(d.getString("tipo"))) ids.add(d.getId());
                    }
                    premiar(porTratar(ids), 0, 0, cb);
                })
                .addOnFailureListener(e -> {
                    aReclamar = false;
                    cb.onResult(0, mensagem(e));
                });
    }

    /**
     * Como {@link #reclamarPremiosReportes}, mas com os reportes resolvidos que o
     * perfil já tem (vindos do ouvinte em tempo real): não volta a ler nada e só
     * abre transações para os que ainda não foram tratados.
     */
    public void reclamarPremios(List<String> idsResolvidos, Callback<Integer> cb) {
        List<String> ids = porTratar(idsResolvidos);
        if (ids.isEmpty() || aReclamar) return;
        aReclamar = true;
        premiar(ids, 0, 0, cb);
    }

    private List<String> porTratar(List<String> ids) {
        List<String> r = new ArrayList<>();
        for (String id : ids) if (!TRATADOS.contains(uid() + "/" + id)) r.add(id);
        return r;
    }

    private static final int PREMIADO = 1, JA_TINHA = 0, LIMITE_DO_DIA = -1;

    /** Um reporte de cada vez (transações em sequência), para não haver conflitos. */
    private void premiar(List<String> ids, int i, int premiados, Callback<Integer> cb) {
        if (i >= ids.size()) {
            aReclamar = false;
            cb.onResult(premiados, null);
            return;
        }
        String id = ids.get(i);
        String eu = uid();
        DocumentReference ref = userRef();
        DocumentReference premio = db.collection("reports").document(id)
                .collection("premio").document("p");
        db.runTransaction(t -> {
                    if (t.get(premio).exists()) return JA_TINHA;
                    DocumentSnapshot s = t.get(ref);
                    long agora = System.currentTimeMillis();
                    if (s.getLong("versao") == null || contadorHoje(s, "reportesHoje",
                            Gamification.dia(agora)) >= Gamification.MAX_REPORTES_PONTOS_DIA) {
                        return LIMITE_DO_DIA; // fica para amanhã
                    }
                    Map<String, Object> pr = new HashMap<>();
                    pr.put("criadoEm", FieldValue.serverTimestamp());
                    t.set(premio, pr);
                    Map<String, Object> d = somaPontos(s, Gamification.PONTOS_REPORT, agora, 0, 1);
                    d.put("ultimoReport", id);
                    t.update(ref, d);
                    espelhar(t, s, d);
                    return PREMIADO;
                })
                .addOnSuccessListener(r -> {
                    if (r != LIMITE_DO_DIA) TRATADOS.add(eu + "/" + id);
                    premiar(ids, i + 1, premiados + (r == PREMIADO ? 1 : 0), cb);
                })
                .addOnFailureListener(e -> premiar(ids, i + 1, premiados, cb));
    }
}
