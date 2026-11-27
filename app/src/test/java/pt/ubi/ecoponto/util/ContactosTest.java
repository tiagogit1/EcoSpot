package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import pt.ubi.ecoponto.data.model.Contacto;

public class ContactosTest {

    private static String ler(String caminho) throws IOException {
        return new String(Files.readAllBytes(Paths.get(caminho)), StandardCharsets.UTF_8);
    }

    private static List<Contacto> daApp() throws IOException {
        return Contactos.deJson(ler("src/main/res/raw/contactos.json"));
    }

    /** Os tipos de reporte da app (string-array tipos_report). */
    private static List<String> tiposReporte() throws IOException {
        String xml = ler("src/main/res/values/strings.xml");
        Matcher bloco = Pattern.compile("<string-array name=\"tipos_report\">([\\s\\S]*?)</string-array>").matcher(xml);
        assertTrue(bloco.find());
        List<String> tipos = new ArrayList<>();
        Matcher item = Pattern.compile("<item>([^<]+)</item>").matcher(bloco.group(1));
        while (item.find()) tipos.add(item.group(1));
        return tipos;
    }

    @Test
    public void cadaTipoDeReporteTemQuemTrata() throws IOException {
        List<Contacto> todos = daApp();
        for (String tipo : tiposReporte()) {
            assertFalse("sem contacto para " + tipo,
                    Contactos.doTema(todos, Contactos.temaReporte(tipo)).isEmpty());
        }
        assertFalse(Contactos.doTema(todos, Contactos.TEMA_VOLUMOSOS).isEmpty());
    }

    @Test
    public void contactosDaAppEstaoCompletos() throws IOException {
        for (Contacto c : daApp()) {
            assertNotNull(c.id);
            assertNotNull(c.id, c.nome);
            assertTrue(c.id, c.telefone == null || c.telefone.matches("\\d{3,9}"));
            assertTrue(c.id + " sem forma de contacto", c.telefone != null || c.email != null);
        }
    }

    @Test
    public void soAceitaSitesSeguros() {
        Contacto c = new Contacto();
        Map<String, Object> m = new HashMap<>();
        m.put("site", "http://exemplo.pt");
        Contactos.aplicar(c, m);
        assertEquals(null, c.site);
        m.put("site", "https://www.linhadareciclagem.pt/");
        Contactos.aplicar(c, m);
        assertEquals("https://www.linhadareciclagem.pt/", c.site);
    }

    @Test
    public void ordenaPelaOrdemDoTema() throws IOException {
        List<Contacto> v = Contactos.doTema(daApp(), Contactos.TEMA_VOLUMOSOS);
        for (int i = 1; i < v.size(); i++) assertTrue(v.get(i - 1).ordem <= v.get(i).ordem);
    }

    @Test
    public void correcaoDaCamaraSubstituiSoOsCamposEnviados() throws IOException {
        Map<String, Map<String, Object>> c = new HashMap<>();
        Map<String, Object> novo = new HashMap<>();
        novo.put("telefone", "275 000 000");
        c.put("linha_reciclagem", novo);
        Contacto linha = null;
        for (Contacto x : Contactos.juntar(daApp(), c)) if ("linha_reciclagem".equals(x.id)) linha = x;
        assertNotNull(linha);
        assertEquals("275000000", linha.telefone);
        assertEquals("275 000 000", linha.telefoneLegivel());
        assertEquals("Linha da Reciclagem (Resiestrela)", linha.nome); // o resto fica igual
    }

    @Test
    public void camaraPodeEsconderOuAcrescentar() throws IOException {
        Map<String, Map<String, Object>> c = new LinkedHashMap<>();
        Map<String, Object> esconder = new HashMap<>();
        esconder.put("ativo", false);
        c.put("adc_lixo_comum", esconder);
        Map<String, Object> novo = new HashMap<>();
        novo.put("nome", "Junta de Freguesia");
        novo.put("telefone", "275111222");
        novo.put("temas", Arrays.asList("volumosos"));
        c.put("junta", novo);
        Map<String, Object> incompleto = new HashMap<>();
        incompleto.put("telefone", "275111333"); // sem nome nem temas: ignorado
        c.put("sem_nome", incompleto);

        List<Contacto> todos = Contactos.juntar(daApp(), c);
        for (Contacto x : Contactos.doTema(todos, Contactos.temaReporte("Lixo fora do sítio"))) {
            assertFalse("adc_lixo_comum".equals(x.id));
        }
        boolean temJunta = false;
        for (Contacto x : Contactos.doTema(todos, Contactos.TEMA_VOLUMOSOS)) temJunta |= "junta".equals(x.id);
        assertTrue(temJunta);
        for (Contacto x : todos) assertFalse("sem_nome".equals(x.id));
    }
}
