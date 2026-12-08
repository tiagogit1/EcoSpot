package pt.ubi.ecoponto;

import android.app.Application;

import androidx.annotation.StringRes;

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
        return args.length == 0 ? app.getString(id) : app.getString(id, args);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        app = this;
        Tema.aplicar(this);
        AvisosWorker.criarCanal(this);
    }
}
