package pt.ubi.ecoponto.ui.map;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.maps.model.LatLng;
import com.google.maps.android.clustering.ClusterItem;

import pt.ubi.ecoponto.data.model.Ecoponto;

/** Um ecoponto no mapa, no formato que o ClusterManager (agrupamento) entende. */
final class ItemEcoponto implements ClusterItem {

    final Ecoponto ecoponto;
    private final LatLng posicao;

    ItemEcoponto(Ecoponto e) {
        this.ecoponto = e;
        this.posicao = new LatLng(e.lat, e.lon);
    }

    @NonNull
    @Override
    public LatLng getPosition() {
        return posicao;
    }

    @Nullable
    @Override
    public String getTitle() {
        return ecoponto.nome;
    }

    @Nullable
    @Override
    public String getSnippet() {
        return ecoponto.tipos;
    }

    @Nullable
    @Override
    public Float getZIndex() {
        return 1f;
    }
}
