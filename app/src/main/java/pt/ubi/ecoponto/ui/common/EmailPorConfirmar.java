package pt.ubi.ecoponto.ui.common;

import android.app.Activity;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import pt.ubi.ecoponto.R;

/**
 * Contas com email por confirmar: as regras do Firestore não as deixam ganhar pontos,
 * reportar, pedir recolhas nem acrescentar ecopontos (evita contas com emails falsos).
 * Aqui a app explica isso e deixa reenviar o email de confirmação.
 */
public final class EmailPorConfirmar {
    private EmailPorConfirmar() {
    }

    /** true se a conta já pode escrever; senão mostra o pedido de confirmação. */
    public static boolean verificar(Activity a) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null || u.isAnonymous() || u.isEmailVerified()) return true;
        mostrar(a, null);
        return false;
    }

    /** @param depois corre quando o email fica confirmado (pode ser null) */
    public static void mostrar(Activity a, @Nullable Runnable depois) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        new MaterialAlertDialogBuilder(a)
                .setIcon(R.drawable.ic_email)
                .setTitle(R.string.email_titulo)
                .setMessage(a.getString(R.string.email_texto, u.getEmail()))
                .setNeutralButton(R.string.email_reenviar, (d, w) -> u.sendEmailVerification()
                        .addOnSuccessListener(v -> Toast.makeText(a, R.string.email_enviado, Toast.LENGTH_LONG).show())
                        .addOnFailureListener(e -> Toast.makeText(a,
                                a.getString(R.string.email_falhou, e.getLocalizedMessage()), Toast.LENGTH_LONG).show()))
                .setPositiveButton(R.string.email_ja_confirmei, (d, w) -> atualizar(a, depois))
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    /**
     * Volta a ler a conta e renova o token (as regras leem "email_verified" do token,
     * por isso sem renovar continuariam a recusar até o token expirar).
     */
    public static void atualizar(Activity a, @Nullable Runnable depois) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        u.reload().continueWithTask(t -> u.getIdToken(true)).addOnCompleteListener(t -> {
            FirebaseUser atual = FirebaseAuth.getInstance().getCurrentUser();
            boolean ok = atual != null && atual.isEmailVerified();
            if (a != null && !a.isFinishing()) {
                Toast.makeText(a, ok ? R.string.email_ok : R.string.email_ainda_nao, Toast.LENGTH_LONG).show();
            }
            if (ok && depois != null) depois.run();
        });
    }
}
