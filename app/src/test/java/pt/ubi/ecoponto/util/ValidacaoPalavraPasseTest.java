package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import pt.ubi.ecoponto.ui.profile.ValidacaoPalavraPasse;

public class ValidacaoPalavraPasseTest {

    private static String p(String atual, String nova, String repetir) {
        return ValidacaoPalavraPasse.problema(atual, nova, repetir, 8);
    }

    @Test
    public void aceitaPalavraPasseBoa() {
        assertNull(p("antiga123", "Reciclar2026", "Reciclar2026"));
    }

    @Test
    public void exigeAPalavraPasseAtual() {
        assertEquals(ValidacaoPalavraPasse.FALTA_ATUAL, p("", "Reciclar2026", "Reciclar2026"));
    }

    @Test
    public void recusaCurtasESemNumeros() {
        assertEquals(ValidacaoPalavraPasse.CURTA, p("antiga123", "abc12", "abc12"));
        assertEquals(ValidacaoPalavraPasse.FRACA, p("antiga123", "reciclagem", "reciclagem"));
    }

    @Test
    public void recusaIgualAAtualEConfirmacaoDiferente() {
        assertEquals(ValidacaoPalavraPasse.IGUAL, p("antiga123", "antiga123", "antiga123"));
        assertEquals(ValidacaoPalavraPasse.DIFERENTES, p("antiga123", "Reciclar2026", "Reciclar2027"));
    }
}
