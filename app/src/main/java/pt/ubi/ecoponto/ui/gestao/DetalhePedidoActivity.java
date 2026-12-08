package pt.ubi.ecoponto.ui.gestao;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.GestaoRepository;
import pt.ubi.ecoponto.data.repo.GestaoRepository.Pedido;
import pt.ubi.ecoponto.databinding.ActivityDetalhePedidoBinding;
import pt.ubi.ecoponto.ui.common.Ecra;
import pt.ubi.ecoponto.util.Rotulos;

/**
 * Detalhe de um reporte ou pedido de recolha, para o gestor. Recebe a coleção e
 * o id por extras; ao gravar devolve o novo estado (setResult) a quem o abriu.
 */
public class DetalhePedidoActivity extends AppCompatActivity {

    public static final String EXTRA_COLECAO = "colecao";
    public static final String EXTRA_ID = "id";
    public static final String EXTRA_ESTADO = "estado";

    private ActivityDetalhePedidoBinding b;
    private final GestaoRepository repo = new GestaoRepository();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private Pedido pedido;
    private boolean primeiraVez;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.activity.EdgeToEdge.enable(this);
        b = ActivityDetalhePedidoBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        // Depois de uma rotação, os campos já repõem o que o gestor escreveu.
        primeiraVez = savedInstanceState == null;

        String colecao = getIntent().getStringExtra(EXTRA_COLECAO);
        String id = getIntent().getStringExtra(EXTRA_ID);
        if (colecao == null || id == null) {
            finish();
            return;
        }

        b.btnMapa.setOnClickListener(v -> abrirMapa());
        b.btnGuardar.setOnClickListener(v -> guardar());

        ocupado(true);
        repo.obter(colecao, id, (p, erro) -> {
            if (isDestroyed()) return;
            ocupado(false);
            if (p == null) {
                Toast.makeText(this, erro, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            pedido = p;
            mostrar(p);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void mostrar(Pedido p) {
        b.tipo.setText(Rotulos.mostrar(getResources(), p.tipo));
        b.criado.setText(p.criadoEm == null ? "" : getString(R.string.gestao_criado_em,
                new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(p.criadoEm.toDate())));
        b.descricao.setText(p.descricao == null || p.descricao.isEmpty()
                ? getString(R.string.gestao_sem_descricao) : p.descricao);

        // Denúncia de um nome no ranking: o gestor pode repor o nome por omissão.
        String denunciado = uidDenunciado(p);
        if (denunciado != null) {
            b.btnReporNome.setVisibility(View.VISIBLE);
            b.btnReporNome.setOnClickListener(v -> new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.gestao_repor_nome)
                    .setMessage(R.string.gestao_repor_nome_texto)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.gestao_repor, (d, w) -> repo.reporNome(denunciado, (r, e) ->
                            Toast.makeText(this, e == null ? getString(R.string.gestao_nome_reposto) : e,
                                    Toast.LENGTH_LONG).show()))
                    .show());
        }

        if (denunciado != null) {
            // Denúncia de nome: não tem local nem fotografia.
            b.local.setVisibility(View.GONE);
            b.btnMapa.setVisibility(View.GONE);
            b.foto.setVisibility(View.GONE);
        } else if (p.eReporte()) {
            b.local.setText(getString(R.string.gestao_localizacao, p.lat, p.lng));
            b.btnMapa.setVisibility(View.VISIBLE);
            if (p.foto != null && !p.foto.isEmpty()) {
                mostrarFoto(p.foto); // reporte antigo: foto dentro do documento
            } else {
                // Reportes novos: a foto está num documento à parte (só se carrega aqui).
                repo.obterFoto(p.id, (base64, erro) -> {
                    if (!isDestroyed()) mostrarFoto(base64);
                });
            }
        } else {
            b.local.setText(getString(R.string.gestao_morada_data, p.morada, p.data));
            b.btnMapa.setVisibility(View.GONE);
            b.foto.setVisibility(View.GONE);
        }

        b.estado.setSimpleItems(rotulosEstados(p));
        if (primeiraVez) {
            b.estado.setText(Rotulos.mostrar(getResources(), p.estado), false);
            b.resposta.setText(p.resposta == null ? "" : p.resposta);
        }
        b.btnGuardar.setEnabled(true);
    }

    /**
     * Id da conta denunciada (campo "denunciado"; nas denúncias antigas, o fim da
     * descrição "… · conta: <uid>"), ou null se não for uma denúncia de nome.
     */
    static String uidDenunciado(Pedido p) {
        if (!pt.ubi.ecoponto.data.repo.PedidosRepository.TIPO_DENUNCIA_NOME.equals(p.tipo)) return null;
        if (p.denunciado != null && !p.denunciado.isEmpty()) return p.denunciado;
        if (p.descricao == null) return null;
        int i = p.descricao.lastIndexOf("conta: ");
        return i < 0 ? null : p.descricao.substring(i + 7).trim();
    }

    /** A foto vem em Base64 (até ~900 KB): descodifica-se fora da thread principal. */
    private void mostrarFoto(String base64) {
        if (base64 == null || base64.isEmpty()) {
            b.foto.setVisibility(View.GONE);
            return;
        }
        executor.execute(() -> {
            Bitmap bmp = null;
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            } catch (IllegalArgumentException ignored) {
                // Base64 inválido: fica sem foto
            }
            final Bitmap fim = bmp;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (fim != null) b.foto.setImageBitmap(fim);
                else b.foto.setVisibility(View.GONE);
            });
        });
    }

    /** Intent implícito: o Android escolhe a app de mapas instalada no telemóvel. */
    private void abrirMapa() {
        if (pedido == null) return;
        String coords = pedido.lat + "," + pedido.lng;
        Uri uri = Uri.parse("geo:" + coords + "?q=" + coords + "(" + Uri.encode(pedido.tipo) + ")");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.gestao_sem_app_mapas, Toast.LENGTH_LONG).show();
        }
    }

    /** Estados possíveis deste pedido, como aparecem ao gestor (traduzidos). */
    private String[] rotulosEstados(Pedido p) {
        String[] valores = p.estadosPossiveis();
        String[] rotulos = new String[valores.length];
        for (int i = 0; i < valores.length; i++) rotulos[i] = Rotulos.mostrar(getResources(), valores[i]);
        return rotulos;
    }

    /** Rótulo escolhido na lista → valor guardado no Firestore (em português). */
    private String estadoEscolhido(Pedido p, String rotulo) {
        String[] rotulos = rotulosEstados(p);
        for (int i = 0; i < rotulos.length; i++) if (rotulos[i].equals(rotulo)) return p.estadosPossiveis()[i];
        return rotulo;
    }

    private void guardar() {
        if (pedido == null) return;
        String estado = estadoEscolhido(pedido, b.estado.getText().toString().trim());
        String resposta = b.resposta.getText() == null ? "" : b.resposta.getText().toString().trim();
        String respostaAtual = pedido.resposta == null ? "" : pedido.resposta;
        if (estado.equals(pedido.estado) && resposta.equals(respostaAtual)) {
            Toast.makeText(this, R.string.gestao_sem_alteracoes, Toast.LENGTH_SHORT).show();
            return;
        }

        ocupado(true);
        repo.mudarEstado(pedido.colecao, pedido.id, estado, resposta, (v, erro) -> {
            if (isDestroyed()) return;
            ocupado(false);
            if (erro != null) {
                Toast.makeText(this, getString(R.string.gestao_erro_guardar, erro), Toast.LENGTH_LONG).show();
                return;
            }
            Intent dados = new Intent();
            dados.putExtra(EXTRA_ESTADO, estado);
            setResult(RESULT_OK, dados);
            finish();
        });
    }

    private void ocupado(boolean sim) {
        b.progresso.setVisibility(sim ? View.VISIBLE : View.INVISIBLE);
        b.btnGuardar.setEnabled(!sim && pedido != null);
    }
}
