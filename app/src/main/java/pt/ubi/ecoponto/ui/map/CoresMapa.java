package pt.ubi.ecoponto.ui.map;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import pt.ubi.ecoponto.util.Rotulos;

/**
 * Chips com a cor de cada material: os filtros por cima do mapa e as etiquetas
 * dos materiais no cartão do ecoponto escolhido.
 */
final class CoresMapa {

    private CoresMapa() {
    }

    /**
     * Filtro com a cor do material: bolinha da cor à esquerda e, quando está
     * escolhido, fundo e contorno nessa cor. Fundo opaco para se ler sobre o mapa.
     */
    static void pintarFiltro(Context ctx, Chip chip, int corRes, boolean comBola) {
        int cor = ContextCompat.getColor(ctx, corRes);
        int superficie = corDoTema(ctx, com.google.android.material.R.attr.colorSurface);
        int texto = corDoTema(ctx, com.google.android.material.R.attr.colorOnSurface);
        int[][] estados = {{android.R.attr.state_checked}, {}};
        float dp = ctx.getResources().getDisplayMetrics().density;

        chip.setChipBackgroundColor(new ColorStateList(estados,
                new int[]{misturar(cor, superficie, 0.22f), superficie}));
        chip.setChipStrokeColor(new ColorStateList(estados,
                new int[]{cor, corDoTema(ctx, com.google.android.material.R.attr.colorOutlineVariant)}));
        chip.setChipStrokeWidth(dp * 1.2f);
        chip.setTextColor(texto);
        chip.setElevation(dp * 2);
        if (comBola) {
            GradientDrawable bola = bola(cor);
            bola.setStroke(Math.round(dp), 0x33000000);
            chip.setChipIcon(bola);
            chip.setChipIconSize(dp * 12);
            chip.setChipIconVisible(true);
            chip.setIconStartPadding(dp * 6);
        }
    }

    /** Etiquetas coloridas com os materiais do ecoponto escolhido (não clicáveis). */
    static void mostrarMateriais(ChipGroup grupo, String tipos) {
        grupo.removeAllViews();
        if (tipos == null) return;
        Context ctx = grupo.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;
        int superficie = corDoTema(ctx, com.google.android.material.R.attr.colorSurface);
        for (String m : tipos.split(",\\s*")) {
            if (m.isEmpty()) continue;
            int cor = ContextCompat.getColor(ctx, MarcadorEcoponto.corDe(m));
            Chip c = new Chip(ctx, null, com.google.android.material.R.attr.chipStyle);
            c.setText(Rotulos.mostrar(ctx.getResources(), m)); // a cor usa o valor guardado
            c.setClickable(false);
            c.setFocusable(false);
            c.setCheckable(false);
            c.setEnsureMinTouchTargetSize(false);
            c.setChipMinHeight(dp * 28);
            c.setTextSize(13);
            c.setChipBackgroundColor(ColorStateList.valueOf(misturar(cor, superficie, 0.18f)));
            c.setChipStrokeColor(ColorStateList.valueOf(cor));
            c.setChipStrokeWidth(dp);
            c.setChipIcon(bola(cor));
            c.setChipIconSize(dp * 10);
            c.setChipIconVisible(true);
            grupo.addView(c);
        }
    }

    /** Círculo cheio com a cor dada (sem tamanho: o chip ou o texto decide). */
    static GradientDrawable bola(int cor) {
        GradientDrawable bola = new GradientDrawable();
        bola.setShape(GradientDrawable.OVAL);
        bola.setColor(cor);
        return bola;
    }

    static int corDoTema(Context ctx, int atributo) {
        TypedValue v = new TypedValue();
        ctx.getTheme().resolveAttribute(atributo, v, true);
        return v.resourceId != 0 ? ContextCompat.getColor(ctx, v.resourceId) : v.data;
    }

    /** Mistura a cor com o fundo (0 = só fundo, 1 = só cor). */
    static int misturar(int cor, int fundo, float quanto) {
        return ColorUtils.blendARGB(fundo, cor, quanto);
    }
}
