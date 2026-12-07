package pt.ubi.ecoponto.ui.ranking;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.util.Gamification;
import pt.ubi.ecoponto.data.model.Classificado;
import pt.ubi.ecoponto.databinding.ItemClassificadoBinding;

/**
 * Linhas do ranking: medalha para os três primeiros e a linha do próprio em destaque.
 * Usa DiffUtil: ao trocar de período só se redesenham as linhas que mudaram.
 */
public class ClassificadoAdapter extends ListAdapter<Classificado, ClassificadoAdapter.Holder> {

    public interface AoTocar {
        void tocou(Classificado c);
    }

    private final AoTocar aoTocar;

    public ClassificadoAdapter(AoTocar aoTocar) {
        super(DIFERENCA);
        this.aoTocar = aoTocar;
    }

    private static final DiffUtil.ItemCallback<Classificado> DIFERENCA =
            new DiffUtil.ItemCallback<Classificado>() {
                @Override
                public boolean areItemsTheSame(@NonNull Classificado a, @NonNull Classificado b) {
                    return a.uid.equals(b.uid);
                }

                @Override
                public boolean areContentsTheSame(@NonNull Classificado a, @NonNull Classificado b) {
                    return a.posicao == b.posicao && a.pontos == b.pontos && a.eu == b.eu
                            && a.nome.equals(b.nome) && a.nivel.equals(b.nivel);
                }
            };

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemClassificadoBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Classificado c = getItem(position);
        Context ctx = h.itemView.getContext();

        h.b.posicao.setText(String.valueOf(c.posicao));
        int medalha = c.posicao == 1 ? R.color.medalha_ouro
                : c.posicao == 2 ? R.color.medalha_prata
                : c.posicao == 3 ? R.color.medalha_bronze : 0;
        if (medalha != 0) {
            ViewCompat.setBackgroundTintList(h.b.posicao,
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, medalha)));
            h.b.posicao.setTextColor(ContextCompat.getColor(ctx, R.color.medalha_texto));
        } else {
            ViewCompat.setBackgroundTintList(h.b.posicao, null);
            h.b.posicao.setTextColor(MaterialColors.getColor(h.b.posicao,
                    com.google.android.material.R.attr.colorOnSurface));
        }

        h.b.nome.setText(c.eu ? ctx.getString(R.string.ranking_tu, c.nome) : c.nome);
        Gamification.Nivel nivel = Gamification.Nivel.porNome(c.nivel);
        String textoNivel = nivel == null ? c.nivel : ctx.getString(nivel.texto);
        h.b.nivel.setText(textoNivel);
        h.b.pontos.setText(ctx.getString(R.string.ranking_pontos_item, c.pontos));

        // Destaque da própria linha; as outras têm o efeito normal de toque.
        if (c.eu) {
            h.itemView.setBackgroundResource(R.drawable.fundo_linha_eu);
        } else {
            android.util.TypedValue v = new android.util.TypedValue();
            ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, v, true);
            h.itemView.setBackgroundResource(v.resourceId);
        }
        h.itemView.setContentDescription(ctx.getString(R.string.ranking_item_descricao,
                c.posicao, c.nome, textoNivel, c.pontos));
        h.itemView.setOnClickListener(c.eu ? null : v -> aoTocar.tocou(c));
        h.itemView.setClickable(!c.eu);
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemClassificadoBinding b;

        Holder(ItemClassificadoBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
