package pt.ubi.ecoponto.ui.map;

import android.content.Context;
import android.location.Location;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.gms.maps.model.LatLng;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.ui.common.Convidado;
import pt.ubi.ecoponto.ui.common.EmailPorConfirmar;

/** Pergunta que materiais tem o ecoponto que a pessoa quer acrescentar ao mapa. */
final class NovoEcopontoDialogo {

    /** Só se pode acrescentar perto de onde se está: evita registos inventados. */
    static final float DISTANCIA_MAX = 100f;

    private NovoEcopontoDialogo() {
    }

    /**
     * Toque longo no mapa: adicionar um ecoponto que não aparece. Só para contas
     * registadas, dentro do concelho e perto de onde a pessoa está.
     *
     * @param posicao onde a pessoa está (null = ainda sem GPS)
     */
    static void pedir(Fragment f, MapViewModel vm, LatLng ponto, @Nullable Location posicao) {
        Context ctx = f.requireContext();
        if (Convidado.ativo(ctx)) {
            Convidado.pedirConta(f.requireActivity(), R.string.convidado_adicionar);
            return;
        }
        if (!EmailPorConfirmar.verificar(f.requireActivity())) return;
        if (posicao == null) {
            Toast.makeText(ctx, R.string.mapa_espera_gps, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!vm.concelho.contem(ponto.latitude, ponto.longitude)) {
            Toast.makeText(ctx, R.string.mapa_so_concelho, Toast.LENGTH_LONG).show();
            return;
        }
        float[] d = new float[1];
        Location.distanceBetween(posicao.getLatitude(), posicao.getLongitude(),
                ponto.latitude, ponto.longitude, d);
        // Só se pode adicionar perto de onde se está: evita registos inventados.
        if (d[0] > DISTANCIA_MAX) {
            Toast.makeText(ctx, ctx.getString(R.string.mapa_adicionar_longe,
                    DISTANCIA_MAX), Toast.LENGTH_LONG).show();
            return;
        }
        String[] materiais = ctx.getResources().getStringArray(R.array.filtros_materiais);
        String[] valores = ctx.getResources().getStringArray(R.array.valores_materiais);
        boolean[] escolhidos = new boolean[materiais.length];
        new MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.mapa_adicionar_titulo)
                .setMultiChoiceItems(materiais, escolhidos, (dlg, i, marcado) -> escolhidos[i] = marcado)
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.adicionar, (dlg, w) -> {
                    List<String> tipos = new ArrayList<>();
                    for (int i = 0; i < materiais.length; i++) if (escolhidos[i]) tipos.add(valores[i]);
                    if (tipos.isEmpty()) {
                        Toast.makeText(ctx, R.string.mapa_escolhe_material,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    vm.adicionarEcoponto(ctx.getString(R.string.ecoponto), ponto.latitude, ponto.longitude,
                            String.join(", ", tipos));
                })
                .show();
    }
}
