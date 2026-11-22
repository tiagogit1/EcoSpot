package pt.ubi.ecoponto.ui.map;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.maps.android.clustering.Cluster;
import com.google.maps.android.clustering.ClusterManager;
import com.google.maps.android.clustering.view.DefaultClusterRenderer;

import pt.ubi.ecoponto.R;

/**
 * Desenha cada ecoponto com o ícone de cores dos materiais e os grupos com o
 * número de ecopontos, na cor da app. O ecoponto selecionado fica maior.
 */
final class RenderizadorEcopontos extends DefaultClusterRenderer<ItemEcoponto> {

    /** A partir de quantos ecopontos juntos se mostra um grupo. */
    private static final int MINIMO_GRUPO = 5;

    private final MarcadorEcoponto icones;
    private final int corGrupo;
    private long selecionadoId = Long.MIN_VALUE;

    RenderizadorEcopontos(Context ctx, GoogleMap mapa, ClusterManager<ItemEcoponto> gestor,
                          MarcadorEcoponto icones) {
        super(ctx, mapa, gestor);
        this.icones = icones;
        this.corGrupo = ContextCompat.getColor(ctx, R.color.verde);
        setMinClusterSize(MINIMO_GRUPO);
    }

    void setSelecionado(long id) {
        selecionadoId = id;
    }

    @Override
    protected void onBeforeClusterItemRendered(@NonNull ItemEcoponto item,
                                               @NonNull MarkerOptions opcoes) {
        boolean escolhido = item.ecoponto.id == selecionadoId;
        opcoes.icon(icones.icone(item.ecoponto.tipos, escolhido, item.ecoponto.daLoja()))
                .anchor(0.5f, 0.5f)
                .zIndex(escolhido ? 2f : 1f)
                .title(item.ecoponto.nome);
    }

    @Override
    protected void onClusterItemUpdated(@NonNull ItemEcoponto item, @NonNull Marker marcador) {
        boolean escolhido = item.ecoponto.id == selecionadoId;
        marcador.setIcon(icones.icone(item.ecoponto.tipos, escolhido, item.ecoponto.daLoja()));
        marcador.setZIndex(escolhido ? 2f : 1f);
    }

    @Override
    protected boolean shouldRenderAsCluster(@NonNull Cluster<ItemEcoponto> grupo) {
        return grupo.getSize() >= MINIMO_GRUPO;
    }

    @Override
    public int getColor(int tamanhoGrupo) {
        return corGrupo;
    }
}
