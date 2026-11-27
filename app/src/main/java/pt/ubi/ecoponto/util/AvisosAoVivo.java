package pt.ubi.ecoponto.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import pt.ubi.ecoponto.R;

/**
 * Avisos imediatos enquanto a app está aberta: ouve em tempo real os reportes e
 * os pedidos de recolha do utilizador e mostra a notificação no momento em que a
 * Câmara muda o estado. Com a app fechada, continua o {@link AvisosWorker} (de 15
 * em 15 minutos, o mínimo do Android). Os dois guardam o último estado visto no
 * mesmo sítio, por isso a mesma mudança nunca é avisada duas vezes.
 *
 * Sem servidor próprio (o plano gratuito do Firebase não tem Cloud Functions),
 * esta é a forma de os avisos serem imediatos sem push.
 */
public final class AvisosAoVivo {

    private final Context c;
    private ListenerRegistration reportes, recolhas;

    public AvisosAoVivo(Context c) {
        this.c = c.getApplicationContext();
    }

    /** Começa a ouvir (só contas registadas). Chamar parar() no fim. */
    public void comecar() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null || u.isAnonymous() || reportes != null) return;
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        reportes = db.collection("reports").whereEqualTo("uid", u.getUid())
                .addSnapshotListener((q, e) -> tratar(q, true));
        recolhas = db.collection("recolhas").whereEqualTo("uid", u.getUid())
                .addSnapshotListener((q, e) -> tratar(q, false));
    }

    public void parar() {
        if (reportes != null) reportes.remove();
        if (recolhas != null) recolhas.remove();
        reportes = recolhas = null;
    }

    private void tratar(QuerySnapshot q, boolean reporte) {
        if (q == null || q.getMetadata().hasPendingWrites()) return;
        SharedPreferences prefs = c.getSharedPreferences(AvisosWorker.PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        for (DocumentSnapshot d : q.getDocuments()) {
            String estado = d.getString("estado");
            if (estado == null) continue;
            String chave = (reporte ? "r/" : "c/") + d.getId();
            String antes = prefs.getString(chave, null);
            // Pedido novo (antes == null): só guarda o estado inicial, sem avisar.
            if (antes != null && !antes.equals(estado)) {
                String tipo = d.getString("tipo") == null ? "" : d.getString("tipo");
                AvisosWorker.notificar(c, d.getId().hashCode(),
                        c.getString(reporte ? R.string.notif_titulo_reporte : R.string.notif_titulo_recolha, estado),
                        c.getString(R.string.notif_texto, tipo, estado));
            }
            ed.putString(chave, estado);
        }
        ed.apply();
    }
}
