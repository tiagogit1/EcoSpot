package pt.ubi.ecoponto.ui.gestao;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import pt.ubi.ecoponto.data.repo.GestaoRepository;
import pt.ubi.ecoponto.data.repo.GestaoRepository.Pedido;
import pt.ubi.ecoponto.databinding.ActivityGestaoBinding;
import pt.ubi.ecoponto.databinding.ItemLinhaBinding;
import pt.ubi.ecoponto.ui.common.Ecra;

/**
 * Ecrã da Câmara/Resiestrela: reportes e pedidos de recolha por tratar.
 * Tocar num pedido abre o detalhe; quando o estado muda, a lista é recarregada.
 */
public class GestaoActivity extends AppCompatActivity {

    private static final String ESTADO_COLECAO = "colecao";

    private ActivityGestaoBinding b;
    private final GestaoRepository repo = new GestaoRepository();
    private final PedidoAdapter adaptador = new PedidoAdapter(this::abrir);
    private String colecao = GestaoRepository.REPORTES;

    /** Abre o detalhe e recebe o resultado (estado alterado) num só sítio. */
    private final ActivityResultLauncher<Intent> abrirDetalhe = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() == RESULT_OK && r.getData() != null) {
                    String estado = r.getData().getStringExtra(DetalhePedidoActivity.EXTRA_ESTADO);
                    Toast.makeText(this, "Estado atualizado: " + estado, Toast.LENGTH_SHORT).show();
                    carregar();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityGestaoBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        if (savedInstanceState != null) {
            colecao = savedInstanceState.getString(ESTADO_COLECAO, colecao);
        }

        b.lista.setLayoutManager(new LinearLayoutManager(this));
        b.lista.setAdapter(adaptador);

        b.separadores.addTab(b.separadores.newTab().setText("Reportes"),
                GestaoRepository.REPORTES.equals(colecao));
        b.separadores.addTab(b.separadores.newTab().setText("Recolhas de volumosos"),
                GestaoRepository.RECOLHAS.equals(colecao));
        b.separadores.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                colecao = tab.getPosition() == 0
                        ? GestaoRepository.REPORTES : GestaoRepository.RECOLHAS;
                carregar();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
                carregar(); // tocar outra vez no separador atualiza a lista
            }
        });

        carregar();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(ESTADO_COLECAO, colecao);
    }

    private void carregar() {
        b.progresso.setVisibility(View.VISIBLE);
        final String pedida = colecao;
        repo.porTratar(pedida, (lista, erro) -> {
            if (isDestroyed() || !pedida.equals(colecao)) return; // mudou de separador entretanto
            b.progresso.setVisibility(View.INVISIBLE);
            if (erro != null) {
                Toast.makeText(this, "Não foi possível carregar: " + erro, Toast.LENGTH_LONG).show();
                return;
            }
            adaptador.definir(lista);
            b.vazio.setVisibility(lista.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    /** Passa a coleção e o id ao detalhe (o detalhe volta a ler o pedido completo, com a foto). */
    private void abrir(Pedido p) {
        Intent i = new Intent(this, DetalhePedidoActivity.class);
        i.putExtra(DetalhePedidoActivity.EXTRA_COLECAO, p.colecao);
        i.putExtra(DetalhePedidoActivity.EXTRA_ID, p.id);
        abrirDetalhe.launch(i);
    }

    // ------------------------------------------------------------- adaptador

    static class PedidoAdapter extends RecyclerView.Adapter<PedidoAdapter.Holder> {

        interface AoTocar {
            void tocar(Pedido p);
        }

        private final List<Pedido> pedidos = new ArrayList<>();
        private final AoTocar aoTocar;
        private final SimpleDateFormat fmt = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());

        PedidoAdapter(AoTocar aoTocar) {
            this.aoTocar = aoTocar;
        }

        void definir(List<Pedido> novos) {
            pedidos.clear();
            if (novos != null) pedidos.addAll(novos);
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
            Pedido p = pedidos.get(position);
            String quando = p.criadoEm == null ? "" : fmt.format(p.criadoEm.toDate()) + " · ";
            String detalhe = p.eReporte()
                    ? (p.descricao == null || p.descricao.isEmpty() ? "Sem descrição" : p.descricao)
                    : "Recolha em " + p.data + " · " + p.morada;
            h.b.titulo.setText(p.tipo);
            h.b.subtitulo.setText(quando + detalhe);
            h.b.subtitulo.setVisibility(View.VISIBLE);
            h.b.extra.setText(p.estado);
            h.itemView.setOnClickListener(v -> aoTocar.tocar(p));
        }

        @Override
        public int getItemCount() {
            return pedidos.size();
        }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemLinhaBinding b;

            Holder(ItemLinhaBinding b) {
                super(b.getRoot());
                this.b = b;
            }
        }
    }
}
