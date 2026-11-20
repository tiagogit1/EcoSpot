package pt.ubi.ecoponto.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.model.ProdutoCache;

/** Base de dados local usada como cache das respostas das APIs remotas. */
@Database(entities = {Ecoponto.class, ProdutoCache.class}, version = 3, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    private static volatile AppDatabase instancia;

    public abstract EcopontoDao ecopontos();

    public abstract ProdutoDao produtos();

    public static AppDatabase get(Context ctx) {
        if (instancia == null) {
            synchronized (AppDatabase.class) {
                if (instancia == null) {
                    instancia = Room.databaseBuilder(ctx.getApplicationContext(),
                            AppDatabase.class, "ecoponto.db")
                            // É só uma cache: numa mudança de esquema volta a descarregar.
                            .fallbackToDestructiveMigration(true)
                            .build();
                }
            }
        }
        return instancia;
    }
}
