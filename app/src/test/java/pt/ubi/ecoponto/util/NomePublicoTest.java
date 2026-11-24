package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class NomePublicoTest {

    @Test
    public void aceitaNomesNormais() {
        for (String n : new String[]{"Ana", "Zé Luís", "Joana D'Arc", "Ana-Rita", "Gonçalo",
                "Cunha", "Munícipe", "Cristina Picanço"}) {
            assertNull(n, NomePublico.problema(n));
        }
    }

    @Test
    public void apelidosComunsNaoSaoBloqueados() {
        for (String n : new String[]{"João Preto", "Rita Bicha", "Ana Piçarra", "Rui Picão"}) {
            assertNull(n, NomePublico.problema(n));
        }
    }

    @Test
    public void sugereNomeAceiteParaContasGoogle() {
        assertEquals("Maria Silva", NomePublico.sugerir("Maria da Conceição Fernandes Silva"));
        assertEquals("Rodrigo Ferreira", NomePublico.sugerir("  Rodrigo   Ferreira "));
        assertEquals("Tiago", NomePublico.sugerir("Tiago 2004"));
        assertEquals(NomePublico.OMISSAO, NomePublico.sugerir("xX_99_Xx"));
        assertEquals(NomePublico.OMISSAO, NomePublico.sugerir("Câmara"));
        assertEquals(NomePublico.OMISSAO, NomePublico.sugerir(null));
    }

    @Test
    public void tamanho() {
        assertEquals(NomePublico.CURTO, NomePublico.problema("Al"));
        assertEquals(NomePublico.CURTO, NomePublico.problema("   "));
        assertEquals(NomePublico.LONGO, NomePublico.problema("Abcdefghijklmnopqrstuvwxy"));
    }

    @Test
    public void soLetrasSemNumerosNemSimbolos() {
        for (String n : new String[]{"ana123", "ana@mail.pt", "***", "Ana  Rita", "Ana--Rita",
                "Ana​Rita", "😀😀😀", "-Ana", "Ana'"}) {
            assertEquals(n, NomePublico.CARACTERES, NomePublico.problema(n));
        }
    }

    @Test
    public void palavrasReservadas() {
        for (String n : new String[]{"Câmara Covilhã", "Admin", "Gestor Rui", "EcoSpot Oficial",
                "Resiestrela", "Moderador"}) {
            assertEquals(n, NomePublico.RESERVADO, NomePublico.problema(n));
        }
    }

    @Test
    public void palavroesMesmoComAcentosOuColados() {
        for (String n : new String[]{"Merda", "Filho da Puta", "FODASE", "Estúpido", "Ana Cona"}) {
            assertEquals(n, NomePublico.IMPROPRIO, NomePublico.problema(n));
        }
    }
}
