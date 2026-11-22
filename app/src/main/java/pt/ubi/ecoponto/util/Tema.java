package pt.ubi.ecoponto.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * Tema da app escolhido nas Definições: igual ao sistema, sempre claro ou
 * sempre escuro. Guardado nas preferências e aplicado ao arrancar (EcoPontoApp).
 */
public final class Tema {

    public static final int SISTEMA = 0;
    public static final int CLARO = 1;
    public static final int ESCURO = 2;

    private static final String PREFS = "definicoes";
    private static final String CHAVE = "tema";

    private Tema() {
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int atual(Context ctx) {
        return prefs(ctx).getInt(CHAVE, SISTEMA);
    }

    /** Guarda a escolha e muda já o tema de todos os ecrãs abertos. */
    public static void escolher(Context ctx, int tema) {
        prefs(ctx).edit().putInt(CHAVE, tema).apply();
        AppCompatDelegate.setDefaultNightMode(modoNoturno(tema));
    }

    public static void aplicar(Context ctx) {
        AppCompatDelegate.setDefaultNightMode(modoNoturno(atual(ctx)));
    }

    static int modoNoturno(int tema) {
        switch (tema) {
            case CLARO:
                return AppCompatDelegate.MODE_NIGHT_NO;
            case ESCURO:
                return AppCompatDelegate.MODE_NIGHT_YES;
            default:
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
    }
}
