package pt.ubi.ecoponto.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.util.Base64;

import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/** Redução e codificação das fotografias dos reportes. Usar fora da thread principal. */
public final class Imagens {

    private Imagens() {
    }

    /** Lê a fotografia já reduzida (lado maior ≈ ladoMax) e com a orientação corrigida. */
    public static Bitmap ler(File ficheiro, int ladoMax) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(ficheiro.getPath(), o);
        int maior = Math.max(o.outWidth, o.outHeight);
        if (maior <= 0) throw new IOException("Fotografia inválida");

        // 1.º passo: redução por potências de 2 para não carregar a imagem inteira em memória.
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (maior / (o.inSampleSize * 2) >= ladoMax) o.inSampleSize *= 2;
        Bitmap bmp = BitmapFactory.decodeFile(ficheiro.getPath(), o);
        if (bmp == null) throw new IOException("Fotografia inválida");

        // 2.º passo: escala exata + rotação indicada nos metadados EXIF.
        float escala = Math.min(1f, (float) ladoMax / Math.max(bmp.getWidth(), bmp.getHeight()));
        Matrix m = new Matrix();
        m.postScale(escala, escala);
        m.postRotate(new ExifInterface(ficheiro.getPath()).getRotationDegrees());
        return Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
    }

    /** JPEG comprimido em Base64, pequeno o suficiente para caber num documento Firestore. */
    public static String paraBase64(Bitmap bmp) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 60, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }
}
