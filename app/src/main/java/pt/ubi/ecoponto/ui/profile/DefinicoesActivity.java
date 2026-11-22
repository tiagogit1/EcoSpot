package pt.ubi.ecoponto.ui.profile;

import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserInfo;
import com.google.firebase.firestore.ListenerRegistration;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.databinding.ActivityDefinicoesBinding;
import pt.ubi.ecoponto.databinding.DialogoPalavraPasseBinding;
import pt.ubi.ecoponto.ui.common.Ecra;
import pt.ubi.ecoponto.util.Tema;

/**
 * Definições da conta: nome público (ranking), palavra-passe, tema claro/escuro
 * e informação sobre a app. Contas Google não têm palavra-passe nesta app:
 * mudam-na na própria Google.
 */
public class DefinicoesActivity extends AppCompatActivity {

    /** Mínimo do Firebase Authentication; pedimos um pouco mais por segurança. */
    static final int MINIMO_PALAVRA_PASSE = 8;
    private static final int MAXIMO_NOME = 40; // igual a nomeValido() nas regras

    private ActivityDefinicoesBinding b;
    private final UserRepository repo = new UserRepository();
    private ListenerRegistration perfil;
    private String nome;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityDefinicoesBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) {
            finish();
            return;
        }
        b.btnVoltar.setOnClickListener(v -> finish());
        b.emailAtual.setText(u.getEmail());
        b.versao.setText(getString(R.string.definicoes_versao_valor, versao()));

        // Nome público: o mesmo que aparece no ranking.
        nome = u.getDisplayName();
        b.nomeAtual.setText(nome);
        perfil = repo.ouvirPerfil((doc, erro) -> {
            if (doc != null && doc.getString("nome") != null) {
                nome = doc.getString("nome");
                b.nomeAtual.setText(nome);
            }
        });
        b.linhaNome.setOnClickListener(v -> mudarNome());

        // Palavra-passe: só para contas criadas com email e palavra-passe.
        if (temPalavraPasse(u)) {
            b.linhaPalavraPasse.setOnClickListener(v -> mudarPalavraPasse());
        } else {
            b.palavraPasseInfo.setText(R.string.definicoes_pp_google);
            b.linhaPalavraPasse.setEnabled(false);
            b.linhaPalavraPasse.setAlpha(0.6f);
        }

        // Tema.
        int atual = Tema.atual(this);
        b.tema.check(atual == Tema.CLARO ? R.id.temaClaro
                : atual == Tema.ESCURO ? R.id.temaEscuro : R.id.temaSistema);
        b.tema.addOnButtonCheckedListener((grupo, id, marcado) -> {
            if (!marcado) return;
            int escolhido = id == R.id.temaClaro ? Tema.CLARO
                    : id == R.id.temaEscuro ? Tema.ESCURO : Tema.SISTEMA;
            if (escolhido != Tema.atual(this)) Tema.escolher(this, escolhido);
        });

        b.linhaFontes.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.definicoes_fontes)
                .setMessage(R.string.definicoes_fontes_texto)
                .setPositiveButton(R.string.ok, null)
                .show());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (perfil != null) perfil.remove();
    }

    private String versao() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    static boolean temPalavraPasse(FirebaseUser u) {
        for (UserInfo i : u.getProviderData()) {
            if (EmailAuthProvider.PROVIDER_ID.equals(i.getProviderId())) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ nome

    private void mudarNome() {
        TextInputLayout campo = new TextInputLayout(this, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        campo.setHint(getString(R.string.definicoes_nome));
        campo.setCounterEnabled(true);
        campo.setCounterMaxLength(MAXIMO_NOME);
        TextInputEditText texto = new TextInputEditText(campo.getContext());
        texto.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        texto.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAXIMO_NOME)});
        texto.setText(nome);
        campo.addView(texto);
        int m = Math.round(24 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout moldura = new android.widget.FrameLayout(this);
        moldura.setPadding(m, m / 3, m, 0);
        moldura.addView(campo);

        AlertDialog d = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.definicoes_nome)
                .setMessage(R.string.definicoes_nome_info)
                .setView(moldura)
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.guardar, null)
                .show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String novo = texto.getText() == null ? "" : texto.getText().toString().trim();
            if (novo.isEmpty()) {
                campo.setError(getString(R.string.definicoes_nome_vazio));
                return;
            }
            v.setEnabled(false);
            repo.mudarNome(novo, (r, erro) -> {
                if (erro != null) {
                    v.setEnabled(true);
                    campo.setError(erro);
                    return;
                }
                d.dismiss();
                Toast.makeText(this, R.string.definicoes_nome_ok, Toast.LENGTH_SHORT).show();
            });
        });
    }

    // ---------------------------------------------------------- palavra-passe

    private void mudarPalavraPasse() {
        DialogoPalavraPasseBinding p = DialogoPalavraPasseBinding.inflate(getLayoutInflater());
        AlertDialog d = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.definicoes_palavra_passe)
                .setView(p.getRoot())
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.guardar, null)
                .show();
        p.btnEsqueci.setOnClickListener(v -> {
            d.dismiss();
            enviarEmailRecuperacao();
        });
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String atual = texto(p.atual), nova = texto(p.nova), repetir = texto(p.repetir);
            p.campoAtual.setError(null);
            p.campoNova.setError(null);
            p.campoRepetir.setError(null);
            String problema = ValidacaoPalavraPasse.problema(atual, nova, repetir, MINIMO_PALAVRA_PASSE);
            if (problema != null) {
                switch (problema) {
                    case ValidacaoPalavraPasse.FALTA_ATUAL:
                        p.campoAtual.setError(getString(R.string.definicoes_pp_falta_atual));
                        break;
                    case ValidacaoPalavraPasse.CURTA:
                        p.campoNova.setError(getString(R.string.definicoes_pp_curta, MINIMO_PALAVRA_PASSE));
                        break;
                    case ValidacaoPalavraPasse.FRACA:
                        p.campoNova.setError(getString(R.string.definicoes_pp_fraca));
                        break;
                    case ValidacaoPalavraPasse.IGUAL:
                        p.campoNova.setError(getString(R.string.definicoes_pp_igual));
                        break;
                    default:
                        p.campoRepetir.setError(getString(R.string.definicoes_pp_diferentes));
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
                        Toast.makeText(this, R.string.definicoes_pp_ok, Toast.LENGTH_LONG).show();
                    })
                    .addOnFailureListener(e -> {
                        v.setEnabled(true);
                        p.progresso.setVisibility(View.GONE);
                        if (e instanceof FirebaseAuthWeakPasswordException) {
                            p.campoNova.setError(getString(R.string.definicoes_pp_fraca));
                        } else if (e instanceof FirebaseAuthInvalidCredentialsException) {
                            p.campoAtual.setError(getString(R.string.definicoes_pp_errada));
                        } else {
                            p.campoRepetir.setError(getString(R.string.definicoes_pp_falhou));
                        }
                    });
        });
    }

    /** Abre a página "Recuperar acesso" com o email da conta já preenchido. */
    private void enviarEmailRecuperacao() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        startActivity(new android.content.Intent(this, pt.ubi.ecoponto.ui.RecuperarActivity.class)
                .putExtra(pt.ubi.ecoponto.ui.RecuperarActivity.EXTRA_EMAIL,
                        u == null ? null : u.getEmail()));
    }

    private static String texto(TextInputEditText t) {
        return t.getText() == null ? "" : t.getText().toString();
    }
}
