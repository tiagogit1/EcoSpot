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
}
