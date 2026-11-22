package pt.ubi.ecoponto.ui.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.R;

/**
 * Desenha o ícone de cada ecoponto com as cores dos contentores que tem
 * (amarelo, azul, verde…), dividido em fatias quando aceita vários materiais.
 * Contentores na rua são círculos; pontos de entrega dentro de lojas são
 * quadrados arredondados, para se distinguirem logo no mapa.
 */
final class MarcadorEcoponto {

    /** Materiais pela ordem da legenda, com a cor de cada um. */
    static final String[] MATERIAIS = {"Embalagens", "Papel", "Vidro", "Pilhas", "Óleos", "Roupa",
            "Equipamentos elétricos", "Lixo comum"};
    private static final int[] CORES = {R.color.ecoponto_amarelo, R.color.ecoponto_azul,
            R.color.ecoponto_verde, R.color.ecoponto_vermelho, R.color.ecoponto_laranja,
            R.color.ecoponto_roxo, R.color.ecoponto_castanho, R.color.ecoponto_verde_escuro};

    private final Context ctx;
    private final float densidade;
    private final Map<String, BitmapDescriptor> cache = new HashMap<>();

    MarcadorEcoponto(Context ctx) {
        this.ctx = ctx;
        this.densidade = ctx.getResources().getDisplayMetrics().density;
    }

    /** Cor de um material (ex.: "Papel e cartão" → azul); cinzento se não se conhecer. */
    @ColorRes
    static int corDe(String material) {
        if (material != null) {
            for (int i = 0; i < MATERIAIS.length; i++) {
                if (material.contains(MATERIAIS[i])) return CORES[i];
            }
        }
        return R.color.ecoponto_cinza;
    }

    /** Cores pela ordem da legenda. */
    static List<Integer> cores(String tipos) {
        List<Integer> r = new ArrayList<>();
        String t = tipos == null ? "" : tipos;
        for (int i = 0; i < MATERIAIS.length; i++) {
            if (t.contains(MATERIAIS[i])) r.add(CORES[i]);
        }
        if (r.isEmpty()) r.add(R.color.ecoponto_cinza);
        return r;
    }

    BitmapDescriptor icone(String tipos, boolean selecionado, boolean loja) {
        String chave = tipos + selecionado + loja;
        BitmapDescriptor emCache = cache.get(chave);
        if (emCache != null) return emCache;

        List<Integer> cores = cores(tipos);
        int lado = Math.round((selecionado ? 42 : 28) * densidade);
        float contorno = (selecionado ? 4 : 3) * densidade;
        float sombra = densidade;

        Bitmap bmp = Bitmap.createBitmap(lado, lado + Math.round(sombra), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        RectF fora = new RectF(sombra, sombra, lado - sombra, lado - sombra);
        RectF interior = new RectF(contorno, contorno, lado - contorno, lado - contorno);
        float raio = lado * 0.22f;

        // Sombra suave + contorno branco para se destacar em qualquer fundo.
        p.setColor(0x40000000);
        RectF s = new RectF(fora);
        s.offset(0, sombra);
        if (loja) c.drawRoundRect(s, raio, raio, p);
        else c.drawOval(s, p);
        p.setColor(0xFFFFFFFF);
        if (loja) c.drawRoundRect(fora, raio, raio, p);
        else c.drawOval(fora, p);

        // Fatias de cor, recortadas na forma do marcador.
        c.save();
        Path forma = new Path();
        if (loja) {
            float r = raio - (contorno - sombra);
            forma.addRoundRect(interior, r, r, Path.Direction.CW);
        } else {
            forma.addOval(interior, Path.Direction.CW);
        }
        c.clipPath(forma);
        RectF grande = new RectF(-lado, -lado, 2 * lado, 2 * lado);
        float fatia = 360f / cores.size();
        for (int i = 0; i < cores.size(); i++) {
            p.setColor(ContextCompat.getColor(ctx, cores.get(i)));
            c.drawArc(grande, -90 + i * fatia, fatia, true, p);
        }
        c.restore();

        // Ponto central branco no selecionado: realça sem esconder as cores.
        if (selecionado) {
            p.setColor(0xFFFFFFFF);
            c.drawCircle(lado / 2f, lado / 2f, lado * 0.12f, p);
        }

        BitmapDescriptor d = BitmapDescriptorFactory.fromBitmap(bmp);
        cache.put(chave, d);
        return d;
    }
}
