package pt.ubi.ecoponto;

import android.app.Application;

import pt.ubi.ecoponto.util.AvisosWorker;
import pt.ubi.ecoponto.util.Tema;

/** Arranque da app: aplica o tema escolhido e cria o canal das notificações. */
public class EcoSpotApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Tema.aplicar(this);
        AvisosWorker.criarCanal(this);
    }
}
