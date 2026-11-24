package pt.ubi.ecoponto;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Acesso de "administrador" aos emuladores do Firebase (cabeçalho "Bearer owner"),
 * para preparar e verificar dados nos testes sem passar pelas regras.
 */
final class Emulador {
    private Emulador() {
    }

    private static final String PROJETO = "ecoponto-pdm";
    private static final String AUTH = "http://" + RunnerEmulador.HOST + ":" + RunnerEmulador.PORTA_AUTH
            + "/identitytoolkit.googleapis.com/v1/projects/" + PROJETO;
    private static final String DOCS = "http://" + RunnerEmulador.HOST + ":" + RunnerEmulador.PORTA_FIRESTORE
            + "/v1/projects/" + PROJETO + "/databases/(default)/documents/";

    /** Marca o email da conta como confirmado (como se tivesse aberto o link). */
    static void confirmarEmail(String uid) throws Exception {
        pedir("POST", AUTH + "/accounts:update",
                new JSONObject().put("localId", uid).put("emailVerified", true).toString());
    }

    /** @return o documento em JSON, ou null se não existir */
    static JSONObject documento(String caminho) throws Exception {
        Resposta r = pedir("GET", DOCS + caminho, null);
        return r.codigo == 404 ? null : new JSONObject(r.corpo);
    }

    /** Texto de um campo do documento (ou null). */
    static String texto(String caminho, String campo) throws Exception {
        JSONObject d = documento(caminho);
        if (d == null || !d.has("fields") || !d.getJSONObject("fields").has(campo)) return null;
        return d.getJSONObject("fields").getJSONObject(campo).optString("stringValue", null);
    }

    /** Cria/substitui um documento com campos de texto e números inteiros. */
    static void escrever(String caminho, Map<String, Object> campos) throws Exception {
        JSONObject f = new JSONObject();
        for (Map.Entry<String, Object> e : campos.entrySet()) {
            Object v = e.getValue();
            f.put(e.getKey(), v instanceof Number
                    ? new JSONObject().put("integerValue", String.valueOf(v))
                    : new JSONObject().put("stringValue", String.valueOf(v)));
        }
        // "commit" com POST (o HttpURLConnection não suporta PATCH).
        JSONObject escrita = new JSONObject().put("update", new JSONObject()
                .put("name", "projects/" + PROJETO + "/databases/(default)/documents/" + caminho)
                .put("fields", f));
        pedir("POST", DOCS.substring(0, DOCS.length() - 1) + ":commit",
                new JSONObject().put("writes", new org.json.JSONArray().put(escrita)).toString());
    }

    /** Todos os documentos de uma coleção (até 300). */
    static String colecao(String nome) throws Exception {
        return pedir("GET", DOCS + nome + "?pageSize=300", null).corpo;
    }

    private static final class Resposta {
        int codigo;
        String corpo;
    }

    private static Resposta pedir(String metodo, String url, String corpo) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(metodo);
        c.setRequestProperty("Authorization", "Bearer owner");
        c.setConnectTimeout(10_000);
        c.setReadTimeout(10_000);
        if (corpo != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) {
                o.write(corpo.getBytes(StandardCharsets.UTF_8));
            }
        }
        Resposta r = new Resposta();
        r.codigo = c.getResponseCode();
        try (InputStream in = r.codigo >= 400 ? c.getErrorStream() : c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            }
            r.corpo = b.toString("UTF-8");
        }
        if (r.codigo >= 400 && r.codigo != 404) {
            throw new IllegalStateException(metodo + " " + url + " -> " + r.codigo + ": " + r.corpo);
        }
        return r;
    }
}
