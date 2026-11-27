package pt.ubi.ecoponto.data.model;

import java.util.List;

/**
 * Contacto de uma entidade que trata dos ecopontos e dos resíduos (Resiestrela,
 * Águas da Covilhã). Os contactos vêm de res/raw/contactos.json e podem
 * ser corrigidos pela Câmara na coleção "contactos" do Firestore.
 */
public class Contacto {
    public String id;
    /** Ordem dentro do mesmo tema (menor primeiro). */
    public int ordem;
    /** Onde aparece: "volumosos", "report:<tipo>" ou "report:outros". */
    public List<String> temas;
    public String nome;
    public String descricao;
    public String horario;
    /** Só algarismos (ex.: "275330600"). */
    public String telefone;
    /** true = chamada gratuita. */
    public boolean gratuito;
    public String email;
    /** Página para tratar do assunto online (ex.: formulário de pedido de serviço). */
    public String site;
    /** Coordenadas, quando a entidade tem um sítio para onde ir (ex.: ecocentro). */
    public Double lat, lng;
    /** false = escondido (a Câmara pode desativar um contacto sem o apagar). */
    public Boolean ativo;

    /** Telefone com espaços, como se escreve em Portugal: "275 330 600". */
    public String telefoneLegivel() {
        if (telefone == null || telefone.length() != 9) return telefone;
        return telefone.substring(0, 3) + " " + telefone.substring(3, 6) + " " + telefone.substring(6);
    }
}
