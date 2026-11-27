package pt.ubi.ecoponto.data.repo;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.HashMap;
import java.util.Map;

/**
 * Cópia pública do perfil no ranking (ranking/{uid}): que campos vão, se o
 * utilizador está oculto e se a cópia já está igual ao perfil. As regras do
 * Firestore exigem que a cópia seja exata.
 */
public final class EspelhoRanking {

    private static final String[] CAMPOS_PUBLICOS =
            {"nome", "pontos", "semana", "pontosSemana", "mes", "pontosMes", "freguesia"};

    /** Cópia pública do perfil para o ranking: valores novos, ou os atuais se não mudaram. */
    static Map<String, Object> espelho(DocumentSnapshot s, Map<String, Object> novo) {
        Map<String, Object> r = new HashMap<>();
        for (String c : CAMPOS_PUBLICOS) {
            Object v = novo.containsKey(c) ? novo.get(c) : s.get(c);
            if (v != null) r.put(c, v); // a freguesia é opcional
        }
        return r;
    }

    /** O utilizador escolheu não aparecer no ranking público. */
    public static boolean ocultoNoRanking(DocumentSnapshot s) {
        return s != null && Boolean.TRUE.equals(s.getBoolean("ocultoRanking"));
    }

    /** Compara mapas do Firestore (os números podem vir como Integer ou Long). */
    static boolean iguais(Map<String, Object> a, Map<String, Object> b) {
        if (b == null || a.size() != b.size()) return false;
        for (Map.Entry<String, Object> x : a.entrySet()) {
            Object va = x.getValue(), vb = b.get(x.getKey());
            if (va instanceof Number && vb instanceof Number) {
                if (((Number) va).longValue() != ((Number) vb).longValue()) return false;
            } else if (va == null ? vb != null : !va.equals(vb)) {
                return false;
            }
        }
        return true;
    }

    private EspelhoRanking() {
    }
}
