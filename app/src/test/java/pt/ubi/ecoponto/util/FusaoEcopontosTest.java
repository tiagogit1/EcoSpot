package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import pt.ubi.ecoponto.data.model.Ecoponto;

public class FusaoEcopontosTest {

    private static Ecoponto ponto(long id, String nome, double lat, double lon, String tipos) {
        Ecoponto e = new Ecoponto();
        e.id = id;
        e.nome = nome;
        e.lat = lat;
        e.lon = lon;
        e.tipos = tipos;
        return e;
    }

    private static final long EGF = Ecoponto.BASE_ID_EGF + 1;

    @Test
    public void contentorDeRoupaAoLadoJuntaOsMateriaisEmVezDeDesaparecer() {
        // Caso real da Covilhã: contentor de roupa a ~10 m de um ecoponto oficial.
        Ecoponto oficial = ponto(EGF, "Ecoponto", 40.27228, -7.50023, "Embalagens, Papel e cartão, Vidro");
        Ecoponto roupa = ponto(7, "Ecoponto", 40.27236, -7.50023, "Roupa");

        List<Ecoponto> r = FusaoEcopontos.fundir(Arrays.asList(oficial, roupa));

        assertEquals(1, r.size());
        assertEquals("Embalagens, Papel e cartão, Vidro, Roupa", r.get(0).tipos);
        assertTrue(r.get(0).daEgf());
    }

    @Test
    public void duplicadoSemMateriaisNovosDesaparece() {
        Ecoponto oficial = ponto(EGF, "Ecoponto", 40.27, -7.50, "Embalagens, Papel e cartão, Vidro");
        Ecoponto igual = ponto(8, "Ecoponto", 40.27005, -7.50, "Vidro, Materiais não especificados");

        List<Ecoponto> r = FusaoEcopontos.fundir(Arrays.asList(oficial, igual));

        assertEquals(1, r.size());
        assertEquals("Embalagens, Papel e cartão, Vidro", r.get(0).tipos);
    }

    @Test
    public void pontoLongeDoOficialFica() {
        Ecoponto oficial = ponto(EGF, "Ecoponto", 40.27, -7.50, "Vidro");
        Ecoponto longe = ponto(9, "Ecoponto", 40.28, -7.50, "Roupa"); // ~1,1 km

        assertEquals(2, FusaoEcopontos.fundir(Arrays.asList(oficial, longe)).size());
    }

    @Test
    public void maquinaDeDepositoNuncaEJuntada() {
        Ecoponto oficial = ponto(EGF, "Ecoponto", 40.27, -7.50, "Vidro");
        Ecoponto maquina = ponto(10, "Máquina de depósito de embalagens", 40.27001, -7.50, "Embalagens");

        assertEquals(2, FusaoEcopontos.fundir(Arrays.asList(oficial, maquina)).size());
    }

    @Test
    public void lojaAoLadoDeUmEcopontoNuncaEJuntada() {
        // Supermercado com um ecoponto no parque: o pilhão está dentro da loja.
        Ecoponto oficial = ponto(EGF, "Ecoponto", 40.27, -7.50, "Vidro");
        Ecoponto loja = ponto(Ecoponto.BASE_ID_OSM_LOJA + 7, "Lidl · ponto de entrega",
                40.27001, -7.50, "Pilhas");

        List<Ecoponto> r = FusaoEcopontos.fundir(Arrays.asList(oficial, loja));
        assertEquals(2, r.size());
        assertEquals("Vidro", r.get(0).tipos);
        assertTrue(r.get(1).daLoja());
    }

    @Test
    public void distanciaHaversine() {
        // 0,001 graus de latitude ≈ 111 m
        assertEquals(111.2, Distancia.metros(40.0, -7.5, 40.001, -7.5), 0.5);
    }
}
