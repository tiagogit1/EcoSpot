package pt.ubi.ecoponto.data.model;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Ecoponto guardado em cache local (Room). Vem de uma de três fontes, que se
 * distinguem pelo intervalo do id:
 * <ul>
 *   <li>Linha da Reciclagem (Grupo EGF): id &ge; {@link #BASE_ID_EGF_LIXO}</li>
 *   <li>OpenStreetMap: id positivo abaixo disso</li>
 *   <li>Comunidade (Firestore, não guardado no Room): id negativo</li>
 * </ul>
 */
@Entity(tableName = "ecopontos", indices = {@Index("lat"), @Index("lon")})
public class Ecoponto {

    public static final long BASE_ID_EGF = 9_000_000_000_000_000L;
    /** Contentores só de lixo comum da EGF (não dão pontos: ver firestore.rules). */
    public static final long BASE_ID_EGF_LIXO = 8_500_000_000_000_000L;
    /** Contentores do lixo comum do OpenStreetMap: [20e12, 30e12) (não dão pontos). */
    public static final long BASE_ID_OSM_LIXO = 20_000_000_000_000L;
    public static final long FIM_ID_OSM_LIXO = 30_000_000_000_000L;
    /**
     * Lojas do OpenStreetMap que recebem pilhas (e, as de eletrónica e bricolage,
     * pequenos equipamentos elétricos): [40e12, 50e12).
     */
    public static final long BASE_ID_OSM_LOJA = 40_000_000_000_000L;
    public static final long FIM_ID_OSM_LOJA = 50_000_000_000_000L;

    @PrimaryKey
    public long id;
    public String nome;
    public double lat;
    public double lon;
    /** Materiais aceites, já em texto legível (ex.: "Vidro, Papel"). */
    public String tipos;
    /** true = adicionado por um munícipe na app (Firestore). */
    @Ignore
    public boolean comunidade;

    public boolean daEgf() {
        return id >= BASE_ID_EGF_LIXO;
    }

    /** Contentor só de lixo comum (indiferenciado): não dá pontos. */
    public boolean soLixoComum() {
        return (id >= BASE_ID_OSM_LIXO && id < FIM_ID_OSM_LIXO)
                || (id >= BASE_ID_EGF_LIXO && id < BASE_ID_EGF);
    }

    /** Ponto de entrega dentro de uma loja (supermercado, eletrónica, bricolage). */
    public boolean daLoja() {
        return id >= BASE_ID_OSM_LOJA && id < FIM_ID_OSM_LOJA;
    }

    /** Texto da origem dos dados, mostrado no cartão do ecoponto. */
    public String fonte() {
        if (comunidade) return "Adicionado pela comunidade";
        if (daEgf()) return "Fonte: Linha da Reciclagem (Grupo EGF)";
        if (daLoja()) return "Fonte: OpenStreetMap · as lojas que vendem pilhas têm de as receber "
                + "gratuitamente (Regulamento UE 2023/1542). Confirma junto da caixa.";
        return "Fonte: OpenStreetMap";
    }
}
