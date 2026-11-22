package pt.ubi.ecoponto.data.repo;

import android.content.Context;

import java.io.IOException;
import java.util.List;

import pt.ubi.ecoponto.data.local.AppDatabase;
import pt.ubi.ecoponto.data.local.ProdutoDao;
import pt.ubi.ecoponto.data.model.ProdutoCache;
import pt.ubi.ecoponto.data.remote.ApiClient;
import pt.ubi.ecoponto.data.remote.OffResponse;
import pt.ubi.ecoponto.util.Triagem;
import retrofit2.Response;

/** Consulta de produtos por código de barras, com cache local (cache-first). */
public class ProdutoRepository {

    private final ProdutoDao dao;

    public ProdutoRepository(Context ctx) {
        dao = AppDatabase.get(ctx).produtos();
    }

    public List<ProdutoCache> historico() {
        return dao.historico();
    }

    /**
     * Procura primeiro na cache e só depois na API.
     *
     * @return o produto, ou null se o código não existir na base de dados pública.
     */
    public ProdutoCache procurar(String codigo) throws IOException {
        ProdutoCache emCache = dao.porCodigo(codigo);
        if (emCache != null) return emCache;

        Response<OffResponse> r;
        try {
            r = ApiClient.openFoodFacts().produto(codigo).execute();
        } catch (RuntimeException e) {
            // O Open Food Facts, quando está sobrecarregado, responde com uma página HTML
            // ("Page temporarily unavailable") em vez de JSON: antes isto fechava a app.
            throw new IOException("O serviço de produtos está temporariamente indisponível", e);
        }
        if (r.code() == 404) return null;
        OffResponse corpo = r.body();
        if (!r.isSuccessful() || corpo == null) {
            throw new IOException("Erro do servidor (HTTP " + r.code() + ")");
        }
        if (corpo.status != 1 || corpo.product == null) return null;

        OffResponse.Produto p = corpo.product;
        StringBuilder embalagem = new StringBuilder();
        if (p.packaging != null) embalagem.append(p.packaging).append(' ');
        if (p.packagingText != null) embalagem.append(p.packagingText).append(' ');
        if (p.packagingTags != null) embalagem.append(String.join(" ", p.packagingTags));

        ProdutoCache novo = new ProdutoCache();
        novo.codigo = codigo;
        novo.nome = (p.nome == null || p.nome.trim().isEmpty()) ? "Produto " + codigo : p.nome.trim();
        novo.contentores = Triagem.paraTexto(Triagem.decidir(embalagem.toString()));
        novo.consultadoEm = System.currentTimeMillis();
        // Só se guarda quando há informação: um produto "sem informação" volta a ser
        // consultado da próxima vez (o Open Food Facts vai sendo completado).
        if (!novo.contentores.isEmpty()) dao.guardar(novo);
        return novo;
    }
}
