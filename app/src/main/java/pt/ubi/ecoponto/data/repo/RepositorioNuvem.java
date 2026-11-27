package pt.ubi.ecoponto.data.repo;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Transaction;

import java.util.Map;

/**
 * Base dos repositórios que guardam dados do utilizador no Cloud Firestore: a conta
 * autenticada, as referências aos documentos dela, as mensagens de erro em
 * português e a cópia pública do perfil no ranking.
 *
 * Estrutura dos dados:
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
abstract class RepositorioNuvem {

    final FirebaseFirestore db = FirebaseFirestore.getInstance();

    final FirebaseAuth auth = FirebaseAuth.getInstance();

    String uid() {
        FirebaseUser u = auth.getCurrentUser();
        return u == null ? "" : u.getUid();
    }

    DocumentReference userRef() {
        return db.collection("users").document(uid());
    }

    /** Documento público do ranking: só nome e pontos (o perfil completo é privado). */
    DocumentReference rankingRef() {
        return db.collection("ranking").document(uid());
    }

    static long num(DocumentSnapshot s, String campo) {
        Long v = s.getLong(campo);
        return v == null ? 0 : v;
    }

    /** Mensagem clara para o utilizador, em vez do erro técnico do Firebase. */
    static String mensagem(Exception e) {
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

    static FirebaseFirestoreException recusa(String texto) {
        return new FirebaseFirestoreException(texto, FirebaseFirestoreException.Code.ABORTED);
    }

    /** Atualiza a entrada do ranking, exceto para quem escolheu ficar oculto. */
    void espelhar(Transaction t, DocumentSnapshot s, Map<String, Object> novo) {
        if (EspelhoRanking.ocultoNoRanking(s)) return;
        t.set(rankingRef(), EspelhoRanking.espelho(s, novo));
    }

    /**
     * Como {@link #espelhar}, mas só escreve se a entrada pública estiver diferente.
     * Usado onde normalmente nada muda (arranque da app, abrir o ranking): troca uma
     * escrita por uma leitura, que é mais barata e não gasta a quota de escritas.
     *
     * @param publico a entrada atual do ranking, lida antes na mesma transação
     */
    void espelharSeDiferente(Transaction t, DocumentSnapshot s, DocumentSnapshot publico,
                             Map<String, Object> novo) {
        if (EspelhoRanking.ocultoNoRanking(s)) return;
        Map<String, Object> e = EspelhoRanking.espelho(s, novo);
        if (publico.exists() && EspelhoRanking.iguais(e, publico.getData())) return;
        t.set(rankingRef(), e);
    }
}
