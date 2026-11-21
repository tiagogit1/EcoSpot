package pt.ubi.ecoponto.data.repo;


import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

        /** Máximo de pedidos por lista: cada reporte traz a foto (até ~900 KB). */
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
            public String foto;         // JPEG em Base64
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
            return e.getMessage() == null ? "Erro desconhecido" : e.getMessage();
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
            p.morada = d.getString("morada");
            p.data = d.getString("data");
            return p;
        }

        // ------------------------------------------------------------------ papel

        /** true se a conta atual for gestor. Em caso de erro devolve false (modo munícipe). */
        public void souGestor(UserRepository.Callback<Boolean> cb) {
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
         * primeiro. Ordena no cliente para não exigir índices compostos.
         */
        public void porTratar(String colecao, UserRepository.Callback<List<Pedido>> cb) {
            List<String> abertos = REPORTES.equals(colecao)
                    ? Arrays.asList("Pendente", "Em resolução")
                    : Arrays.asList("Pendente", "Agendada");
            db.collection(colecao).whereIn("estado", abertos).limit(LIMITE).get()
                    .addOnSuccessListener(q -> {
                        List<Pedido> lista = new ArrayList<>();
                        for (DocumentSnapshot d : q.getDocuments()) lista.add(dePedido(d, colecao));
                        lista.sort((a, b) -> {
                            if (a.criadoEm == null || b.criadoEm == null) {
                                return a.criadoEm == null ? (b.criadoEm == null ? 0 : 1) : -1;
                            }
                            return a.criadoEm.compareTo(b.criadoEm);
                        });
                        cb.onResult(lista, null);
                    })
                    .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
        }

        /** Um pedido completo (com a foto), para o ecrã de detalhe. */
        public void obter(String colecao, String id, UserRepository.Callback<Pedido> cb) {
            db.collection(colecao).document(id).get()
                    .addOnSuccessListener(d -> cb.onResult(
                            d.exists() ? dePedido(d, colecao) : null,
                            d.exists() ? null : "O pedido já não existe."))
                    .addOnFailureListener(e -> cb.onResult(null, mensagem(e)));
        }

        // ------------------------------------------------------------- alterações

        /**
         * Muda o estado e grava a resposta ao munícipe. As regras exigem que a
         * resposta seja texto (até 300 caracteres) e a data do servidor.
         */
        public void mudarEstado(String colecao, String id, String estado, String resposta,
                                UserRepository.Callback<Void> cb) {
            String texto = resposta == null ? "" : resposta.trim();
            if (texto.length() > 300) {
                cb.onResult(null, "A resposta tem de ter no máximo 300 caracteres.");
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

