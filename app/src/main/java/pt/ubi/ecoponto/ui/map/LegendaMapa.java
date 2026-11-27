package pt.ubi.ecoponto.ui.map;

import android.content.Context;

import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import pt.ubi.ecoponto.R;

/** Janela com a legenda do mapa: cor de cada material e forma das lojas. */
final class LegendaMapa {

    private LegendaMapa() {
    }

    /** Legenda: que material corresponde a cada cor dos marcadores. */
    static void mostrar(Context ctx) {
        int[][] linhas = {
                {R.color.ecoponto_amarelo, R.string.legenda_embalagens},
                {R.color.ecoponto_azul, R.string.legenda_papel},
                {R.color.ecoponto_verde, R.string.legenda_vidro},
                {R.color.ecoponto_vermelho, R.string.legenda_pilhas},
                {R.color.ecoponto_laranja, R.string.legenda_oleos},
                {R.color.ecoponto_roxo, R.string.legenda_roupa},
                {R.color.ecoponto_castanho, R.string.legenda_eletricos},
                {R.color.ecoponto_verde_escuro, R.string.legenda_lixo},
                {R.color.ecoponto_cinza, R.string.legenda_sem_info},
        };
        float dp = ctx.getResources().getDisplayMetrics().density;
        android.widget.LinearLayout lista = new android.widget.LinearLayout(ctx);
        lista.setOrientation(android.widget.LinearLayout.VERTICAL);
        lista.setPadding((int) (24 * dp), (int) (8 * dp), (int) (24 * dp), 0);
        for (int[] l : linhas) {
            android.widget.TextView t = new android.widget.TextView(ctx);
            t.setText(l[1]);
            t.setTextSize(16);
            t.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
            t.setCompoundDrawablePadding((int) (12 * dp));
            android.graphics.drawable.GradientDrawable bola =
                    CoresMapa.bola(ContextCompat.getColor(ctx, l[0]));
            bola.setSize((int) (18 * dp), (int) (18 * dp));
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(bola, null, null, null);
            lista.addView(t);
        }
        // Forma do marcador: quadrado = ponto de entrega dentro de uma loja.
        android.widget.TextView loja = new android.widget.TextView(ctx);
        loja.setText(R.string.legenda_loja);
        loja.setTextSize(16);
        loja.setPadding(0, (int) (10 * dp), 0, (int) (6 * dp));
        loja.setCompoundDrawablePadding((int) (12 * dp));
        android.graphics.drawable.GradientDrawable quadrado = new android.graphics.drawable.GradientDrawable();
        quadrado.setCornerRadius(4 * dp);
        quadrado.setColor(ContextCompat.getColor(ctx, R.color.ecoponto_vermelho));
        quadrado.setSize((int) (18 * dp), (int) (18 * dp));
        loja.setCompoundDrawablesRelativeWithIntrinsicBounds(quadrado, null, null, null);
        lista.addView(loja);
        android.widget.TextView rodape = new android.widget.TextView(ctx);
        rodape.setText(R.string.mapa_legenda_rodape);
        rodape.setPadding(0, (int) (12 * dp), 0, 0);
        lista.addView(rodape);
        new MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.mapa_legenda)
                .setView(lista)
                .setPositiveButton(R.string.ok, null)
                .show();
    }
}
