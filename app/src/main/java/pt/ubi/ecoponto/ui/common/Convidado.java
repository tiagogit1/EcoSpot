package pt.ubi.ecoponto.ui.common;

import android.app.Activity;
import android.content.Intent;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.databinding.FragmentConvidadoBinding;
import pt.ubi.ecoponto.ui.LoginActivity;

/**
 * Modo convidado: sessão anónima do Firebase. O convidado vê o mapa, a triagem e o
 * ranking, mas não ganha pontos, não reporta, não pede recolhas nem acrescenta
 * ecopontos. A app esconde essas ações e as regras do Firestore recusam-nas.
 */
public final class Convidado {
    private Convidado() {
    }

    /** true se a sessão atual é de convidado. */
    public static boolean ativo(android.content.Context ctx) {
        if (FirebaseApp.getApps(ctx).isEmpty()) return false;
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u != null && u.isAnonymous();
    }

    /** Explica porque é preciso conta e oferece criá-la. */
    public static void pedirConta(Activity a, @StringRes int motivo) {
        new MaterialAlertDialogBuilder(a)
                .setIcon(R.drawable.ic_cadeado)
                .setTitle(R.string.convidado_titulo_dialogo)
                .setMessage(motivo)
                .setNegativeButton(R.string.convidado_agora_nao, null)
                .setPositiveButton(R.string.login_criar_conta, (d, w) -> sair(a, true))
                .show();
    }

    /**
     * Termina a sessão de convidado e abre o ecrã de entrada.
     *
     * @param registo true abre já no formulário de criar conta
     */
    public static void sair(Activity a, boolean registo) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        // A conta anónima não tem dados: apaga-a para não ficar perdida no Firebase.
        if (u != null && u.isAnonymous()) u.delete();
        FirebaseAuth.getInstance().signOut();
        a.startActivity(new Intent(a, LoginActivity.class)
                .putExtra(LoginActivity.EXTRA_REGISTO, registo)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        a.finish();
    }

    /** Ecrã que substitui as secções que precisam de conta (Reportar, Perfil). */
    public static View ecra(LayoutInflater inflater, @Nullable ViewGroup container, Activity a,
                            @StringRes int titulo, @StringRes int texto) {
        FragmentConvidadoBinding c = FragmentConvidadoBinding.inflate(inflater, container, false);
        c.titulo.setText(titulo);
        c.texto.setText(texto);
        c.btnCriarConta.setOnClickListener(v -> sair(a, true));
        c.btnTenhoConta.setOnClickListener(v -> sair(a, false));
        return c.getRoot();
    }
}
