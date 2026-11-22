package pt.ubi.ecoponto.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.remote.EgfResponse;
import pt.ubi.ecoponto.data.repo.EcopontoRepositoryTestAccess;

public class EgfTest {

    private static EgfResponse.Local local(String tipo, String lat, String lon) {
        EgfResponse.Local l = new EgfResponse.Local();
        l.id = 123;
        l.type = tipo;
        l.latitude = lat;
        l.longitude = lon;
        return l;
    }

    @Test
    public void ecopontoTemOsTresContentores() {
        Ecoponto e = EcopontoRepositoryTestAccess.deEgf(local("Ecoponto", "40.2807", "-7.49182"));
        assertEquals("Embalagens, Papel e cartão, Vidro", e.tipos);
        assertEquals(40.2807, e.lat, 1e-9);
        assertTrue(e.daEgf());
    }

    @Test
    public void vidraoSoAceitaVidro() {
        assertEquals("Vidro",
                EcopontoRepositoryTestAccess.deEgf(local("Vidrão", "40.28", "-7.50")).tipos);
    }

    @Test
    public void ignoraCoordenadasInvalidasELocaisPrivados() {
        assertNull(EcopontoRepositoryTestAccess.deEgf(local("Ecoponto", "abc", "-7.5")));
        assertNull(EcopontoRepositoryTestAccess.deEgf(local("Particulares e Provisórios", "40.2", "-7.5")));
    }

    @Test
    public void ecopontoComRsuIncluiOContentorDoLixoComum() {
        Ecoponto e = EcopontoRepositoryTestAccess.deEgf(local("RSU e Ecoponto", "40.2807", "-7.49182"));
        assertEquals("Embalagens, Papel e cartão, Vidro, Lixo comum", e.tipos);
    }

    @Test
    public void contentorSoDeRsuELixoComum() {
        Ecoponto e = EcopontoRepositoryTestAccess.deEgf(local("RSU", "40.2807", "-7.49182"));
        assertEquals("Lixo comum", e.tipos);
        assertEquals("Contentor do lixo comum", e.nome);
    }

    @Test
    public void contentorDoOpenStreetMapELixoComum() {
        java.util.Map<String, String> t = new java.util.HashMap<>();
        t.put("amenity", "waste_disposal");
        assertEquals("Lixo comum", EcopontoRepositoryTestAccess.tipos(t));
    }
}
