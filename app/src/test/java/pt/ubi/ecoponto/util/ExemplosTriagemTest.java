package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Os produtos de exemplo do ecrã de triagem têm de ter códigos de barras válidos. */
public class ExemplosTriagemTest {

    private static List<String> exemplos() throws Exception {
        String xml = new String(Files.readAllBytes(Paths.get("src/main/res/values/strings.xml")),
                StandardCharsets.UTF_8);
        Matcher bloco = Pattern.compile("<string-array name=\"triagem_exemplos\"[^>]*>(.*?)</string-array>",
                Pattern.DOTALL).matcher(xml);
        assertTrue("falta a lista triagem_exemplos", bloco.find());
        List<String> r = new ArrayList<>();
        Matcher item = Pattern.compile("<item>([^<]+)</item>").matcher(bloco.group(1));
        while (item.find()) r.add(item.group(1));
        return r;
    }

    @Test
    public void todosOsExemplosTemNomeECodigoValido() throws Exception {
        List<String> lista = exemplos();
        assertTrue(lista.size() >= 4);
        for (String e : lista) {
            String[] partes = e.split("\\|");
            assertEquals("formato nome|código: " + e, 2, partes.length);
            assertTrue("código inválido: " + e, Triagem.codigoValido(partes[1]));
        }
    }
}
