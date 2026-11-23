package pt.ubi.ecoponto.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

import pt.ubi.ecoponto.data.model.Ecoponto;

@Dao
public interface EcopontoDao {

    /** Ecopontos dentro de um retângulo (a zona visível do mapa). Usa os índices lat/lon. */
    @Query("SELECT * FROM ecopontos WHERE lat BETWEEN :minLat AND :maxLat "
            + "AND lon BETWEEN :minLon AND :maxLon LIMIT :limite")
    List<Ecoponto> naArea(double minLat, double maxLat, double minLon, double maxLon, int limite);

    /** Ecopontos com id no intervalo [desde, ate) (ex.: as lojas do OpenStreetMap). */
    @Query("SELECT * FROM ecopontos WHERE id >= :desde AND id < :ate")
    List<Ecoponto> entre(long desde, long ate);

    @Query("SELECT COUNT(*) FROM ecopontos WHERE id >= :idMinimo")
    int contarDesde(long idMinimo);

    @Query("DELETE FROM ecopontos WHERE id >= :idMinimo")
    void apagarDesde(long idMinimo);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void guardar(List<Ecoponto> ecopontos);

    @Query("DELETE FROM ecopontos WHERE id < :idLimite")
    void apagarAbaixo(long idLimite);

    /** Troca todos os ecopontos do OpenStreetMap de uma só vez (tudo ou nada). */
    @Transaction
    default void substituirOsm(List<Ecoponto> novos) {
        apagarAbaixo(Ecoponto.BASE_ID_EGF_LIXO);
        guardar(novos);
    }

    /** Troca todos os ecopontos da EGF de uma só vez (tudo ou nada). */
    @Transaction
    default void substituirEgf(List<Ecoponto> novos) {
        apagarDesde(Ecoponto.BASE_ID_EGF_LIXO);
        guardar(novos);
    }
}
