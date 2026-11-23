package pt.ubi.ecoponto.data.repo;

import android.content.Context;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import pt.ubi.ecoponto.data.local.AppDatabase;
import pt.ubi.ecoponto.data.local.ProdutoDao;
import pt.ubi.ecoponto.data.model.ProdutoCache;
import pt.ubi.ecoponto.data.remote.ApiClient;
import pt.ubi.ecoponto.data.remote.OffResponse;
import pt.ubi.ecoponto.util.Triagem;
import retrofit2.Response;

/**
 * Consulta de produtos por código de barras, com cache local.
 *
 * A cache guarda a versão das regras de triagem: quando as regras melhoram, os
 * produtos antigos voltam a ser consultados (sem rede, usa-se o que está guardado).
 */
public class ProdutoRepository {

    /** Sobe quando as regras da Triagem mudam (invalida as respostas antigas). */
    static final String VERSAO_REGRAS = "4";
    private static final long VALIDADE_MS = TimeUnit.DAYS.toMillis(30);

    private final ProdutoDao dao;

    public ProdutoRepository(Context ctx) {
        dao = AppDatabase.get(ctx).produtos();
    }

    public List<ProdutoCache> historico() {
        return dao.historico();
    }

    /**
     * Procura primeiro na cache (se estiver atual) e depois no Open Food Facts.
     *
     * @return o produto, ou null se o código não existir na base de dados pública
     * @throws IOException sem rede e sem nada guardado para este código
     */
    public ProdutoCache procurar(String codigo) throws IOException {
        ProdutoCache emCache = dao.porCodigo(codigo);
        if (emCache != null && atual(emCache)) return emCache;

        OffResponse.Produto p;
        try {
            p = pedir(codigo);
            // UPC-E (8 algarismos): alguns produtos só existem com o código longo.
            String longo = Triagem.upcEparaUpcA(codigo);
            if (p == null && longo != null && !Triagem.controloCerto(codigo)) p = pedir(longo);
        } catch (IOException e) {
            if (emCache != null) return emCache; // sem rede: serve a resposta antiga
            throw e;
        }
        if (p == null) return null;

        ProdutoCache novo = new ProdutoCache();
        novo.codigo = codigo;
        novo.nome = nome(p, codigo);
        novo.contentores = VERSAO_REGRAS + ":" + Triagem.paraTexto(Triagem.decidir(
                texto(p), p.materiais, partes(p)));
        novo.consultadoEm = System.currentTimeMillis();
        // Guarda sempre (aparece nas consultas recentes); um produto "sem informação"
        // volta a ser pedido quando a cache expirar, porque o Open Food Facts vai sendo completado.
        dao.guardar(novo);
        return novo;
    }

    private static boolean atual(ProdutoCache c) {
        boolean versao = c.contentores != null && c.contentores.startsWith(VERSAO_REGRAS + ":");
        boolean recente = System.currentTimeMillis() - c.consultadoEm < VALIDADE_MS;
        // Respostas com informação não mudam; as "sem informação" expiram.
        return versao && (recente || !Triagem.deTexto(c.contentores).contains(Triagem.Contentor.DESCONHECIDO));
    }

    /** @return o produto, ou null se não existir */
    private static OffResponse.Produto pedir(String codigo) throws IOException {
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
        return corpo.status == 1 ? corpo.product : null;
    }

    /**
     * Nome em português, se houver; senão o principal, o genérico ou a marca. Junta a
     * marca quando o nome não a tem (ex.: "Original" → "Pringles Original").
     */
    static String nome(OffResponse.Produto p, String codigo) {
        String marca = p.brands == null ? "" : p.brands.split(",")[0].trim();
        // Compara só a primeira palavra da marca: "COCA-COLA SERVICES SA/NV" já está
        // representada em "Coca-Cola Original".
        String chave = marca.split("\\s+")[0].toLowerCase(java.util.Locale.ROOT);
        for (String n : new String[]{p.nomePt, p.nome, p.nomeGenerico}) {
            if (n == null || n.trim().isEmpty()) continue;
            String nome = n.trim();
            boolean temMarca = chave.isEmpty() || nome.toLowerCase(java.util.Locale.ROOT).contains(chave);
            return temMarca ? nome : marca + " " + nome;
        }
        return marca.isEmpty() ? "Produto " + codigo : marca;
    }

    static String texto(OffResponse.Produto p) {
        StringBuilder t = new StringBuilder();
        if (p.packaging != null) t.append(p.packaging).append(' ');
        if (p.packagingText != null) t.append(p.packagingText).append(' ');
        if (p.packagingTags != null) t.append(String.join(" ", p.packagingTags));
        return t.toString();
    }

    static List<Triagem.Parte> partes(OffResponse.Produto p) {
        List<Triagem.Parte> r = new ArrayList<>();
        if (p.packagings != null) {
            for (OffResponse.Parte x : p.packagings) {
                if (x != null) r.add(new Triagem.Parte(x.material, x.shape, x.recycling));
            }
        }
        return r;
    }
}
