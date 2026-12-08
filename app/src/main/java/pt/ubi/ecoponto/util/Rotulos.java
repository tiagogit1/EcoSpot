package pt.ubi.ecoponto.util;

import android.content.res.Resources;

import androidx.annotation.ArrayRes;

import java.util.Arrays;

import pt.ubi.ecoponto.R;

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

    /** Pares (rótulos traduzidos, valores guardados) de tudo o que se mostra vindo do Firestore. */
    static final int[][] PARES = {
            {R.array.filtros_materiais, R.array.valores_materiais},
            {R.array.tipos_report, R.array.valores_tipos_report},
            {R.array.tipos_volumosos, R.array.valores_tipos_volumosos},
            {R.array.estados, R.array.valores_estados},
            {R.array.rotulos_extra, R.array.valores_extra},
    };

    /**
     * Texto a mostrar para um valor guardado (material, tipo de pedido, estado...),
     * na língua do telemóvel. Valores desconhecidos aparecem tal como estão.
     */
    public static String mostrar(Resources r, String valor) {
        if (valor == null) return null;
        for (int[] par : PARES) {
            String[] valores = r.getStringArray(par[1]);
            int i = Arrays.asList(valores).indexOf(valor);
            if (i >= 0) {
                String[] rotulos = r.getStringArray(par[0]);
                return i < rotulos.length ? rotulos[i] : valor;
            }
        }
        return valor;
    }

    static String trocar(String[] de, String[] para, String texto) {
        int i = Arrays.asList(de).indexOf(texto);
        return i < 0 || i >= para.length ? texto : para[i];
    }
}
