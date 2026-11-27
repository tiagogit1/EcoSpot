package pt.ubi.ecoponto.data.repo;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/** A entrada do ranking só é reescrita quando está diferente do perfil. */
public class EspelhoRankingTest {

    private static Map<String, Object> m(Object... kv) {
        Map<String, Object> r = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) r.put((String) kv[i], kv[i + 1]);
        return r;
    }

    @Test
    public void iguais_numerosDeTiposDiferentes() {
        assertTrue(EspelhoRanking.iguais(m("nome", "Ana", "pontos", 40), m("nome", "Ana", "pontos", 40L)));
    }

    @Test
    public void iguais_pontosDiferentes() {
        assertFalse(EspelhoRanking.iguais(m("nome", "Ana", "pontos", 40L), m("nome", "Ana", "pontos", 60L)));
    }

    @Test
    public void iguais_campoAMaisOuAMenos() {
        assertFalse(EspelhoRanking.iguais(m("nome", "Ana"), m("nome", "Ana", "freguesia", "Paul")));
        assertFalse(EspelhoRanking.iguais(m("nome", "Ana", "freguesia", "Paul"), m("nome", "Ana")));
    }

    @Test
    public void iguais_semEntrada() {
        assertFalse(EspelhoRanking.iguais(m("nome", "Ana"), null));
    }
}
