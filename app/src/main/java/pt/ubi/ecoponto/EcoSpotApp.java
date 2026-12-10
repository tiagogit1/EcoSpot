package pt.ubi.ecoponto;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import pt.ubi.ecoponto.util.AvisosWorker;
import pt.ubi.ecoponto.util.Tema;

/** Arranque da app: aplica o tema escolhido, cria o canal das notificações e dá acesso aos textos. */
public class EcoSpotApp extends Application {

    private static EcoSpotApp app;

    /**
     * Texto traduzido para quem não tem um Context à mão (os repositórios).
     * Fora da app (testes na JVM) devolve só o número do recurso.
     */
    public static String texto(@StringRes int id, Object... args) {
        if (app == null) return "#" + id;
        Context c = naLingua(app);
        return args.length == 0 ? c.getString(id) : c.getString(id, args);
    }

    /**
     * Contexto na língua escolhida nas Definições. A partir do Android 13 o sistema
     * já aplica essa língua à aplicação toda; antes disso o AppCompat só a aplica
     * aos ecrãs, e os textos pedidos fora deles (repositórios, avisos) ficavam na
     * língua do telemóvel.
     */
    public static Context naLingua(Context c) {
        LocaleListCompat escolhida = AppCompatDelegate.getApplicationLocales();
        if (Build.VERSION.SDK_INT >= 33 || escolhida.isEmpty()) return c;
        Configuration conf = new Configuration(c.getResources().getConfiguration());
        conf.setLocales(LocaleList.forLanguageTags(escolhida.toLanguageTags()));
        return c.createConfigurationContext(conf);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        app = this;
        if (BuildConfig.USAR_EMULADOR) {
            // 10.0.2.2 é o computador visto do emulador Android (ver testes-regras/dados-demo.mjs).
            com.google.firebase.auth.FirebaseAuth.getInstance().useEmulator("10.0.2.2", 9099);
            com.google.firebase.firestore.FirebaseFirestore.getInstance().useEmulator("10.0.2.2", 8080);
        }
        Tema.aplicar(this);
        AvisosWorker.criarCanal(this);
    }
}
