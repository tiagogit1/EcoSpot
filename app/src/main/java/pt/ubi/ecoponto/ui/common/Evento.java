package pt.ubi.ecoponto.ui.common;

import androidx.annotation.Nullable;

/**
 * Valor para um LiveData que só deve ser tratado uma vez (ex.: uma mensagem Toast).
 * Depois de uma rotação o LiveData volta a entregar o último valor; com Evento a
 * mensagem não se repete. Substitui o truque antigo de pôr o LiveData a null.
 */
public class Evento<T> {

    private final T conteudo;
    private boolean tratado;

    public Evento(T conteudo) {
        this.conteudo = conteudo;
    }

    /** Devolve o conteúdo na primeira chamada e null nas seguintes. */
    @Nullable
    public T porTratar() {
        if (tratado) return null;
        tratado = true;
        return conteudo;
    }
}
