package pt.ubi.ecoponto.data.remote;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** Resposta do Open Food Facts (só os campos pedidos em OpenFoodFactsApi). */
public class OffResponse {
    /** 1 = produto encontrado, 0 = não encontrado. */
    public int status;
    public Produto product;

    public static class Produto {
        @SerializedName("product_name")
        public String nome;
        @SerializedName("product_name_pt")
        public String nomePt;
        @SerializedName("generic_name")
        public String nomeGenerico;
        public String brands;
        public String packaging;
        @SerializedName("packaging_tags")
        public List<String> packagingTags;
        @SerializedName("packaging_text")
        public String packagingText;
        /** Materiais já normalizados (ex.: "en:glass", "en:pp-5-polypropylene"). */
        @SerializedName("packaging_materials_tags")
        public List<String> materiais;
        /** Partes da embalagem (frasco, tampa…), cada uma com material, forma e destino. */
        public List<Parte> packagings;
    }

    public static class Parte {
        public String material;
        public String shape;
        public String recycling;
    }
}
