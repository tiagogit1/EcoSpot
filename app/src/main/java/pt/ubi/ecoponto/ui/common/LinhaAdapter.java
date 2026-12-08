package pt.ubi.ecoponto.ui.common;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.databinding.ItemLinhaBinding;
import pt.ubi.ecoponto.util.Rotulos;

/** Adaptador simples de duas linhas de texto + valor à direita. */
public class LinhaAdapter extends RecyclerView.Adapter<LinhaAdapter.Holder> {

    private final List<Linha> linhas = new ArrayList<>();
    private AoTocar aoTocar;

    /** Recebe a posição da linha tocada. */
    public interface AoTocar {
        void tocou(int posicao);
    }

    /** Torna as linhas clicáveis (por omissão não são). */
    public void aoTocar(AoTocar a) {
        aoTocar = a;
        notifyDataSetChanged();
    }

    public void definir(List<Linha> novas) {
        linhas.clear();
        if (novas != null) linhas.addAll(novas);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemLinhaBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Linha l = linhas.get(position);
        // Tipo e estado vêm do Firestore em português: mostram-se na língua do telemóvel.
        android.content.res.Resources r = h.itemView.getResources();
        h.b.titulo.setText(Rotulos.mostrar(r, l.titulo));
        h.b.subtitulo.setText(l.subtitulo);
        h.b.subtitulo.setVisibility(
                l.subtitulo == null || l.subtitulo.isEmpty() ? View.GONE : View.VISIBLE);
        h.b.extra.setText(Rotulos.mostrar(r, l.extra));
        if (aoTocar != null) {
            h.itemView.setOnClickListener(v -> {
                int pos = h.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) aoTocar.tocou(pos);
            });
            h.itemView.setClickable(true);
            android.util.TypedValue v = new android.util.TypedValue();
            h.itemView.getContext().getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackground, v, true);
            h.itemView.setBackgroundResource(v.resourceId);
        }
    }

    @Override
    public int getItemCount() {
        return linhas.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final ItemLinhaBinding b;

        Holder(ItemLinhaBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
