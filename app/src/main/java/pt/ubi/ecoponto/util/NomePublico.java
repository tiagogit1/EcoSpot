package pt.ubi.ecoponto.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validação do nome público (o que aparece no ranking). As três primeiras regras são
 * as mesmas de nomeValido() no firestore.rules, onde o servidor as impõe; aqui servem
 * para dar uma mensagem clara antes de enviar. O filtro de palavrões só existe na app
 * (as regras não conseguem ter uma lista grande): é uma primeira barreira, e o gestor
 * pode repor o nome de quem for denunciado.
 */
public final class NomePublico {
    private NomePublico() {
    }

    public static final int MINIMO = 3;
    public static final int MAXIMO = 24;
    /** Nome por omissão (e o que o gestor repõe). Igual a nomeOmissao() nas regras. */
    public static final String OMISSAO = "Munícipe";
    /** Dias entre mudanças de nome (igual às regras). */
    public static final int DIAS_ENTRE_MUDANCAS = 30;

    public static final String CURTO = "curto";
    public static final String LONGO = "longo";
    public static final String CARACTERES = "caracteres";
    public static final String RESERVADO = "reservado";
    public static final String IMPROPRIO = "improprio";

    // Mesmo padrão das regras: letras (com acentos), espaços, hífen e apóstrofo;
    // começa e acaba numa letra; sem dois separadores seguidos.
    private static final Pattern FORMATO = Pattern.compile("^\\p{L}([\\p{L} '-]*\\p{L})?$");
    private static final Pattern SEPARADORES = Pattern.compile(".*[ '-][ '-].*");
    private static final Pattern RESERVADAS = Pattern.compile(
            ".*(admin|c[aâ]mara|gestor|ecospot|ecoponto|resiestrela|moderador|oficial|suporte"
                    + "|munic[ií]pio|presidente|staff).*");

    // Lista curta, comparada sem acentos e sem distinguir maiúsculas.
    private static final String[] PALAVROES = {
            "merda", "caralho", "foda", "fodas", "fodase", "puta", "puto", "cabrao", "cona",
            "piça", "pica", "paneleiro", "cu", "badalhoca", "corno", "otario", "idiota",
            "estupido", "atrasado", "nazi", "hitler", "cigano", "maricas",
            "fuck", "shit", "bitch", "nigger", "porra", "crl", "pqp", "fdp"
    };

    /** @return null se o nome é aceite; senão o código do problema */
    public static String problema(String nome) {
        String n = nome == null ? "" : nome.trim();
        if (n.length() < MINIMO) return CURTO;
        if (n.length() > MAXIMO) return LONGO;
        if (!FORMATO.matcher(n).matches() || SEPARADORES.matcher(n).matches()) return CARACTERES;
        if (RESERVADAS.matcher(n.toLowerCase(Locale.ROOT)).matches()) return RESERVADO;
        if (improprio(n)) return IMPROPRIO;
        return null;
    }

    /**
     * Nome aceite a partir de um nome qualquer (ex.: o da conta Google, que pode ser
     * longo ou ter números): tenta o nome todo, depois o primeiro e o último nome, depois
     * só o primeiro; se nada servir, devolve "Munícipe". Assim o perfil é sempre criado.
     */
    public static String sugerir(String nome) {
        if (nome == null) return OMISSAO;
        String n = nome.trim().replaceAll("\\s+", " ");
        if (problema(n) == null) return n;
        String[] p = n.split(" ");
        if (p.length >= 2) {
            String curto = p[0] + " " + p[p.length - 1];
            if (problema(curto) == null) return curto;
        }
        if (problema(p[0]) == null) return p[0];
        return OMISSAO;
    }

    static boolean improprio(String nome) {
        String s = semAcentos(nome).toLowerCase(Locale.ROOT);
        // Palavra a palavra ("cu" não apanha "Cunha") e também colado ("fodase").
        String junto = s.replaceAll("[ '-]", "");
        for (String p : PALAVROES) {
            String q = semAcentos(p);
            for (String palavra : s.split("[ '-]+")) {
                if (palavra.equals(q)) return true;
            }
            if (q.length() >= 5 && junto.contains(q)) return true;
        }
        return false;
    }

    private static String semAcentos(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
