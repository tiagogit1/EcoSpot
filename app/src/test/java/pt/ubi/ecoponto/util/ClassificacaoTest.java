package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class ClassificacaoTest {

    @Test
    public void posicoes_semEmpates() {
        assertArrayEquals(new int[]{1, 2, 3}, Classificacao.posicoes(new long[]{90, 50, 10}));
    }

    @Test
    public void posicoes_empatesPartilhamALugarESaltam() {
        assertArrayEquals(new int[]{1, 2, 2, 4, 4, 6},
                Classificacao.posicoes(new long[]{100, 80, 80, 40, 40, 20}));
    }

    @Test
    public void posicoes_listaVazia() {
        assertEquals(0, Classificacao.posicoes(new long[0]).length);
    }

    @Test
    public void objetivo_alcancarQuemEstaLogoAFrente() {
        Classificacao.Objetivo o = Classificacao.objetivo(new long[]{100, 80, 60, 40}, 60);
        assertEquals(20, o.pontos);
        assertEquals(2, o.posicao);
    }

    @Test
    public void objetivo_comEmpateAFrenteVaiParaALugarPartilhado() {
        Classificacao.Objetivo o = Classificacao.objetivo(new long[]{100, 80, 80, 40}, 40);
        assertEquals(40, o.pontos);
        assertEquals(2, o.posicao);
    }

    @Test
    public void objetivo_emPrimeiroNaoHa() {
        assertNull(Classificacao.objetivo(new long[]{100, 80}, 100));
    }

    @Test
    public void objetivo_foraDoTopApontaParaOUltimo() {
        long[] top = new long[Classificacao.TOP];
        for (int i = 0; i < top.length; i++) top[i] = 500 - i * 5L; // 500 … 255
        Classificacao.Objetivo o = Classificacao.objetivo(top, 200);
        assertEquals(55, o.pontos);
        assertEquals(Classificacao.TOP, o.posicao);
    }
}
