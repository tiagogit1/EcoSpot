package pt.ubi.ecoponto.ui.profile;

import android.app.Activity;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.databinding.DialogoPalavraPasseBinding;

/** Mudar a palavra-passe sabendo a atual (só contas com email e palavra-passe). */
final class PalavraPasseDialogo {

    /** Mínimo do Firebase Authentication; pedimos um pouco mais por segurança. */
    static final int MINIMO = 8;

    private PalavraPasseDialogo() {
    }

    // ---------------------------------------------------------- palavra-passe

    /** Pede a palavra-passe atual e a nova (duas vezes) e muda-a no Firebase. */
    static void mostrar(Activity a) {
        DialogoPalavraPasseBinding p = DialogoPalavraPasseBinding.inflate(a.getLayoutInflater());
        AlertDialog d = new MaterialAlertDialogBuilder(a)
                .setTitle(R.string.definicoes_palavra_passe)
                .setView(p.getRoot())
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.guardar, null)
                .show();
        p.btnEsqueci.setOnClickListener(v -> {
            d.dismiss();
            enviarEmailRecuperacao(a);
        });
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String atual = texto(p.atual), nova = texto(p.nova), repetir = texto(p.repetir);
            p.campoAtual.setError(null);
            p.campoNova.setError(null);
            p.campoRepetir.setError(null);
            String problema = ValidacaoPalavraPasse.problema(atual, nova, repetir, MINIMO);
            if (problema != null) {
                switch (problema) {
                    case ValidacaoPalavraPasse.FALTA_ATUAL:
                        p.campoAtual.setError(a.getString(R.string.definicoes_pp_falta_atual));
                        break;
                    case ValidacaoPalavraPasse.CURTA:
                        p.campoNova.setError(a.getString(R.string.definicoes_pp_curta, MINIMO));
                        break;
                    case ValidacaoPalavraPasse.FRACA:
                        p.campoNova.setError(a.getString(R.string.definicoes_pp_fraca));
                        break;
                    case ValidacaoPalavraPasse.IGUAL:
                        p.campoNova.setError(a.getString(R.string.definicoes_pp_igual));
                        break;
                    default:
                        p.campoRepetir.setError(a.getString(R.string.definicoes_pp_diferentes));
                }
                return;
            }
            FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
            if (u == null || u.getEmail() == null) return;
            v.setEnabled(false);
            p.progresso.setVisibility(View.VISIBLE);
            // O Firebase exige um login recente: confirma-se primeiro a palavra-passe atual.
            AuthCredential cred = EmailAuthProvider.getCredential(u.getEmail(), atual);
            u.reauthenticate(cred)
                    .continueWithTask(t -> {
                        if (!t.isSuccessful()) throw t.getException();
                        return u.updatePassword(nova);
                    })
                    .addOnSuccessListener(r -> {
                        d.dismiss();
                        Toast.makeText(a, R.string.definicoes_pp_ok, Toast.LENGTH_LONG).show();
                    })
                    .addOnFailureListener(e -> {
                        v.setEnabled(true);
                        p.progresso.setVisibility(View.GONE);
                        if (e instanceof FirebaseAuthWeakPasswordException) {
                            p.campoNova.setError(a.getString(R.string.definicoes_pp_fraca));
                        } else if (e instanceof FirebaseAuthInvalidCredentialsException) {
                            p.campoAtual.setError(a.getString(R.string.definicoes_pp_errada));
                        } else {
                            p.campoRepetir.setError(a.getString(R.string.definicoes_pp_falhou));
                        }
                    });
        });
    }

    /** Abre a página "Recuperar acesso" com o email da conta já preenchido. */
    private static void enviarEmailRecuperacao(Activity a) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        a.startActivity(new android.content.Intent(a, pt.ubi.ecoponto.ui.RecuperarActivity.class)
                .putExtra(pt.ubi.ecoponto.ui.RecuperarActivity.EXTRA_EMAIL,
                        u == null ? null : u.getEmail()));
    }

    private static String texto(TextInputEditText t) {
        return t.getText() == null ? "" : t.getText().toString();
    }
}
