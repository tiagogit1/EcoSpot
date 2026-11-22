package pt.ubi.ecoponto.ui.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.model.BitmapDescriptor;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.R;

/**
 * Desenha o ícone de cada ecoponto: um círculo com as cores dos contentores que
 * tem (amarelo, azul, verde…), dividido em fatias quando aceita vários materiais.
 */
final class MarcadorEcoponto {

    private final Context ctx;
    private final float densidade;
    private final Map<String, BitmapDescriptor> cache = new HashMap<>();

    MarcadorEcoponto(Context ctx) {
        this.ctx = ctx;
        this.densidade = ctx.getResources().getDisplayMetrics().density;
    }

    /** Cores pela ordem em que aparecem no texto de materiais. */
    List<Integer> cores(String tipos) {
        List<Integer> r = new ArrayList<>();
        String t = tipos == null ? "" : tipos;
        if (t.contains("Embalagens")) r.add(R.color.ecoponto_amarelo);
        if (t.contains("Papel")) r.add(R.color.ecoponto_azul);
        if (t.contains("Vidro")) r.add(R.color.ecoponto_verde);
        if (t.contains("Pilhas")) r.add(R.color.ecoponto_vermelho);
        if (t.contains("Óleos")) r.add(R.color.ecoponto_laranja);
        if (t.contains("Roupa")) r.add(R.color.ecoponto_roxo);
        if (t.contains("Lixo comum")) r.add(R.color.ecoponto_verde_escuro);
        if (r.isEmpty()) r.add(R.color.ecoponto_cinza);
        return r;
    }

    BitmapDescriptor icone(String tipos, boolean selecionado) {
        String chave = tipos + selecionado;
        BitmapDescriptor emCache = cache.get(chave);
        if (emCache != null) return emCache;

        List<Integer> cores = cores(tipos);
        int lado = Math.round((selecionado ? 40 : 28) * densidade);
        float contorno = (selecionado ? 4 : 3) * densidade;

        Bitmap bmp = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Sombra suave + contorno branco para se destacar em qualquer fundo.
        p.setColor(0x40000000);
        c.drawCircle(lado / 2f, lado / 2f + densidade, lado / 2f - densidade, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(lado / 2f, lado / 2f, lado / 2f - densidade, p);

        RectF interior = new RectF(contorno, contorno, lado - contorno, lado - contorno);
        float fatia = 360f / cores.size();
        for (int i = 0; i < cores.size(); i++) {
            p.setColor(ContextCompat.getColor(ctx, cores.get(i)));
            c.drawArc(interior, -90 + i * fatia, fatia, true, p);
        }

        BitmapDescriptor d = BitmapDescriptorFactory.fromBitmap(bmp);
        cache.put(chave, d);
        return d;
    }
}
