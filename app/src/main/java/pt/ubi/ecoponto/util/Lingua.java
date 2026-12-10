package pt.ubi.ecoponto.util;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

/**
 * Língua da app escolhida nas Definições: a do sistema, português ou inglês.
 * O AppCompat guarda a escolha (autoStoreLocales no manifesto, para Android
 * anterior ao 13) e aplica-a a todos os ecrãs.
 */
public final class Lingua {

    public static final int SISTEMA = 0;
    public static final int PORTUGUES = 1;
    public static final int INGLES = 2;

    private Lingua() {
    }

    public static int atual() {
        LocaleListCompat escolhida = AppCompatDelegate.getApplicationLocales();
        if (escolhida.isEmpty() || escolhida.get(0) == null) return SISTEMA;
        return "en".equals(escolhida.get(0).getLanguage()) ? INGLES : PORTUGUES;
    }

    /** Guarda a escolha e volta a abrir os ecrãs na nova língua. */
    public static void escolher(int lingua) {
        AppCompatDelegate.setApplicationLocales(lingua == PORTUGUES
                ? LocaleListCompat.forLanguageTags("pt-PT")
                : lingua == INGLES ? LocaleListCompat.forLanguageTags("en")
                : LocaleListCompat.getEmptyLocaleList());
    }
}
