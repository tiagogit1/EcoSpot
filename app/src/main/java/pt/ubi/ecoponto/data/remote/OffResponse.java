package pt.ubi.ecoponto.data.remote;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class OffResponse {
    /** 1 = produto encontrado, 0 = não encontrado. */
    public int status;
    public Produto product;

    public static class Produto {
        @SerializedName("product_name")
        public String nome;
        public String packaging;
        @SerializedName("packaging_tags")
        public List<String> packagingTags;
        @SerializedName("packaging_text")
        public String packagingText;
    }
}
