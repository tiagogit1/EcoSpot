package pt.ubi.ecoponto.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

import pt.ubi.ecoponto.data.model.ProdutoCache;

@Dao
public interface ProdutoDao {
    @Query("SELECT * FROM produtos WHERE codigo = :codigo")
    ProdutoCache porCodigo(String codigo);

    @Query("SELECT * FROM produtos ORDER BY consultadoEm DESC LIMIT 20")
    List<ProdutoCache> historico();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void guardar(ProdutoCache produto);
}
