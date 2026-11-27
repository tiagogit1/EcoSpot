package pt.ubi.ecoponto.data.repo;

import android.content.Context;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Contacto;
import pt.ubi.ecoponto.util.Contactos;

/**
 * Contactos úteis sobre ecopontos e resíduos (Resiestrela, Águas da Covilhã). Os que vêm com a
 * app (res/raw/contactos.json) aparecem logo, mesmo sem rede; as correções da
 * Câmara na coleção "contactos" do Firestore chegam em tempo real e sobrepõem-se,
 * sem ser preciso publicar uma nova versão da app.
 */
public class ContactosRepository {

    private static String json;

    private static synchronized String json(Context c) {
        if (json == null) {
            try (InputStream in = c.getResources().openRawResource(R.raw.contactos)) {
                byte[] buf = new byte[in.available()];
                int lidos = 0;
                while (lidos < buf.length) {
                    int n = in.read(buf, lidos, buf.length - lidos);
                    if (n < 0) break;
                    lidos += n;
                }
                json = new String(buf, 0, lidos, StandardCharsets.UTF_8);
            } catch (IOException e) {
                json = "[]";
            }
        }
        return json;
    }

    /**
     * Entrega logo os contactos da app e, depois, cada versão corrigida pela Câmara.
     * Chamar remove() no registo devolvido.
     */
    public ListenerRegistration ouvir(Context c, Callback<List<Contacto>> cb) {
        String base = json(c.getApplicationContext());
        cb.onResult(Contactos.deJson(base), null);
        return FirebaseFirestore.getInstance().collection("contactos")
                .addSnapshotListener((q, e) -> {
                    if (q == null) return; // sem rede ou sem sessão: ficam os da app
                    Map<String, Map<String, Object>> correcoes = new LinkedHashMap<>();
                    for (DocumentSnapshot d : q.getDocuments()) correcoes.put(d.getId(), d.getData());
                    // Lê o JSON outra vez: as correções alteram os objetos.
                    cb.onResult(Contactos.juntar(Contactos.deJson(base), correcoes), null);
                });
    }
}
