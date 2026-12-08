package pt.ubi.ecoponto.data.repo;

import static pt.ubi.ecoponto.EcoSpotApp.texto;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Ecoponto;

/**
 * Ecopontos adicionados pelos munícipes, partilhados em tempo real por todos os
 * utilizadores através do Cloud Firestore (coleção "ecopontos_comunidade").
 * Completa o OpenStreetMap, que tem poucos ecopontos registados em muitas zonas.
 */
public class ComunidadeRepository {

    public interface Ouvinte {
        void onEcopontos(List<Ecoponto> lista);
    }

    private static final String COLECAO = "ecopontos_comunidade";

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Escuta alterações em tempo real. Chamar remove() no registo devolvido. */
    public ListenerRegistration ouvir(Ouvinte ouvinte) {
        return db.collection(COLECAO).limit(1000).addSnapshotListener((q, erro) -> {
            if (q == null) return;
            List<Ecoponto> lista = new ArrayList<>();
            for (DocumentSnapshot d : q.getDocuments()) {
                Double lat = d.getDouble("lat"), lon = d.getDouble("lon");
                if (lat == null || lon == null) continue;
                Ecoponto e = new Ecoponto();
                // IDs negativos: nunca coincidem com os do OpenStreetMap (positivos).
                e.id = -((d.getId().hashCode() & 0x7fffffffL) + 1);
                e.lat = lat;
                e.lon = lon;
                e.nome = d.getString("nome") == null ? "Ecoponto" : d.getString("nome");
                e.tipos = d.getString("tipos");
                e.comunidade = true;
                lista.add(e);
            }
            ouvinte.onEcopontos(lista);
        });
    }

    public void adicionar(String nome, double lat, double lon, String tipos,
                          Callback<Void> cb) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) {
            cb.onResult(null, texto(R.string.erro_sessao_terminada));
            return;
        }
        Map<String, Object> d = new HashMap<>();
        d.put("uid", u.getUid());
        d.put("nome", nome);
        d.put("lat", lat);
        d.put("lon", lon);
        d.put("tipos", tipos);
        d.put("criadoEm", FieldValue.serverTimestamp());
        db.collection(COLECAO).add(d)
                .addOnSuccessListener(r -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null,
                        e.getMessage() == null ? texto(R.string.erro_desconhecido) : e.getMessage()));
    }
}
