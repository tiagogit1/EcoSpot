package pt.ubi.ecoponto.data.repo;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Dados na nuvem (Cloud Firestore): perfil, pontos, streak, reportes, ranking e
 * pedidos de recolha. Tudo fica associado ao utilizador autenticado, por isso
 * sobrevive à troca de telemóvel.
 *
 * Estrutura:
 *   users/{uid}                 nome, versao, pontos, semana, pontosSemana, mes, pontosMes,
 *                               dia, visitasHoje, reportesHoje, streak, ultimoDia
 *   users/{uid}/checkins/{id}   id = "ecopontoId_dia": um por ecoponto e por dia
 *   ranking/{uid}               nome, pontos, semana, pontosSemana, mes, pontosMes
 *                               (cópia pública do perfil; users/{uid} só é lido pelo dono)
 *   reports/{id}                uid, tipo, descricao, lat, lng, estado, criadoEm
 *   reports/{id}/foto/imagem    base64 (fotografia à parte, para a lista do gestor ser leve)
 *   reports/{id}/premio/p       criadoEm (os +10 pontos, dados uma vez depois de resolvido)
 *                               (+ resposta, atualizadoEm, escritos pelo gestor)
 *   recolhas/{id}               uid, tipo, descricao, morada, data, estado, criadoEm
 *                               (+ resposta, atualizadoEm, escritos pelo gestor)
 */
public class UserRepository {

    public interface Callback<T> {
        /** erro == null significa sucesso. Chamado na thread principal. */
        void onResult(T valor, String erro);
    }

    public enum Periodo {SEMANA, MES, GERAL}

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();

    private String uid() {
        FirebaseUser u = auth.getCurrentUser();
        return u == null ? "" : u.getUid();
    }

    private DocumentReference userRef() {
        return db.collection("users").document(uid());
    }

    /** Documento público do ranking: só nome e pontos (o perfil completo é privado). */
    private DocumentReference rankingRef() {
        return db.collection("ranking").document(uid());
    }

    private static final String[] CAMPOS_PUBLICOS =
            {"nome", "pontos", "semana", "pontosSemana", "mes", "pontosMes", "freguesia"};

    /** Cópia pública do perfil para o ranking: valores novos, ou os atuais se não mudaram. */
    private static Map<String, Object> espelho(DocumentSnapshot s, Map<String, Object> novo) {
        Map<String, Object> r = new HashMap<>();
        for (String c : CAMPOS_PUBLICOS) {
            Object v = novo.containsKey(c) ? novo.get(c) : s.get(c);
            if (v != null) r.put(c, v); // a freguesia é opcional
        }
        return r;
    }

    /** O utilizador escolheu não aparecer no ranking público. */
    public static boolean ocultoNoRanking(DocumentSnapshot s) {
        return s != null && Boolean.TRUE.equals(s.getBoolean("ocultoRanking"));
    }

    /** Atualiza a entrada do ranking, exceto para quem escolheu ficar oculto. */
    private void espelhar(Transaction t, DocumentSnapshot s, Map<String, Object> novo) {
        if (ocultoNoRanking(s)) return;
        t.set(rankingRef(), espelho(s, novo));
    }

    private static long num(DocumentSnapshot s, String campo) {
        Long v = s.getLong(campo);
        return v == null ? 0 : v;
    }

    /** Mensagem clara para o utilizador, em vez do erro técnico do Firebase. */
    private static String mensagem(Exception e) {
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code c = ((FirebaseFirestoreException) e).getCode();
            if (c == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
                if (u != null && !u.isAnonymous() && !u.isEmailVerified()) {
                    return "Confirma primeiro o teu email (abre o link que te enviámos) e tenta outra vez.";
                }
                return "O servidor recusou a operação. Confirma que a data e a hora do "
                        + "telemóvel estão certas e tenta outra vez.";
            }
            if (c == FirebaseFirestoreException.Code.UNAVAILABLE) {
                return "Sem ligação ao servidor. Tenta outra vez quando tiveres rede.";
            }
            if (c == FirebaseFirestoreException.Code.ABORTED && e.getMessage() != null) {
                return e.getMessage(); // mensagens nossas, lançadas dentro das transações
            }
        }
        return e.getMessage() == null ? "Erro desconhecido" : e.getMessage();
    }

    private static FirebaseFirestoreException recusa(String texto) {
        return new FirebaseFirestoreException(texto, FirebaseFirestoreException.Code.ABORTED);
    }

    // ---------------------------------------------------------------- perfil
    //
    // O servidor (firestore.rules) só aceita alterações que respeitem as regras
    // do jogo; aqui a app prepara exatamente essas alterações. O dia, a semana e
    // o mês usam as mesmas fórmulas das regras (ver Gamification).

    private static Map<String, Object> perfilInicial(String nome, long pontos, long agora) {
        Map<String, Object> d = new HashMap<>();
        d.put("nome", nome);
        d.put("versao", 2);
        d.put("pontos", pontos);
        d.put("semana", Gamification.semana(agora));
        d.put("pontosSemana", 0);
        d.put("mes", Gamification.mes(agora));
        d.put("pontosMes", 0);
        d.put("dia", Gamification.dia(agora));
        d.put("visitasHoje", 0);
        d.put("reportesHoje", 0);
        d.put("streak", 1);
        d.put("ultimoDia", Gamification.dia(agora));
        return d;
    }

    /** Cria o perfil no primeiro login e atualiza o streak de dias consecutivos. */
    public void registarUsoDiario(String nome, Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    long agora = System.currentTimeMillis();
                    long hoje = Gamification.dia(agora);
                    if (!s.exists()) {
                        Map<String, Object> p = perfilInicial(nome, 0, agora);
                        t.set(ref, p);
                        espelhar(t, s, p);
                    } else if (s.getLong("versao") == null) {
                        String atual = s.getString("nome");
                        Map<String, Object> p = perfilInicial(atual == null || atual.isEmpty() ? nome : atual,
                                num(s, "pontos"), agora);
                        t.set(ref, p);
                        espelhar(t, s, p);
                    } else {
                        Long ultimo = s.getLong("ultimoDia");
                        Map<String, Object> d = new HashMap<>();
                        if (ultimo == null || ultimo != hoje) {
                            d.put("streak", Gamification.novoStreak(ultimo, hoje, num(s, "streak")));
                            d.put("ultimoDia", hoje);
                            t.update(ref, d);
                        }
                        // Sempre: garante que quem já tinha conta passa a aparecer no ranking.
                        espelhar(t, s, d);
                    }
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /**
    /** Nome público por omissão: nunca deriva do email (é um dado pessoal). */
    public static final String NOME_OMISSAO = pt.ubi.ecoponto.util.NomePublico.OMISSAO;

    /**
     * Versões antigas usavam a parte do email antes do @ como nome público no ranking.
     * Se o perfil ainda tem esse nome, troca-o por "Munícipe" (o utilizador pode
     * escolher outro nas Definições).
     */
    public void corrigirNomeDoEmail(Callback<Boolean> cb) {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null || u.getEmail() == null || u.getEmail().indexOf('@') < 1) {
            cb.onResult(false, null);
            return;
        }
        String prefixo = u.getEmail().substring(0, u.getEmail().indexOf('@'));
        userRef().get().addOnSuccessListener(s -> {
            if (!prefixo.equalsIgnoreCase(s.getString("nome"))) {
                cb.onResult(false, null);
                return;
            }
            mudarNome(NOME_OMISSAO, (v, e) -> cb.onResult(e == null, e));
        }).addOnFailureListener(e -> cb.onResult(false, mensagem(e)));
    }

    /**
     * Muda o nome público (perfil e ranking na mesma transação: as regras exigem
     * que o ranking seja cópia exata do perfil).
     */
    public void mudarNome(String nome, Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (!s.exists()) throw recusa("O perfil ainda não foi criado. Tenta outra vez.");
                    Map<String, Object> d = new HashMap<>();
                    d.put("nome", nome);
                    // O servidor só deixa mudar uma vez a cada 30 dias (voltar ao nome
                    // por omissão não conta) e guarda a data com o relógio dele.
                    if (!NOME_OMISSAO.equals(nome)) d.put("nomeAlteradoEm", FieldValue.serverTimestamp());
                    t.update(ref, d);
                    espelhar(t, s, d);
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /**
     * Aparecer ou não no ranking. Oculto: a entrada pública é apagada, por isso o
     * nome não aparece e não ocupa posição. Os pontos continuam no perfil e voltam
     * ao ranking se a opção for ligada outra vez.
     */
    public void definirOcultoRanking(boolean oculto, Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (!s.exists()) throw recusa("O perfil ainda não foi criado. Tenta outra vez.");
                    Map<String, Object> d = new HashMap<>();
                    d.put("ocultoRanking", oculto);
                    t.update(ref, d);
                    if (oculto) t.delete(rankingRef());
                    else t.set(rankingRef(), espelho(s, new HashMap<>()));
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Freguesia do utilizador (ranking por freguesia). */
    public void definirFreguesia(String freguesia, Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (!s.exists()) throw recusa("O perfil ainda não foi criado. Tenta outra vez.");
                    Map<String, Object> d = new HashMap<>();
                    d.put("freguesia", freguesia);
                    t.update(ref, d);
                    espelhar(t, s, d);
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    // ------------------------------------------------------------------ RGPD

    /**
     * Todos os dados guardados sobre o utilizador, em JSON (direito de acesso e
     * portabilidade). As fotografias dos reportes não vão no ficheiro (são grandes).
     */
    public void exportarDados(Callback<String> cb) {
        String eu = uid();
        com.google.android.gms.tasks.Task<DocumentSnapshot> perfil = userRef().get();
        com.google.android.gms.tasks.Task<QuerySnapshot> visitas = userRef().collection("checkins").get();
        com.google.android.gms.tasks.Task<QuerySnapshot> reportes =
                db.collection("reports").whereEqualTo("uid", eu).get();
        com.google.android.gms.tasks.Task<QuerySnapshot> recolhas =
                db.collection("recolhas").whereEqualTo("uid", eu).get();
        com.google.android.gms.tasks.Task<QuerySnapshot> ecopontos =
                db.collection("ecopontos_comunidade").whereEqualTo("uid", eu).get();
        com.google.android.gms.tasks.Tasks.whenAllSuccess(perfil, visitas, reportes, recolhas, ecopontos)
                .addOnSuccessListener(r -> {
                    try {
                        org.json.JSONObject j = new org.json.JSONObject();
                        FirebaseUser u = auth.getCurrentUser();
                        j.put("exportadoEm", new java.util.Date().toString());
                        j.put("conta", new org.json.JSONObject()
                                .put("uid", eu)
                                .put("email", u == null ? null : u.getEmail())
                                .put("emailConfirmado", u != null && u.isEmailVerified()));
                        j.put("perfil", json(perfil.getResult().getData()));
                        j.put("visitas", json(visitas.getResult()));
                        j.put("reportes", json(reportes.getResult()));
                        j.put("pedidosDeRecolha", json(recolhas.getResult()));
                        j.put("ecopontosAdicionados", json(ecopontos.getResult()));
                        cb.onResult(j.toString(2), null);
                    } catch (org.json.JSONException e) {
                        cb.onResult(null, e.getMessage());
                    }
                })
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    private static org.json.JSONArray json(QuerySnapshot q) throws org.json.JSONException {
        org.json.JSONArray a = new org.json.JSONArray();
        for (DocumentSnapshot d : q.getDocuments()) {
            org.json.JSONObject o = json(d.getData());
            o.put("id", d.getId());
            a.put(o);
        }
        return a;
    }

    private static org.json.JSONObject json(Map<String, Object> m) throws org.json.JSONException {
        org.json.JSONObject o = new org.json.JSONObject();
        if (m == null) return o;
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Object v = e.getValue();
            if (v instanceof Timestamp) v = ((Timestamp) v).toDate().toString();
            else if (v instanceof Map) {
                @SuppressWarnings("unchecked") Map<String, Object> mm = (Map<String, Object>) v;
                v = json(mm);
            }
            o.put(e.getKey(), v);
        }
        return o;
    }

    /**
     * Apaga todos os dados do utilizador na base de dados: perfil, visitas, entrada do
     * ranking, reportes (com fotografia e prémio), pedidos de recolha e ecopontos que
     * acrescentou. Não apaga a conta de autenticação (isso é feito a seguir, na app).
     */
    public void apagarDados(Callback<Void> cb) {
        String eu = uid();
        com.google.android.gms.tasks.Task<QuerySnapshot> visitas = userRef().collection("checkins").get();
        com.google.android.gms.tasks.Task<QuerySnapshot> reportes =
                db.collection("reports").whereEqualTo("uid", eu).get();
        com.google.android.gms.tasks.Task<QuerySnapshot> recolhas =
                db.collection("recolhas").whereEqualTo("uid", eu).get();
        com.google.android.gms.tasks.Task<QuerySnapshot> ecopontos =
                db.collection("ecopontos_comunidade").whereEqualTo("uid", eu).get();
        com.google.android.gms.tasks.Tasks.whenAllSuccess(visitas, reportes, recolhas, ecopontos)
                .onSuccessTask(r -> {
                    // Lotes de até 450 operações (o limite do Firestore é 500). O primeiro
                    // lote apaga o perfil: as regras só deixam apagar visitas sem perfil.
                    List<DocumentReference> apagar = new ArrayList<>();
                    apagar.add(userRef());
                    apagar.add(rankingRef());
                    for (DocumentSnapshot d : visitas.getResult()) apagar.add(d.getReference());
                    for (DocumentSnapshot d : reportes.getResult()) {
                        apagar.add(d.getReference().collection("foto").document("imagem"));
                        apagar.add(d.getReference().collection("premio").document("p"));
                        apagar.add(d.getReference());
                    }
                    for (DocumentSnapshot d : recolhas.getResult()) apagar.add(d.getReference());
                    for (DocumentSnapshot d : ecopontos.getResult()) apagar.add(d.getReference());
                    com.google.android.gms.tasks.Task<Void> cadeia = com.google.android.gms.tasks.Tasks.forResult(null);
                    for (int i = 0; i < apagar.size(); i += 450) {
                        final List<DocumentReference> lote = apagar.subList(i, Math.min(apagar.size(), i + 450));
                        cadeia = cadeia.onSuccessTask(x -> {
                            WriteBatch b = db.batch();
                            for (DocumentReference ref : lote) b.delete(ref);
                            return b.commit();
                        });
                    }
                    return cadeia;
                })
                .addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Atualizações em tempo real do perfil. Chamar remove() no registo devolvido. */
    public ListenerRegistration ouvirPerfil(EventListener<DocumentSnapshot> listener) {
        return userRef().addSnapshotListener(listener);
    }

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

    // --------------------------------------------------------------- check-in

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

    // ---------------------------------------------------------------- reports

    /** Tipo dos reportes que denunciam um nome impróprio no ranking. */
    public static final String TIPO_DENUNCIA_NOME = "Nome impróprio no ranking";

    /**
     * Denuncia um nome do ranking: cria um reporte para a Câmara, com o id da conta,
     * para o gestor poder repor o nome por omissão.
     */
    public void denunciarNome(String uidDenunciado, String nome, Callback<Void> cb) {
        Map<String, Object> d = new HashMap<>();
        d.put("uid", uid());
        d.put("tipo", TIPO_DENUNCIA_NOME);
        String texto = "Nome: " + nome + " · conta: " + uidDenunciado;
        d.put("descricao", texto.length() > 300 ? texto.substring(0, 300) : texto);
        d.put("lat", 40.2806); // centro da Covilhã (a denúncia não tem um local)
        d.put("lng", -7.5044);
        d.put("estado", "Pendente");
        d.put("criadoEm", FieldValue.serverTimestamp());
        db.collection("reports").add(d)
                .addOnSuccessListener(r -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /**
     * Cria um reporte (sem pontos imediatos). A fotografia vai para um documento à
     * parte (reports/{id}/foto/imagem), para a lista do gestor não a descarregar.
     * Os +10 pontos só chegam quando a Câmara marca o reporte "Resolvido"
     * (ver {@link #reclamarPremiosReportes}).
     */
    public void criarReport(String tipo, String descricao, double lat, double lng,
                            String fotoBase64, Callback<Void> cb) {
        DocumentReference novo = db.collection("reports").document();
        Map<String, Object> d = new HashMap<>();
        d.put("uid", uid());
        d.put("tipo", tipo);
        d.put("descricao", descricao);
        d.put("lat", lat);
        d.put("lng", lng);
        d.put("estado", "Pendente");
        d.put("criadoEm", FieldValue.serverTimestamp());
        Map<String, Object> foto = new HashMap<>();
        foto.put("base64", fotoBase64);

        WriteBatch lote = db.batch();
        lote.set(novo, d);
        lote.set(novo.collection("foto").document("imagem"), foto);
        lote.commit()
                .addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    private boolean aReclamar;

    /**
     * Dá os +10 pontos dos reportes que a Câmara já resolveu e que ainda não foram
     * premiados (no máximo {@value Gamification#MAX_REPORTES_PONTOS_DIA} por dia).
     * Cada prémio é um documento reports/{id}/premio/p, que só pode existir uma vez.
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
                        if (!TIPO_DENUNCIA_NOME.equals(d.getString("tipo"))) ids.add(d.getId());
                    }
                    premiar(ids, 0, 0, cb);
                })
                .addOnFailureListener(e -> {
                    aReclamar = false;
                    cb.onResult(0, mensagem(e));
                });
    }

    /** Um reporte de cada vez (transações em sequência), para não haver conflitos. */
    private void premiar(List<String> ids, int i, int premiados, Callback<Integer> cb) {
        if (i >= ids.size()) {
            aReclamar = false;
            cb.onResult(premiados, null);
            return;
        }
        String id = ids.get(i);
        DocumentReference ref = userRef();
        DocumentReference premio = db.collection("reports").document(id)
                .collection("premio").document("p");
        db.runTransaction(t -> {
                    if (t.get(premio).exists()) return false; // já premiado
                    DocumentSnapshot s = t.get(ref);
                    long agora = System.currentTimeMillis();
                    if (s.getLong("versao") == null || contadorHoje(s, "reportesHoje",
                            Gamification.dia(agora)) >= Gamification.MAX_REPORTES_PONTOS_DIA) {
                        return false; // limite do dia: fica para amanhã
                    }
                    Map<String, Object> pr = new HashMap<>();
                    pr.put("criadoEm", FieldValue.serverTimestamp());
                    t.set(premio, pr);
                    Map<String, Object> d = somaPontos(s, Gamification.PONTOS_REPORT, agora, 0, 1);
                    d.put("ultimoReport", id);
                    t.update(ref, d);
                    espelhar(t, s, d);
                    return true;
                })
                .addOnSuccessListener(ok -> premiar(ids, i + 1,
                        premiados + (Boolean.TRUE.equals(ok) ? 1 : 0), cb))
                .addOnFailureListener(e -> premiar(ids, i + 1, premiados, cb));
    }

    /**
     * Garante que a entrada pública no ranking está igual ao perfil. Chamado ao
     * abrir o ranking, para quem falhou a sincronização no arranque não ficar de fora.
     */
    public void sincronizarRanking(Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (!s.exists() || s.getLong("versao") == null) return null;
                    espelhar(t, s, new HashMap<>());
                    return null;
                })
                .addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /**
     * Os meus reportes, em tempo real: o estado e a resposta da Câmara aparecem
     * assim que mudam. Chamar remove() no registo devolvido (ex.: no onStop).
     */
    public ListenerRegistration ouvirMeusReports(Callback<List<Linha>> cb) {
        return db.collection("reports").whereEqualTo("uid", uid())
                .addSnapshotListener((q, e) -> {
                    if (e != null) { cb.onResult(null, mensagem(e)); return; }
                    if (q != null) cb.onResult(linhasPorData(q, "tipo", "estado", null), null);
                });
    }

    // --------------------------------------------------------------- recolhas

    public void criarRecolha(String tipo, String descricao, String morada, String data,
                             Callback<Void> cb) {
        Map<String, Object> d = new HashMap<>();
        d.put("uid", uid());
        d.put("tipo", tipo);
        d.put("descricao", descricao);
        d.put("morada", morada);
        d.put("data", data);
        d.put("estado", "Pendente");
        d.put("criadoEm", FieldValue.serverTimestamp());
        db.collection("recolhas").add(d)
                .addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Os meus pedidos de recolha, em tempo real. Chamar remove() no registo devolvido. */
    public ListenerRegistration ouvirMinhasRecolhas(Callback<List<Linha>> cb) {
        return db.collection("recolhas").whereEqualTo("uid", uid())
                .addSnapshotListener((q, e) -> {
                    if (e != null) { cb.onResult(null, mensagem(e)); return; }
                    if (q != null) cb.onResult(linhasPorData(q, "tipo", "estado", "data"), null);
                });
    }

    /** Ordena no cliente (mais recentes primeiro) para não exigir índices compostos. */
    private static List<Linha> linhasPorData(QuerySnapshot q, String campoTitulo,
                                             String campoExtra, String campoData) {
        List<DocumentSnapshot> docs = new ArrayList<>(q.getDocuments());
        docs.sort((a, b) -> {
            Timestamp ta = a.getTimestamp("criadoEm"), tb = b.getTimestamp("criadoEm");
            if (ta == null || tb == null) return ta == null ? (tb == null ? 0 : -1) : 1;
            return tb.compareTo(ta);
        });
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        List<Linha> linhas = new ArrayList<>();
        for (DocumentSnapshot d : docs) {
            String sub;
            if (campoData != null) {
                sub = "Recolha em " + d.getString(campoData) + " · " + d.getString("morada");
            } else {
                Timestamp ts = d.getTimestamp("criadoEm");
                sub = ts == null ? "" : fmt.format(ts.toDate());
            }
            String resposta = d.getString("resposta");
            if (resposta != null && !resposta.isEmpty()) sub += "\nCâmara: " + resposta;
            linhas.add(new Linha(d.getString(campoTitulo), sub, d.getString(campoExtra)));
        }
        return linhas;
    }

    // ---------------------------------------------------------------- ranking

    /**
     * @param freguesia null = todo o concelho; senão só quem escolheu essa freguesia
     *                  (filtrada no servidor; o período é filtrado aqui, para não
     *                  precisar de índices compostos)
     */
    public void ranking(Periodo periodo, String freguesia, Callback<List<Linha>> cb) {
        long agora = System.currentTimeMillis();
        final String campoPontos;
        Query q = db.collection("ranking");
        if (freguesia != null) {
            campoPontos = periodo == Periodo.SEMANA ? "pontosSemana"
                    : periodo == Periodo.MES ? "pontosMes" : "pontos";
            q = q.whereEqualTo("freguesia", freguesia).limit(500);
        } else switch (periodo) {
            case SEMANA:
                campoPontos = "pontosSemana";
                q = q.whereEqualTo("semana", Gamification.semana(agora)).limit(200);
                break;
            case MES:
                campoPontos = "pontosMes";
                q = q.whereEqualTo("mes", Gamification.mes(agora)).limit(200);
                break;
            default:
                campoPontos = "pontos";
                q = q.orderBy("pontos", Query.Direction.DESCENDING).limit(50);
        }
        String eu = uid();
        q.get().addOnSuccessListener(res -> {
            List<DocumentSnapshot> docs = new ArrayList<>();
            long semana = Gamification.semana(agora), mes = Gamification.mes(agora);
            for (DocumentSnapshot d : res.getDocuments()) {
                if (num(d, campoPontos) <= 0) continue;
                if (periodo == Periodo.SEMANA && num(d, "semana") != semana) continue;
                if (periodo == Periodo.MES && num(d, "mes") != mes) continue;
                docs.add(d);
            }
            docs.sort((a, b) -> Long.compare(num(b, campoPontos), num(a, campoPontos)));
            List<Linha> linhas = new ArrayList<>();
            for (int i = 0; i < docs.size() && i < 50; i++) {
                DocumentSnapshot d = docs.get(i);
                long pts = num(d, campoPontos);
                String nome = d.getString("nome") == null ? "Anónimo" : d.getString("nome");
                if (d.getId().equals(eu)) nome += " (tu)";
                linhas.add(new Linha((i + 1) + ".º  " + nome,
                        Gamification.nivel(num(d, "pontos")).nome, pts + " pts", d.getId()));
            }
            cb.onResult(linhas, null);
        }).addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }
}