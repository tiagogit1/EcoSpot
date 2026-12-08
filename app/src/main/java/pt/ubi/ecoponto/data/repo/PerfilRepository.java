package pt.ubi.ecoponto.data.repo;

import static pt.ubi.ecoponto.EcoSpotApp.texto;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Perfil do utilizador: criação no primeiro login, streak de dias seguidos, nome
 * público, freguesia e presença no ranking. Cada alteração atualiza na mesma
 * transação a cópia pública no ranking.
 */
public class PerfilRepository extends RepositorioNuvem {

    /** Nome público por omissão: nunca deriva do email (é um dado pessoal). */
    public static final String NOME_OMISSAO = pt.ubi.ecoponto.util.NomePublico.OMISSAO;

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
                    if (!s.exists()) throw recusa(texto(R.string.perfil_por_criar));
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
                    if (!s.exists()) throw recusa(texto(R.string.perfil_por_criar));
                    Map<String, Object> d = new HashMap<>();
                    d.put("ocultoRanking", oculto);
                    t.update(ref, d);
                    if (oculto) t.delete(rankingRef());
                    else t.set(rankingRef(), EspelhoRanking.espelho(s, new HashMap<>()));
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Freguesia do utilizador (ranking por freguesia). */
    public void definirFreguesia(String freguesia, Callback<Void> cb) {
        DocumentReference ref = userRef();
        db.runTransaction(t -> {
                    DocumentSnapshot s = t.get(ref);
                    if (!s.exists()) throw recusa(texto(R.string.perfil_por_criar));
                    Map<String, Object> d = new HashMap<>();
                    d.put("freguesia", freguesia);
                    t.update(ref, d);
                    espelhar(t, s, d);
                    return null;
                }).addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Atualizações em tempo real do perfil. Chamar remove() no registo devolvido. */
    public ListenerRegistration ouvirPerfil(EventListener<DocumentSnapshot> listener) {
        return userRef().addSnapshotListener(listener);
    }
}
