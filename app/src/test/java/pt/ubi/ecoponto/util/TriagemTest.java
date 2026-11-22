package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;

import pt.ubi.ecoponto.util.Triagem.Contentor;

public class TriagemTest {

    @Test
    public void plasticoEMetalVaoParaOAmarelo() {
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("en:plastic-bottle"));
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Lata de alumínio"));
    }

    @Test
    public void vidroVaiParaOVerde() {
        assertEquals(EnumSet.of(Contentor.VERDE), Triagem.decidir("Garrafa de vidro"));
    }

    @Test
    public void cartaoVaiParaOAzul() {
        assertEquals(EnumSet.of(Contentor.AZUL), Triagem.decidir("Caixa de cartão"));
    }

    @Test
    public void pacoteDeBebidaVaiParaOAmareloApesarDeSerCartao() {
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Tetra Pak, carton"));
    }

    @Test
    public void embalagemMistaDevolveVariosContentores() {
        assertEquals(EnumSet.of(Contentor.AMARELO, Contentor.VERDE),
                Triagem.decidir("glass jar, metal lid"));
    }

    @Test
    public void semInformacaoDevolveVazioEDesconhecido() {
        assertTrue(Triagem.decidir("").isEmpty());
        assertTrue(Triagem.decidir(null).isEmpty());
        assertEquals(Collections.singletonList(Contentor.DESCONHECIDO), Triagem.deTexto(""));
    }

    @Test
    public void conversaoParaTextoEReversivel() {
        String texto = Triagem.paraTexto(Triagem.decidir("glass jar, metal lid"));
        assertEquals("AMARELO,VERDE", texto);
        assertEquals(Arrays.asList(Contentor.AMARELO, Contentor.VERDE), Triagem.deTexto(texto));
    }

    // ---- Casos reais do Open Food Facts (produtos mais consultados em Portugal) ----

    @Test
    public void bebidaVegetalEmCartaoCompositoVaiParaOAmarelo() {
        // Alpro: só "en:composite-carton". Antes ia, por engano, para o azul.
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("en:composite-carton en:composite-carton"));
        assertEquals(EnumSet.of(Contentor.AMARELO),
                Triagem.decidir("Composites multicouches,Tetra Pak,Sec,Brique,Carton"));
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Compósito de várias camadas,Cartão"));
    }

    @Test
    public void plasticoEmAlemaoEReconhecido() {
        assertEquals(EnumSet.of(Contentor.AMARELO),
                Triagem.decidir("en:Andere Kunststoffe,en:Kunststoff,en:Tüte"));
    }

    @Test
    public void tuboEBisnagaVaoParaOAmarelo() {
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Bisnaga en:tube"));
    }

    @Test
    public void caixaDeCartaoComPapelDeAluminioTemDoisContentores() {
        assertEquals(EnumSet.of(Contentor.AMARELO, Contentor.AZUL),
                Triagem.decidir("Cartão,Papel cartonado,Papel de aluminio en:cardboard"));
    }

    @Test
    public void garrafaDeVidroComTampaDePlastico() {
        assertEquals(EnumSet.of(Contentor.AMARELO, Contentor.VERDE),
                Triagem.decidir("Glass-bottle,Pp-lid 1 Glass Bottle"));
    }

    @Test
    public void embalagemEmCirilico() {
        assertEquals(EnumSet.of(Contentor.AZUL), Triagem.decidir("Кутия,Картон,Опаковка"));
    }

    @Test
    public void soPontoVerdeNaoDizOMaterial() {
        assertTrue(Triagem.decidir("en:Green dot en:green-dot").isEmpty());
    }

    @Test
    public void codigoDeProdutoValido() {
        assertTrue(Triagem.codigoValido("5449000000996"));   // EAN-13
        assertTrue(Triagem.codigoValido("96385074"));        // EAN-8
        org.junit.Assert.assertFalse(Triagem.codigoValido("https://exemplo.pt")); // QR
        org.junit.Assert.assertFalse(Triagem.codigoValido("1234567"));
        org.junit.Assert.assertFalse(Triagem.codigoValido(null));
    }

    // ------------------------------------------- casos reais do Open Food Facts (22/11/2026)

    private static Triagem.Parte parte(String material, String forma, String destino) {
        return new Triagem.Parte(material, forma, destino);
    }

    @Test
    public void lataDeCocaColaSoTemOsDadosPorPartes() {
        // packaging = "Unknown packaging": antes dava "Sem informação".
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Unknown packaging en:unknown-packaging",
                Arrays.asList("en:aluminium"),
                Arrays.asList(parte("en:aluminium", "en:drink-can", "en:recycle-with-plastics-metal-and-bricks"))));
    }

    @Test
    public void tuboDePringlesECartaoCompostoVaiParaOAmarelo() {
        // C/PAP 84 = cartão com plástico e alumínio: em Portugal vai para o amarelo.
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Bisnaga",
                Arrays.asList("en:pp-5-polypropylene", "xx:84-c-pap"),
                Arrays.asList(parte("xx:84-c-pap", "en:box", "en:recycle-in-paper-bin"),
                        parte("en:pp-5-polypropylene", "en:lid", "en:recycle-with-plastics"))));
    }

    @Test
    public void pacoteDeLeiteIgnoraORegraAlemaDoPapel() {
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Tetra Pak,Brick,Lid,Plastic",
                Arrays.asList("en:hdpe-2-high-density-polyethylene", "xx:84-c-pap"),
                Arrays.asList(parte("xx:84-c-pap", "en:brick", "en:recycle-in-paper-bin"))));
    }

    @Test
    public void acentosEstragadosSaoReparados() {
        assertEquals("Plástico", Triagem.reparar("PlÃ¡stico"));
        assertEquals(EnumSet.of(Contentor.AMARELO, Contentor.AZUL), Triagem.decidir("",
                Arrays.asList("es:PlÃ¡stico", "en:paper"), null));
    }

    @Test
    public void polimerosPeloNome() {
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("fr:PP 5 - Polypropylène"));
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("Saco de polietileno"));
        assertEquals(EnumSet.of(Contentor.AMARELO), Triagem.decidir("", Arrays.asList("xx:90-c-ldpe"), null));
    }

    @Test
    public void frascoDeVidroComTampaDeAco() {
        assertEquals(EnumSet.of(Contentor.AMARELO, Contentor.VERDE), Triagem.decidir("Vidro",
                null, Arrays.asList(parte("en:clear-glass", "en:jar", null), parte("en:steel", "en:lid", null))));
    }

    @Test
    public void destinoSoContaQuandoNaoHaMaterial() {
        assertEquals(EnumSet.of(Contentor.VERDE), Triagem.decidir(null, null,
                Arrays.asList(parte(null, "en:bottle", "en:recycle-in-glass-bin"))));
    }

    // ------------------------------------------------------------------ códigos

    @Test
    public void algarismoDeControloApanhaEnganos() {
        org.junit.Assert.assertFalse(Triagem.codigoValido("5449000000997")); // último algarismo trocado
        org.junit.Assert.assertFalse(Triagem.codigoValido("12345678"));
        assertTrue(Triagem.codigoValido("049000028911"));                     // UPC-A
        assertTrue(Triagem.codigoValido("04963406"));                         // UPC-E
    }

    @Test
    public void upcEExpandeParaUpcA() {
        assertEquals("049000006346", Triagem.upcEparaUpcA("04963406"));
        assertEquals(null, Triagem.upcEparaUpcA("96385074"));
    }

    @Test
    public void codigoEscritoComEspacosOuHifenes() {
        assertEquals("5449000000996", Triagem.limparCodigo(" 5 449000-000996 "));
    }

    @Test
    public void cacheComVersaoContinuaALerOsContentores() {
        assertEquals(Arrays.asList(Contentor.AMARELO, Contentor.VERDE), Triagem.deTexto("2:AMARELO,VERDE"));
    }
}
