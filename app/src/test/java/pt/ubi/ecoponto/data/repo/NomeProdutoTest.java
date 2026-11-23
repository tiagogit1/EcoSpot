package pt.ubi.ecoponto.data.repo;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import pt.ubi.ecoponto.data.remote.OffResponse;

public class NomeProdutoTest {

    private static OffResponse.Produto produto(String nome, String nomePt, String marcas) {
        OffResponse.Produto p = new OffResponse.Produto();
        p.nome = nome;
        p.nomePt = nomePt;
        p.brands = marcas;
        return p;
    }

    @Test
    public void juntaAMarcaQuandoONomeNaoATem() {
        assertEquals("Pringles Original", ProdutoRepository.nome(produto("Original", null, "Pringles"), "1"));
    }

    @Test
    public void naoRepeteAMarca() {
        assertEquals("Coca-Cola Original", ProdutoRepository.nome(
                produto("Coca-Cola Original", null, "Coca-Cola, The Coca-Cola Company"), "1"));
    }

    @Test
    public void preferePortugueseUsaOCodigoSemNada() {
        assertEquals("Leite meio-gordo", ProdutoRepository.nome(produto("Milk", "Leite meio-gordo", null), "1"));
        assertEquals("Produto 123", ProdutoRepository.nome(produto(null, null, null), "123"));
    }

    @Test
    public void marcaComNomeDaEmpresaNaoSeJunta() {
        assertEquals("Coca-Cola Original", ProdutoRepository.nome(
                produto("Coca-Cola Original", null, "COCA-COLA SERVICES SA/NV"), "1"));
    }
}
