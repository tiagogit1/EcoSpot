package pt.ubi.ecoponto.data.repo;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Direitos do RGPD: exportar todos os dados do utilizador (acesso e portabilidade)
 * e apagá-los (esquecimento).
 */
public class RgpdRepository extends RepositorioNuvem {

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
}
