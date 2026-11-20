package pt.ubi.ecoponto.data.repo;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.remote.EgfResponse;

/** Dá aos testes acesso ao conversor (visibilidade de pacote). */
public final class EcopontoRepositoryTestAccess {
    private EcopontoRepositoryTestAccess() {
    }

    public static Ecoponto deEgf(EgfResponse.Local l) {
        return EcopontoRepository.deEgf(l);
    }
}
