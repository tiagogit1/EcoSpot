package pt.ubi.ecoponto.util;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

/**
 * Língua da app escolhida nas Definições: português ou inglês. Enquanto a pessoa
 * não escolhe, a app segue a língua do telemóvel (inglês se for inglês, português
 * em todos os outros casos). O AppCompat guarda a escolha (autoStoreLocales no
 * manifesto, para Android anterior ao 13) e aplica-a a todos os ecrãs.
 */
public final class Lingua {

    public static final int PORTUGUES = 0;
    public static final int INGLES = 1;

    private Lingua() {
    }

    public static int atual() {
        LocaleListCompat escolhida = AppCompatDelegate.getApplicationLocales();
        Locale l = escolhida.isEmpty() ? null : escolhida.get(0);
        if (l == null) l = Locale.getDefault();
        return "en".equals(l.getLanguage()) ? INGLES : PORTUGUES;
    }

    /** Guarda a escolha e volta a abrir os ecrãs na nova língua. */
    public static void escolher(int lingua) {
        AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(lingua == INGLES ? "en" : "pt-PT"));
    }
}
