package pt.ubi.ecoponto.data.repo;

/** Resposta assíncrona dos repositórios. */
public interface Callback<T> {
    /** erro == null significa sucesso. Chamado na thread principal. */
    void onResult(T valor, String erro);
}
