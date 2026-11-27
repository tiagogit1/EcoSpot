package pt.ubi.ecoponto.ui.profile;

import android.app.Activity;
import android.text.InputType;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;

import pt.ubi.ecoponto.R;

/** Confirmação antes de apagar a conta (RGPD), com a reautenticação que o Firebase exige. */
final class ApagarContaDialogo {

    private ApagarContaDialogo() {
    }

    /**
     * Confirma que a pessoa quer mesmo apagar a conta. O Firebase exige um login
     * recente: pede a palavra-passe (ou, nas contas Google, uma sessão com menos
     * de 5 minutos). Se confirmar, chama {@code apagar} com a conta.
     */
    static void confirmar(Activity a, java.util.function.Consumer<FirebaseUser> apagar) {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        if (temPalavraPasse(u)) {
            // Pede a palavra-passe: o Firebase exige um login recente para apagar a conta.
            TextInputLayout campo = new TextInputLayout(a, null,
                    com.google.android.material.R.attr.textInputOutlinedStyle);
            campo.setHint(a.getString(R.string.login_password));
            campo.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            TextInputEditText texto = new TextInputEditText(campo.getContext());
            texto.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            campo.addView(texto);
            int m = Math.round(24 * a.getResources().getDisplayMetrics().density);
            android.widget.FrameLayout moldura = new android.widget.FrameLayout(a);
            moldura.setPadding(m, m / 3, m, 0);
            moldura.addView(campo);
            AlertDialog d = new MaterialAlertDialogBuilder(a)
                    .setTitle(R.string.definicoes_apagar_titulo)
                    .setMessage(a.getString(R.string.definicoes_apagar_texto) + "\n\n"
                            + a.getString(R.string.definicoes_apagar_pp))
                    .setView(moldura)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.definicoes_apagar_confirmar, null)
                    .show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String pp = texto.getText() == null ? "" : texto.getText().toString();
                if (pp.isEmpty() || u.getEmail() == null) {
                    campo.setError(a.getString(R.string.definicoes_pp_falta_atual));
                    return;
                }
                v.setEnabled(false);
                u.reauthenticate(EmailAuthProvider.getCredential(u.getEmail(), pp))
                        .addOnSuccessListener(r -> {
                            d.dismiss();
                            apagar.accept(u);
                        })
                        .addOnFailureListener(e -> {
                            v.setEnabled(true);
                            campo.setError(a.getString(R.string.definicoes_pp_errada));
                        });
            });
        } else {
            // Conta Google: só é possível se a sessão for recente (menos de 5 minutos).
            long ultimo = u.getMetadata() == null ? 0 : u.getMetadata().getLastSignInTimestamp();
            if (System.currentTimeMillis() - ultimo > 5 * 60 * 1000L) {
                new MaterialAlertDialogBuilder(a)
                        .setTitle(R.string.definicoes_apagar_titulo)
                        .setMessage(R.string.definicoes_apagar_reentrar)
                        .setPositiveButton(R.string.ok, null)
                        .show();
                return;
            }
            new MaterialAlertDialogBuilder(a)
                    .setTitle(R.string.definicoes_apagar_titulo)
                    .setMessage(R.string.definicoes_apagar_texto)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.definicoes_apagar_confirmar, (d, w) -> apagar.accept(u))
                    .show();
        }
    }

    static boolean temPalavraPasse(FirebaseUser u) {
        for (UserInfo i : u.getProviderData()) {
            if (EmailAuthProvider.PROVIDER_ID.equals(i.getProviderId())) return true;
        }
        return false;
    }
}
