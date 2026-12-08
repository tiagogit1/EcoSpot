package pt.ubi.ecoponto.data.repo;

import static pt.ubi.ecoponto.EcoSpotApp.texto;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.R;

/**
 * Lado da Câmara/Resiestrela: ver os reportes e os pedidos de recolha de todos os
 * munícipes e mudar o seu estado. O servidor (firestore.rules) só deixa fazer
 * isto a contas registadas na coleção "gestores", criada à mão na consola.
 *
 * O gestor só pode alterar: estado, resposta e atualizadoEm.
 */
public class GestaoRepository {

    public static final String REPORTES = "reports";
    public static final String RECOLHAS = "recolhas";

    /** Têm de coincidir com as listas de mudaEstado() no firestore.rules. */
    public static final String[] ESTADOS_REPORTE =
            {"Pendente", "Em resolução", "Resolvido", "Rejeitado"};
    public static final String[] ESTADOS_RECOLHA =
            {"Pendente", "Agendada", "Recolhida", "Rejeitada"};

    /** Máximo de pedidos por lista. */
    private static final int LIMITE = 30;

    /** Um reporte ou pedido de recolha, tal como o gestor o vê. */
    public static class Pedido {
        public String id;
        public String colecao;      // REPORTES ou RECOLHAS
        public String tipo;
        public String descricao;
        public String estado;
        public String resposta;     // pode ser null (ainda sem resposta)
        public Timestamp criadoEm;  // pode ser null logo após a criação
        // Só nos reportes:
        public double lat, lng;
        /** Só nos reportes antigos; os novos guardam a foto à parte (ver obterFoto). */
        public String foto;
        /** Só nas denúncias de nomes: a conta denunciada (as antigas só a têm na descrição). */
        public String denunciado;
        // Só nas recolhas:
        public String morada;
        public String data;

        public boolean eReporte() {
            return REPORTES.equals(colecao);
        }

        /** Estados possíveis para este tipo de pedido. */
        public String[] estadosPossiveis() {
            return eReporte() ? ESTADOS_REPORTE : ESTADOS_RECOLHA;
        }
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private static String uid() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u == null ? "" : u.getUid();
    }

    private static String mensagem(Exception e) {
        return e.getMessage() == null ? texto(R.string.erro_desconhecido) : e.getMessage();
    }

    static Pedido dePedido(DocumentSnapshot d, String colecao) {
        Pedido p = new Pedido();
        p.id = d.getId();
        p.colecao = colecao;
        p.tipo = d.getString("tipo");
        p.descricao = d.getString("descricao");
        p.estado = d.getString("estado");
        p.resposta = d.getString("resposta");
        p.criadoEm = d.getTimestamp("criadoEm");
        Double lat = d.getDouble("lat"), lng = d.getDouble("lng");
        p.lat = lat == null ? 0 : lat;
        p.lng = lng == null ? 0 : lng;
        p.foto = d.getString("foto");
        p.denunciado = d.getString("denunciado");
        p.morada = d.getString("morada");
        p.data = d.getString("data");
        return p;
    }

    // ------------------------------------------------------------------ papel

    /**
     * Moderação: repõe o nome por omissão no perfil e no ranking de quem foi
     * denunciado. As regras só deixam o gestor escrever exatamente isto.
     */
    public void reporNome(String uid, Callback<Void> cb) {
        Map<String, Object> d = new HashMap<>();
        d.put("nome", pt.ubi.ecoponto.util.NomePublico.OMISSAO);
        com.google.firebase.firestore.WriteBatch b = db.batch();
        b.update(db.collection("users").document(uid), d);
        b.update(db.collection("ranking").document(uid), d);
        b.commit().addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, e.getLocalizedMessage()));
    }

    /** true se a conta atual for gestor. Em caso de erro devolve false (modo munícipe). */
    public void souGestor(Callback<Boolean> cb) {
        String uid = uid();
        if (uid.isEmpty()) {
            cb.onResult(false, null);
            return;
        }
        db.collection("gestores").document(uid).get()
                .addOnSuccessListener(d -> cb.onResult(d.exists(), null))
                .addOnFailureListener(e -> cb.onResult(false, mensagem(e)));
    }

    // ------------------------------------------------------------------ listas

    /**
     * Pedidos ainda por tratar de uma coleção (REPORTES ou RECOLHAS), mais antigos
     * primeiro. A ordem é feita pelo servidor (orderBy + limit), por isso os mais
     * antigos aparecem sempre, mesmo havendo mais do que {@value #LIMITE}.
     * Usa o índice composto (estado, criadoEm) definido em firestore.indexes.json.
     * Os reportes novos já não trazem a fotografia no documento, por isso a lista é leve.
     */
    public void porTratar(String colecao, Callback<List<Pedido>> cb) {
        List<String> abertos = REPORTES.equals(colecao)
                ? Arrays.asList("Pendente", "Em resolução")
                : Arrays.asList("Pendente", "Agendada");
        db.collection(colecao)
                .whereIn("estado", abertos)
                .orderBy("criadoEm", Query.Direction.ASCENDING)
                .limit(LIMITE)
                .get()
                .addOnSuccessListener(q -> {
                    List<Pedido> lista = new ArrayList<>();
                    for (DocumentSnapshot d : q.getDocuments()) lista.add(dePedido(d, colecao));
                    cb.onResult(lista, null);
                })
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /** Um pedido completo, para o ecrã de detalhe. */
    public void obter(String colecao, String id, Callback<Pedido> cb) {
        db.collection(colecao).document(id).get()
                .addOnSuccessListener(d -> cb.onResult(
                        d.exists() ? dePedido(d, colecao) : null,
                        d.exists() ? null : texto(R.string.gestao_pedido_inexistente)))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    /**
     * Fotografia de um reporte (JPEG em Base64), guardada em reports/{id}/foto/imagem
     * para não pesar na lista. Devolve null se o reporte não tiver foto.
     */
    public void obterFoto(String reporteId, Callback<String> cb) {
        db.collection(REPORTES).document(reporteId).collection("foto").document("imagem").get()
                .addOnSuccessListener(d -> cb.onResult(d.exists() ? d.getString("base64") : null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }

    // ------------------------------------------------------------- alterações

    /**
     * Muda o estado e grava a resposta ao munícipe. As regras exigem que a
     * resposta seja texto (até 300 caracteres) e a data do servidor.
     */
    public void mudarEstado(String colecao, String id, String estado, String resposta,
                            Callback<Void> cb) {
        String texto = resposta == null ? "" : resposta.trim();
        if (texto.length() > 300) {
            cb.onResult(null, texto(R.string.gestao_resposta_longa));
            return;
        }
        Map<String, Object> d = new HashMap<>();
        d.put("estado", estado);
        d.put("resposta", texto);
        d.put("atualizadoEm", FieldValue.serverTimestamp());
        db.collection(colecao).document(id).update(d)
                .addOnSuccessListener(v -> cb.onResult(null, null))
                .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
    }
}
