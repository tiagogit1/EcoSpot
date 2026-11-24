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
import pt.ubi.ecoponto.ui.common.EmailPorConfirmar;
import pt.ubi.ecoponto.util.NomePublico;
import pt.ubi.ecoponto.util.Tema;

/**
 * Definições da conta: nome público (ranking), palavra-passe, tema claro/escuro
 * e informação sobre a app. Contas Google não têm palavra-passe nesta app:
 * mudam-na na própria Google.
 */
public class DefinicoesActivity extends AppCompatActivity {

    /** Mínimo do Firebase Authentication; pedimos um pouco mais por segurança. */
    static final int MINIMO_PALAVRA_PASSE = 8;
    private static final int MAXIMO_NOME = NomePublico.MAXIMO; // igual a nomeValido() nas regras

    private ActivityDefinicoesBinding b;
    private final UserRepository repo = new UserRepository();
    private ListenerRegistration perfil;
    private String nome;
    private String freguesia;
    /** Data da última mudança de nome (o servidor só deixa uma a cada 30 dias). */
    private com.google.firebase.Timestamp nomeAlteradoEm;

    /** Escolha do ficheiro onde guardar a exportação dos dados (RGPD). */
    private final androidx.activity.result.ActivityResultLauncher<String> guardarExportacao =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts
                    .CreateDocument("application/json"), this::escreverExportacao);
    private String exportacao;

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
            if (doc == null || !doc.exists()) return;
            if (doc.getString("nome") != null) {
                nome = doc.getString("nome");
                b.nomeAtual.setText(nome);
            }
            nomeAlteradoEm = doc.getTimestamp("nomeAlteradoEm");
            freguesia = doc.getString("freguesia");
            b.freguesiaAtual.setText(freguesia != null ? freguesia
                    : getString(R.string.definicoes_freguesia_nenhuma));
        });
        b.linhaNome.setOnClickListener(v -> mudarNome());
        b.linhaFreguesia.setOnClickListener(v -> escolherFreguesia());

        // Email: confirmado ou por confirmar (sem confirmação não se ganham pontos).
        mostrarEstadoEmail(u);
        b.linhaEmail.setOnClickListener(v -> {
            FirebaseUser atual = FirebaseAuth.getInstance().getCurrentUser();
            if (atual == null || atual.isEmailVerified()) return; // já confirmado: nada a fazer
            EmailPorConfirmar.mostrar(this, () -> mostrarEstadoEmail(
                    FirebaseAuth.getInstance().getCurrentUser()));
        });

        // Privacidade e dados (RGPD).
        b.linhaPolitica.setOnClickListener(v -> startActivity(new android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(getString(R.string.url_privacidade)))));
        b.linhaExportar.setOnClickListener(v -> exportar());
        b.linhaApagar.setOnClickListener(v -> confirmarApagar());
        b.linhaApagarTitulo.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                b.linhaApagarTitulo, androidx.appcompat.R.attr.colorError));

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

    private void mostrarEstadoEmail(FirebaseUser u) {
        if (u == null) return;
        boolean ok = u.isEmailVerified();
        b.emailAtual.setText(u.getEmail() + "\n" + getString(ok
                ? R.string.email_confirmado : R.string.email_por_confirmar));
        b.linhaEmail.setClickable(!ok);
    }

    // ------------------------------------------------------------- freguesia

    private void escolherFreguesia() {
        String[] lista = getResources().getStringArray(R.array.freguesias);
        int atual = java.util.Arrays.asList(lista).indexOf(freguesia);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.definicoes_freguesia)
                .setSingleChoiceItems(lista, atual, (d, i) -> {
                    d.dismiss();
                    repo.definirFreguesia(lista[i], (v, e) -> Toast.makeText(this, e == null
                            ? getString(R.string.definicoes_freguesia_ok) : e, Toast.LENGTH_LONG).show());
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    // ------------------------------------------------------------ RGPD

    private void exportar() {
        b.linhaExportar.setEnabled(false);
        repo.exportarDados((json, e) -> {
            b.linhaExportar.setEnabled(true);
            if (e != null) {
                Toast.makeText(this, getString(R.string.definicoes_exportar_falhou, e), Toast.LENGTH_LONG).show();
                return;
            }
            exportacao = json;
            guardarExportacao.launch("ecospot-os-meus-dados.json");
        });
    }

    private void escreverExportacao(android.net.Uri destino) {
        if (destino == null || exportacao == null) return;
        try (java.io.OutputStream out = getContentResolver().openOutputStream(destino)) {
            if (out == null) throw new java.io.IOException("sem acesso ao ficheiro");
            out.write(exportacao.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(this, R.string.definicoes_exportar_ok, Toast.LENGTH_SHORT).show();
        } catch (java.io.IOException e) {
            Toast.makeText(this, getString(R.string.definicoes_exportar_falhou, e.getMessage()),
                    Toast.LENGTH_LONG).show();
        }
        exportacao = null;
    }

    private void confirmarApagar() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) return;
        if (temPalavraPasse(u)) {
            // Pede a palavra-passe: o Firebase exige um login recente para apagar a conta.
            TextInputLayout campo = new TextInputLayout(this, null,
                    com.google.android.material.R.attr.textInputOutlinedStyle);
            campo.setHint(getString(R.string.login_password));
            campo.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            TextInputEditText texto = new TextInputEditText(campo.getContext());
            texto.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            campo.addView(texto);
            int m = Math.round(24 * getResources().getDisplayMetrics().density);
            android.widget.FrameLayout moldura = new android.widget.FrameLayout(this);
            moldura.setPadding(m, m / 3, m, 0);
            moldura.addView(campo);
            AlertDialog d = new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.definicoes_apagar_titulo)
                    .setMessage(getString(R.string.definicoes_apagar_texto) + "\n\n"
                            + getString(R.string.definicoes_apagar_pp))
                    .setView(moldura)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.definicoes_apagar_confirmar, null)
                    .show();
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String pp = texto.getText() == null ? "" : texto.getText().toString();
                if (pp.isEmpty() || u.getEmail() == null) {
                    campo.setError(getString(R.string.definicoes_pp_falta_atual));
                    return;
                }
                v.setEnabled(false);
                u.reauthenticate(EmailAuthProvider.getCredential(u.getEmail(), pp))
                        .addOnSuccessListener(r -> {
                            d.dismiss();
                            apagarTudo(u);
                        })
                        .addOnFailureListener(e -> {
                            v.setEnabled(true);
                            campo.setError(getString(R.string.definicoes_pp_errada));
                        });
            });
        } else {
            // Conta Google: só é possível se a sessão for recente (menos de 5 minutos).
            long ultimo = u.getMetadata() == null ? 0 : u.getMetadata().getLastSignInTimestamp();
            if (System.currentTimeMillis() - ultimo > 5 * 60 * 1000L) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.definicoes_apagar_titulo)
                        .setMessage(R.string.definicoes_apagar_reentrar)
                        .setPositiveButton(R.string.ok, null)
                        .show();
                return;
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.definicoes_apagar_titulo)
                    .setMessage(R.string.definicoes_apagar_texto)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.definicoes_apagar_confirmar, (d, w) -> apagarTudo(u))
                    .show();
        }
    }

    /** Apaga primeiro os dados (precisa da sessão) e depois a conta de autenticação. */
    private void apagarTudo(FirebaseUser u) {
        b.linhaApagar.setEnabled(false);
        if (perfil != null) perfil.remove();
        repo.apagarDados((v, e) -> {
            if (e != null) {
                b.linhaApagar.setEnabled(true);
                Toast.makeText(this, getString(R.string.definicoes_apagar_falhou, e), Toast.LENGTH_LONG).show();
                return;
            }
            pt.ubi.ecoponto.util.AvisosWorker.cancelar(this);
            u.delete().addOnCompleteListener(t -> {
                FirebaseAuth.getInstance().signOut();
                Toast.makeText(this, t.isSuccessful() ? getString(R.string.definicoes_apagar_ok)
                        : getString(R.string.definicoes_apagar_falhou,
                        t.getException() == null ? "?" : t.getException().getLocalizedMessage()),
                        Toast.LENGTH_LONG).show();
                startActivity(new android.content.Intent(this, pt.ubi.ecoponto.ui.LoginActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
                finish();
            });
        });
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
            if (novo.equals(nome)) {
                d.dismiss();
                return;
            }
            String problema = mensagemNome(this, NomePublico.problema(novo));
            if (problema != null) {
                campo.setError(problema);
                return;
            }
            // Mesmo prazo que o servidor impõe: uma mudança a cada 30 dias.
            if (nomeAlteradoEm != null && !NomePublico.OMISSAO.equals(novo)) {
                long proxima = nomeAlteradoEm.toDate().getTime()
                        + NomePublico.DIAS_ENTRE_MUDANCAS * 86_400_000L;
                if (System.currentTimeMillis() < proxima) {
                    campo.setError(getString(R.string.nome_espera, new java.text.SimpleDateFormat(
                            "dd/MM/yyyy", java.util.Locale.getDefault()).format(new java.util.Date(proxima))));
                    return;
                }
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

    /** Mensagem para o código devolvido por NomePublico.problema (null = sem problema). */
    public static String mensagemNome(android.content.Context c, String codigo) {
        if (codigo == null) return null;
        switch (codigo) {
            case NomePublico.CURTO: return c.getString(R.string.nome_curto);
            case NomePublico.LONGO: return c.getString(R.string.nome_longo);
            case NomePublico.CARACTERES: return c.getString(R.string.nome_caracteres);
            case NomePublico.RESERVADO: return c.getString(R.string.nome_reservado);
            default: return c.getString(R.string.nome_improprio);
        }
    }

    private static String texto(TextInputEditText t) {
        return t.getText() == null ? "" : t.getText().toString();
    }
}
