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
}
