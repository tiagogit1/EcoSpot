package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.BeforeClass;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Testa o limite real do concelho (o mesmo ficheiro que a app usa). */
public class AreaGeograficaTest {

    private static AreaGeografica covilha;

    @BeforeClass
    public static void lerLimite() throws Exception {
        String json = new String(Files.readAllBytes(
                Paths.get("src/main/assets/concelho_covilha.json")), StandardCharsets.UTF_8);
        // Lê os pares [lat,lon] sem depender do org.json do Android.
        List<double[]> pontos = new ArrayList<>();
        Matcher m = Pattern.compile("\\[(-?\\d+\\.?\\d*),(-?\\d+\\.?\\d*)\\]").matcher(json);
        while (m.find()) {
            pontos.add(new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))});
        }
        covilha = new AreaGeografica(Collections.singletonList(pontos.toArray(new double[0][])));
    }

    @Test
    public void cidadeDaCovilhaEstaDentro() {
        assertTrue(covilha.contem(40.2805, -7.5040));   // centro
        assertTrue(covilha.contem(40.2717, -7.4975));   // Alameda Pêro da Covilhã
    }

    @Test
    public void tortosendoETeixosoEstaoDentro() {
        assertTrue(covilha.contem(40.2235, -7.5165));   // Tortosendo
        assertTrue(covilha.contem(40.3120, -7.4590));   // Teixoso
    }

    @Test
    public void concelhosVizinhosEstaoFora() {
        assertFalse(covilha.contem(40.1395, -7.5025));  // Fundão (cidade)
        assertFalse(covilha.contem(40.3264, -7.6155));  // Manteigas
        assertFalse(covilha.contem(40.5373, -7.2683));  // Guarda
    }

    @Test
    public void foraDoRetanguloEstaFora() {
        assertFalse(covilha.contem(38.7223, -9.1393));  // Lisboa
    }
}
