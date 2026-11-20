package pt.ubi.ecoponto.ui.common;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Ajuda para ecrãs edge-to-edge (obrigatório a partir do Android 15). */
public final class Ecra {

    private Ecra() {
    }

    /**
     * Afasta o conteúdo das barras do sistema e do teclado.
     *
     * @param barraInferior false quando outra vista (ex.: BottomNavigationView)
     *                      já trata da barra de navegação do sistema.
     */
    public static void ajustarMargens(View raiz, boolean barraInferior) {
        ViewCompat.setOnApplyWindowInsetsListener(raiz, (v, insets) -> {
            Insets barras = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets teclado = insets.getInsets(WindowInsetsCompat.Type.ime());
            int fundo = barraInferior ? Math.max(barras.bottom, teclado.bottom) : teclado.bottom;
            v.setPadding(barras.left, barras.top, barras.right, fundo);
            return insets;
        });
    }
}
