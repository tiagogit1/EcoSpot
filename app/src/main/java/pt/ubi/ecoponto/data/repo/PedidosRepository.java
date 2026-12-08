package pt.ubi.ecoponto.data.repo;

import static pt.ubi.ecoponto.EcoSpotApp.texto;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Linha;

/**
 * Pedidos à Câmara feitos pelo munícipe: reportes de problemas (com fotografia),
 * denúncias de nomes do ranking e pedidos de recolha de volumosos, e as listas
 * dos seus pedidos em tempo real.
 */
public class PedidosRepository extends RepositorioNuvem {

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
     * (ver {@link PontosRepository#reclamarPremiosReportes}).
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
                sub = texto(R.string.gestao_recolha_em, d.getString(campoData), d.getString("morada"));
            } else {
                Timestamp ts = d.getTimestamp("criadoEm");
                sub = ts == null ? "" : fmt.format(ts.toDate());
            }
            String resposta = d.getString("resposta");
            if (resposta != null && !resposta.isEmpty()) sub += "\n" + texto(R.string.pedidos_resposta_camara, resposta);
            linhas.add(new Linha(d.getString(campoTitulo), sub, d.getString(campoExtra), d.getId()));
        }
        return linhas;
    }
}
