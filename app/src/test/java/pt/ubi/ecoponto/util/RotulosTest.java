package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import pt.ubi.ecoponto.data.repo.GestaoRepository;

/**
 * As listas traduzidas e as de valores guardados ligam-se pela posição, por isso
 * têm de ter o mesmo tamanho em todas as línguas. Se não tiverem, a app grava o
 * valor errado no Firestore sem dar erro.
 */
public class RotulosTest {

    /** Pares (rótulos, valores), na mesma ordem que Rotulos.PARES. */
    private static final String[][] PARES = {
            {"filtros_materiais", "valores_materiais"},
            {"tipos_report", "valores_tipos_report"},
            {"tipos_volumosos", "valores_tipos_volumosos"},
            {"estados", "valores_estados"},
            {"rotulos_extra", "valores_extra"},
    };

    private static String ler(String caminho) throws IOException {
        return new String(Files.readAllBytes(Paths.get(caminho)), StandardCharsets.UTF_8);
    }

    private static List<String> lista(String ficheiro, String nome) throws IOException {
        Matcher bloco = Pattern.compile("<string-array name=\"" + nome + "\"[^>]*>([\\s\\S]*?)</string-array>")
                .matcher(ler("src/main/res/" + ficheiro));
        assertTrue(nome + " em falta em " + ficheiro, bloco.find());
        List<String> itens = new ArrayList<>();
        Matcher item = Pattern.compile("<item>([^<]*)</item>").matcher(bloco.group(1));
        while (item.find()) itens.add(item.group(1).replace("\\'", "'"));
        return itens;
    }

    @Test
    public void listasTraduzidasTemOTamanhoDosValores() throws IOException {
        for (String[] par : PARES) {
            int n = lista("values/arrays_valores.xml", par[1]).size();
            assertEquals(par[0] + " (pt)", n, lista("values/strings.xml", par[0]).size());
            assertEquals(par[0] + " (en)", n, lista("values-en/strings.xml", par[0]).size());
        }
    }

    @Test
    public void emPortuguesORotuloEOProprioValor() throws IOException {
        for (String[] par : PARES) {
            assertEquals(par[0], lista("values/arrays_valores.xml", par[1]),
                    lista("values/strings.xml", par[0]));
        }
    }

    @Test
    public void valoresNaoSeRepetemEntreListas() throws IOException {
        List<String> todos = new ArrayList<>();
        for (String[] par : PARES) todos.addAll(lista("values/arrays_valores.xml", par[1]));
        assertEquals(todos.size(), new LinkedHashSet<>(todos).size());
    }

    @Test
    public void estadosCoincidemComOsDoGestor() throws IOException {
        List<String> valores = lista("values/arrays_valores.xml", "valores_estados");
        List<String> esperados = new ArrayList<>(Arrays.asList(GestaoRepository.ESTADOS_REPORTE));
        for (String e : GestaoRepository.ESTADOS_RECOLHA) if (!esperados.contains(e)) esperados.add(e);
        assertEquals(esperados, valores);
    }

    @Test
    public void trocaPelaPosicaoOuDevolveOTexto() {
        String[] pt = {"Vidro", "Pilhas"};
        String[] en = {"Glass", "Batteries"};
        assertEquals("Pilhas", Rotulos.trocar(en, pt, "Batteries"));
        assertEquals("Glass", Rotulos.trocar(pt, en, "Vidro"));
        assertEquals("Outro", Rotulos.trocar(en, pt, "Outro"));
        assertArrayEquals(pt, new String[]{Rotulos.trocar(en, pt, "Glass"), "Pilhas"});
    }
}
