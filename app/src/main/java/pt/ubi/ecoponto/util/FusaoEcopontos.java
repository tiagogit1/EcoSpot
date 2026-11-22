package pt.ubi.ecoponto.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import pt.ubi.ecoponto.data.model.Ecoponto;

/**
 * Junta os ecopontos das duas fontes (Linha da Reciclagem/EGF e OpenStreetMap).
 *
 * Um ponto do OpenStreetMap a menos de {@link #MESMO_LOCAL_METROS} de um ponto
 * oficial é tratado como o mesmo local: não aparece em duplicado, mas os
 * materiais que só o OpenStreetMap conhece (ex.: contentor de roupa ao lado do
 * ecoponto) são acrescentados ao ponto oficial em vez de se perderem.
 *
 * Lógica pura (sem Android), coberta por testes unitários.
 */
public final class FusaoEcopontos {

    public static final double MESMO_LOCAL_METROS = 25;
    private static final String SEM_INFO = "Materiais não especificados";
    /** Tamanho da célula da grelha (≈ 25 m em latitude), para não comparar todos com todos. */
    private static final double CELULA = 0.00025;

    private FusaoEcopontos() {
    }

    public static List<Ecoponto> fundir(List<Ecoponto> lista) {
        // 1. Grelha com os pontos oficiais.
        Map<String, List<Ecoponto>> grelha = new HashMap<>();
        Map<Long, Set<String>> materiaisOficiais = new LinkedHashMap<>();
        for (Ecoponto e : lista) {
            if (!e.daEgf()) continue;
            grelha.computeIfAbsent(celula(e.lat, e.lon), k -> new ArrayList<>()).add(e);
            materiaisOficiais.put(e.id, materiais(e.tipos));
        }

        // 2. Cada ponto do OpenStreetMap: ou junta-se a um oficial próximo, ou fica.
        List<Ecoponto> soOsm = new ArrayList<>();
        for (Ecoponto e : lista) {
            if (e.daEgf()) continue;
            Ecoponto oficial = maisProximoOficial(e, grelha);
            // As máquinas de depósito são equipamentos à parte: mostram-se sempre.
            boolean maquina = e.nome != null && e.nome.startsWith("Máquina");
            // As lojas também: o pilhão está lá dentro, não no ecoponto da rua.
            if (oficial == null || maquina || e.daLoja()) {
                soOsm.add(e);
            } else {
                for (String m : materiais(e.tipos)) {
                    if (!SEM_INFO.equals(m)) materiaisOficiais.get(oficial.id).add(m);
                }
            }
        }

        // 3. Resultado: oficiais (com os materiais acrescentados) + os do OpenStreetMap que ficaram.
        List<Ecoponto> r = new ArrayList<>(lista.size());
        for (Ecoponto e : lista) {
            if (!e.daEgf()) continue;
            String tipos = String.join(", ", materiaisOficiais.get(e.id));
            r.add(tipos.equals(e.tipos) ? e : copiaCom(e, tipos));
        }
        r.addAll(soOsm);
        return r;
    }

    private static Ecoponto maisProximoOficial(Ecoponto e, Map<String, List<Ecoponto>> grelha) {
        long cy = Math.round(e.lat / CELULA), cx = Math.round(e.lon / CELULA);
        Ecoponto melhor = null;
        double melhorDist = MESMO_LOCAL_METROS;
        for (long y = cy - 1; y <= cy + 1; y++) {
            for (long x = cx - 1; x <= cx + 1; x++) {
                List<Ecoponto> vizinhos = grelha.get(y + ":" + x);
                if (vizinhos == null) continue;
                for (Ecoponto o : vizinhos) {
                    double d = Distancia.metros(e.lat, e.lon, o.lat, o.lon);
                    if (d < melhorDist) {
                        melhorDist = d;
                        melhor = o;
                    }
                }
            }
        }
        return melhor;
    }

    private static String celula(double lat, double lon) {
        return Math.round(lat / CELULA) + ":" + Math.round(lon / CELULA);
    }

    /** "Vidro, Papel e cartão" -> {Vidro, Papel e cartão}, mantendo a ordem. */
    static Set<String> materiais(String tipos) {
        Set<String> r = new LinkedHashSet<>();
        if (tipos == null) return r;
        for (String t : tipos.split(",")) {
            String s = t.trim();
            if (!s.isEmpty()) r.add(s);
        }
        return r;
    }

    private static Ecoponto copiaCom(Ecoponto e, String tipos) {
        Ecoponto c = new Ecoponto();
        c.id = e.id;
        c.nome = e.nome;
        c.lat = e.lat;
        c.lon = e.lon;
        c.tipos = tipos;
        c.comunidade = e.comunidade;
        return c;
    }
}
