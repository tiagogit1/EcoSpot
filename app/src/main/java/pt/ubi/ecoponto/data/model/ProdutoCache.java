package pt.ubi.ecoponto.data.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Produto já consultado no scanner de triagem, guardado para funcionar offline. */
@Entity(tableName = "produtos")
public class ProdutoCache {
    @PrimaryKey
    @NonNull
    public String codigo = "";
    public String nome;
    /** Nomes do enum Triagem.Contentor separados por vírgulas. */
    public String contentores;
    public long consultadoEm;
}
