package pt.ubi.ecoponto.ui.common;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.StringRes;

import com.google.android.material.chip.Chip;

import java.util.List;
import java.util.Locale;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.model.Contacto;
import pt.ubi.ecoponto.databinding.CartaoContactosBinding;
import pt.ubi.ecoponto.databinding.ItemContactoBinding;

/**
 * Preenche um cartão de contactos (cartao_contactos.xml) com botões para ligar,
 * escrever um email, fazer o pedido online ou abrir o caminho no mapa.
 *
 * Ligar abre o marcador do telefone com o número escrito (ACTION_DIAL): a pessoa
 * confirma antes de ligar e a app não precisa da permissão de fazer chamadas.
 */
public final class ContactosCartao {

    private ContactosCartao() {
    }

    /** Mostra os contactos no cartão, ou esconde-o se não houver nenhum. */
    public static void mostrar(CartaoContactosBinding cartao, @StringRes int titulo,
                               @StringRes int subtitulo, List<Contacto> contactos) {
        cartao.getRoot().setVisibility(contactos.isEmpty() ? View.GONE : View.VISIBLE);
        cartao.tituloContactos.setText(titulo);
        if (subtitulo != 0) cartao.subtituloContactos.setText(subtitulo);
        cartao.subtituloContactos.setVisibility(subtitulo != 0 ? View.VISIBLE : View.GONE);
        cartao.listaContactos.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(cartao.getRoot().getContext());
        for (Contacto c : contactos) {
            ItemContactoBinding l = ItemContactoBinding.inflate(inflater, cartao.listaContactos, true);
            preencher(l, c);
        }
    }

    private static void preencher(ItemContactoBinding l, Contacto c) {
        Context ctx = l.getRoot().getContext();
        l.nome.setText(c.nome);
        l.descricao.setText(c.descricao);
        l.descricao.setVisibility(c.descricao == null ? View.GONE : View.VISIBLE);
        l.horario.setText(c.horario);
        l.horario.setVisibility(c.horario == null ? View.GONE : View.VISIBLE);
        l.acoes.removeAllViews();

        if (c.telefone != null && !c.telefone.isEmpty()) {
            String numero = c.gratuito
                    ? ctx.getString(R.string.contactos_gratuito, c.telefoneLegivel()) : c.telefoneLegivel();
            acao(l, ctx.getString(R.string.contactos_ligar, numero), R.drawable.ic_telefone,
                    new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.telefone)));
        }
        if (c.email != null && !c.email.isEmpty()) {
            acao(l, ctx.getString(R.string.contactos_email), R.drawable.ic_email,
                    new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + c.email))
                            .putExtra(Intent.EXTRA_SUBJECT, ctx.getString(R.string.contactos_assunto)));
        }
        if (c.site != null && c.site.startsWith("https://")) {
            acao(l, ctx.getString(R.string.contactos_pedir_online), R.drawable.ic_info,
                    new Intent(Intent.ACTION_VIEW, Uri.parse(c.site)));
        }
        if (c.lat != null && c.lng != null) {
            String coords = String.format(Locale.ROOT, "%.6f,%.6f", c.lat, c.lng);
            acao(l, ctx.getString(R.string.contactos_como_chegar), R.drawable.ic_lugar,
                    new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + coords + "?q=" + coords
                            + "(" + Uri.encode(c.nome) + ")")));
        }
    }

    private static void acao(ItemContactoBinding l, String texto, int icone, Intent intent) {
        Context ctx = l.getRoot().getContext();
        Chip chip = new Chip(ctx);
        chip.setText(texto);
        chip.setChipIconResource(icone);
        chip.setChipIconVisible(true);
        chip.setOnClickListener(v -> abrir(ctx, intent));
        l.acoes.addView(chip);
    }

    /** Abre a app do telefone, do email ou de mapas (avisa se não houver nenhuma). */
    public static void abrir(Context ctx, Intent intent) {
        try {
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(ctx, R.string.contactos_sem_app, Toast.LENGTH_LONG).show();
        }
    }
}
