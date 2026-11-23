package pt.ubi.ecoponto.data.repo;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.remote.EgfResponse;

/** Dá aos testes acesso ao conversor (visibilidade de pacote). */
public final class EcopontoRepositoryTestAccess {
    private EcopontoRepositoryTestAccess() {
    }

    public static String tipos(java.util.Map<String, String> tags) {
        return EcopontoRepository.tipos(tags);
    }

    public static boolean lojaConhecida(java.util.Map<String, String> tags) {
        return EcopontoRepository.lojaConhecida(tags);
    }

    public static String lojasNomes() {
        return EcopontoRepository.LOJAS_NOMES;
    }

    public static Ecoponto deEgf(EgfResponse.Local l) {
        return EcopontoRepository.deEgf(l);
    }
}
