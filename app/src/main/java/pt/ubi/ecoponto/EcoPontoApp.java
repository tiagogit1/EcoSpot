package pt.ubi.ecoponto;

import android.app.Application;

import pt.ubi.ecoponto.util.Tema;

/** Arranque da app: aplica o tema (claro/escuro) escolhido nas Definições. */
public class EcoPontoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Tema.aplicar(this);
    }
}
