package pt.ubi.ecoponto.data.repo;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.AggregateQuerySnapshot;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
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
import pt.ubi.ecoponto.data.model.Classificado;
import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.util.Classificacao;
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

    /**
     * Como {@link #espelhar}, mas só escreve se a entrada pública estiver diferente.
     * Usado onde normalmente nada muda (arranque da app, abrir o ranking): troca uma
     * escrita por uma leitura, que é mais barata e não gasta a quota de escritas.
     *
     * @param publico a entrada atual do ranking, lida antes na mesma transação
     */
    private void espelharSeDiferente(Transaction t, DocumentSnapshot s, DocumentSnapshot publico,
                                     Map<String, Object> novo) {
        if (ocultoNoRanking(s)) return;
        Map<String, Object> e = espelho(s, novo);
        if (publico.exists() && iguais(e, publico.getData())) return;
        t.set(rankingRef(), e);
    }

    /** Compara mapas do Firestore (os números podem vir como Integer ou Long). */
    static boolean iguais(Map<String, Object> a, Map<String, Object> b) {
        if (b == null || a.size() != b.size()) return false;
        for (Map.Entry<String, Object> x : a.entrySet()) {
            Object va = x.getValue(), vb = b.get(x.getKey());
            if (va instanceof Number && vb instanceof Number) {
                if (((Number) va).longValue() != ((Number) vb).longValue()) return false;
            } else if (va == null ? vb != null : !va.equals(vb)) {
                return false;
            }
        }
        return true;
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
                        // Leituras antes das escritas (obrigatório nas transações).
                        DocumentSnapshot publico = t.get(rankingRef());
                        Long ultimo = s.getLong("ultimoDia");
                        Map<String, Object> d = new HashMap<>();
                        if (ultimo == null || ultimo != hoje) {
                            d.put("streak", Gamification.novoStreak(ultimo, hoje, num(s, "streak")));
                            d.put("ultimoDia", hoje);
                            t.update(ref, d);
                        }
                        // Garante a entrada no ranking, mas só escreve se estiver desatualizada.
                        espelharSeDiferente(t, s, publico, d);
                    }
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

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

    /** Id fixo da denúncia: cada pessoa só denuncia cada conta uma vez (as regras exigem-no). */
    static String idDenuncia(String denunciante, String denunciado) {
        return "nome_" + denunciante + "_" + denunciado;
    }

    /**
     * Denuncia um nome do ranking: cria um reporte para a Câmara, com o id da conta,
     * para o gestor poder repor o nome por omissão. Sem localização (não é um sítio).
     * Uma única vez por pessoa e por conta denunciada, para não se encher a lista da
     * Câmara com a mesma denúncia.
     *
     * @param cb recebe true se a denúncia foi criada agora, false se já existia
     */
    public void denunciarNome(String uidDenunciado, String nome, Callback<Boolean> cb) {
        DocumentReference ref = db.collection("reports").document(idDenuncia(uid(), uidDenunciado));
        ref.get().onSuccessTask(s -> {
                    if (s.exists()) return com.google.android.gms.tasks.Tasks.forResult(false);
                    Map<String, Object> d = new HashMap<>();
                    d.put("uid", uid());
                    d.put("tipo", TIPO_DENUNCIA_NOME);
                    d.put("denunciado", uidDenunciado);
                    String texto = "Nome: " + nome + " · conta: " + uidDenunciado;
                    d.put("descricao", texto.length() > 300 ? texto.substring(0, 300) : texto);
                    d.put("estado", "Pendente");
                    d.put("criadoEm", FieldValue.serverTimestamp());
                    return ref.set(d).continueWith(t -> {
                        if (!t.isSuccessful()) throw t.getException();
                        return true;
                    });
                })
                .addOnSuccessListener(novo -> cb.onResult(novo, null))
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
                        if (!TIPO_DENUNCIA_NOME.equals(d.getString("tipo"))) ids.add(d.getId());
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
            linhas.add(new Linha(d.getString(campoTitulo), sub, d.getString(campoExtra), d.getId()));
        }
        return linhas;
    }

    // ---------------------------------------------------------------- ranking
    //
    // Ordenado e limitado no servidor (índices em firestore.indexes.json): cada
    // consulta lê no máximo TOP documentos, por muitos participantes que haja. A
    // posição de quem fica fora do top é uma contagem (count()), que custa uma
    // leitura por cada 1000 entradas em vez de as descarregar.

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
                        lista.add(new Classificado(d.getId(), nome == null ? NOME_OMISSAO : nome,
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
