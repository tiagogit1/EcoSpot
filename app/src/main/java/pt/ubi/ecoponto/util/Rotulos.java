package pt.ubi.ecoponto.util;

import android.content.res.Resources;

import androidx.annotation.ArrayRes;

import java.util.Arrays;

/**
 * Converte entre o rótulo mostrado (traduzido) e o valor guardado (sempre em
 * português), usando a posição nas duas listas de recursos.
 */
public final class Rotulos {

    private Rotulos() {
    }

    /** Rótulo no ecrã → valor guardado. Se não o encontrar, devolve o próprio texto. */
    public static String valor(Resources r, @ArrayRes int rotulos, @ArrayRes int valores, String rotulo) {
        return trocar(r.getStringArray(rotulos), r.getStringArray(valores), rotulo);
    }

    /** Valor guardado → rótulo no ecrã. Se não o encontrar, devolve o próprio valor. */
    public static String rotulo(Resources r, @ArrayRes int rotulos, @ArrayRes int valores, String valor) {
        return trocar(r.getStringArray(valores), r.getStringArray(rotulos), valor);
    }

    static String trocar(String[] de, String[] para, String texto) {
        int i = Arrays.asList(de).indexOf(texto);
        return i < 0 || i >= para.length ? texto : para[i];
    }
}
