package pt.ubi.ecoponto.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.util.Patterns;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.auth.UserProfileChangeRequest;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.databinding.ActivityLoginBinding;
import pt.ubi.ecoponto.ui.common.Ecra;

/** Início de sessão e registo: email + palavra-passe, conta Google ou convidado. */
public class LoginActivity extends AppCompatActivity {

    /** Abre logo no formulário de criar conta (vindo do modo convidado). */
    public static final String EXTRA_REGISTO = "registo";

    private static final String ESTADO_REGISTO = "modoRegisto";

    private ActivityLoginBinding b;
    private FirebaseAuth auth;
    private boolean modoRegisto;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.activity.EdgeToEdge.enable(this);
        // Arranque rápido: com sessão iniciada, salta logo para a app sem desenhar o login.
        if (!FirebaseApp.getApps(this).isEmpty()
                && FirebaseAuth.getInstance().getCurrentUser() != null) {
            abrirApp();
            return;
        }
        b = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        // Sem google-services.json o Firebase não arranca: avisa em vez de rebentar.
        if (FirebaseApp.getApps(this).isEmpty()) {
            b.aviso.setVisibility(View.VISIBLE);
            b.btnPrincipal.setEnabled(false);
            b.btnGoogle.setEnabled(false);
            b.btnAlternar.setEnabled(false);
            b.btnEsqueci.setEnabled(false);
            b.btnConvidado.setEnabled(false);
            return;
        }

        auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            abrirApp();
            return;
        }

        modoRegisto = savedInstanceState != null
                ? savedInstanceState.getBoolean(ESTADO_REGISTO)
                : getIntent().getBooleanExtra(EXTRA_REGISTO, false);
        atualizarModo();

        b.btnAlternar.setOnClickListener(v -> {
            modoRegisto = !modoRegisto;
            atualizarModo();
        });
        b.btnPrincipal.setOnClickListener(v -> submeter());
        b.btnGoogle.setOnClickListener(v -> entrarComGoogle());
        b.btnConvidado.setOnClickListener(v -> entrarComoConvidado());
        b.btnPrivacidade.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse(getString(R.string.url_privacidade)))));
        b.btnEsqueci.setOnClickListener(v -> startActivity(new Intent(this, RecuperarActivity.class)
                .putExtra(RecuperarActivity.EXTRA_EMAIL, texto(b.email))));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(ESTADO_REGISTO, modoRegisto);
    }

    private void atualizarModo() {
        b.campoNome.setVisibility(modoRegisto ? View.VISIBLE : View.GONE);
        b.btnEsqueci.setVisibility(modoRegisto ? View.GONE : View.VISIBLE);
        b.btnPrincipal.setText(modoRegisto ? R.string.login_criar_conta : R.string.login_entrar);
        b.btnAlternar.setText(modoRegisto ? R.string.login_ir_entrar : R.string.login_ir_registo);
    }

    private void ocupado(boolean sim) {
        b.progresso.setVisibility(sim ? View.VISIBLE : View.INVISIBLE);
        b.btnPrincipal.setEnabled(!sim);
        b.btnGoogle.setEnabled(!sim);
        b.btnConvidado.setEnabled(!sim);
    }

    /**
     * Sessão anónima do Firebase: dá acesso ao mapa, à triagem e ao ranking. As
     * regras do Firestore impedem o convidado de escrever (pontos, reportes, etc.).
     */
    private void entrarComoConvidado() {
        ocupado(true);
        auth.signInAnonymously()
                .addOnSuccessListener(r -> abrirApp())
                .addOnFailureListener(e -> {
                    // Sem o fornecedor "Anónimo" ativo, o Firebase responde
                    // ADMIN_ONLY_OPERATION / OPERATION_NOT_ALLOWED.
                    String codigo = e instanceof FirebaseAuthException
                            ? ((FirebaseAuthException) e).getErrorCode() : "";
                    if (codigo.contains("ADMIN") || codigo.contains("NOT_ALLOWED")) {
                        ocupado(false);
                        Toast.makeText(this, R.string.login_convidado_inativo,
                                Toast.LENGTH_LONG).show();
                    } else {
                        falhou(e);
                    }
                });
    }

    private static String texto(android.widget.TextView v) {
        return v.getText() == null ? "" : v.getText().toString().trim();
    }

    private void submeter() {
        String nome = texto(b.nome), email = texto(b.email);
        String password = b.password.getText() == null ? "" : b.password.getText().toString();

        // Validação com os erros apresentados junto de cada campo.
        // O nome aparece no ranking: as mesmas regras do servidor (letras, 3 a 24, sem
        // palavras reservadas nem palavrões).
        String problemaNome = modoRegisto ? pt.ubi.ecoponto.ui.profile.DefinicoesActivity
                .mensagemNome(this, pt.ubi.ecoponto.util.NomePublico.problema(nome)) : null;
        b.campoNome.setError(problemaNome);
        b.campoEmail.setError(Patterns.EMAIL_ADDRESS.matcher(email).matches()
                ? null : getString(R.string.login_erro_email));
        b.campoPassword.setError(password.length() >= 6 ? null : getString(R.string.login_erro_password));
        if (b.campoNome.getError() != null || b.campoEmail.getError() != null
                || b.campoPassword.getError() != null) return;

        ocupado(true);
        if (modoRegisto) {
            auth.createUserWithEmailAndPassword(email, password)
                    .addOnSuccessListener(r -> {
                        FirebaseUser u = r.getUser();
                        if (u == null) {
                            abrirApp();
                            return;
                        }
                        // Email de confirmação: sem ele a conta não ganha pontos (regras).
                        u.sendEmailVerification();
                        u.updateProfile(new UserProfileChangeRequest.Builder()
                                        .setDisplayName(nome).build())
                                .addOnCompleteListener(t -> abrirApp());
                    })
                    .addOnFailureListener(this::falhou);
        } else {
            auth.signInWithEmailAndPassword(email, password)
                    .addOnSuccessListener(r -> abrirApp())
                    .addOnFailureListener(this::falhou);
        }
    }

    /** Login federado com o Credential Manager (substitui a antiga API GoogleSignIn). */
    private void entrarComGoogle() {
        // O "default_web_client_id" é gerado pelo plugin google-services quando o
        // login Google está ativo no projeto Firebase.
        int idRecurso = getResources().getIdentifier(
                "default_web_client_id", "string", getPackageName());
        if (idRecurso == 0) {
            Toast.makeText(this, R.string.login_google_inativo, Toast.LENGTH_LONG).show();
            return;
        }

        GetGoogleIdOption opcao = new GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(getString(idRecurso))
                .build();
        GetCredentialRequest pedido = new GetCredentialRequest.Builder()
                .addCredentialOption(opcao)
                .build();

        ocupado(true);
        CredentialManager.create(this).getCredentialAsync(this, pedido, new CancellationSignal(),
                ContextCompat.getMainExecutor(this),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse resposta) {
                        tratarCredencial(resposta.getCredential());
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        if (e instanceof GetCredentialCancellationException) {
                            ocupado(false);
                        } else if (e instanceof NoCredentialException) {
                            // Telemóvel sem nenhuma conta Google (ex.: emulador acabado de criar).
                            ocupado(false);
                            Toast.makeText(LoginActivity.this, R.string.login_google_sem_conta,
                                    Toast.LENGTH_LONG).show();
                        } else {
                            falhou(e);
                        }
                    }
                });
    }

    private void tratarCredencial(Credential c) {
        if (c instanceof CustomCredential
                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
            String idToken = GoogleIdTokenCredential.createFrom(c.getData()).getIdToken();
            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .addOnSuccessListener(r -> abrirApp())
                    .addOnFailureListener(this::falhou);
        } else {
            falhou(new IllegalStateException("Tipo de credencial não suportado"));
        }
    }

    private void falhou(Exception e) {
        ocupado(false);
        Toast.makeText(this, mensagemErro(e), Toast.LENGTH_LONG).show();
    }

    /** Mensagens claras em vez dos erros técnicos (em inglês) do Firebase. */
    private String mensagemErro(Exception e) {
        if (e instanceof com.google.firebase.FirebaseTooManyRequestsException) {
            return getString(R.string.login_erro_tentativas);
        }
        if (e instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException) {
            return getString(R.string.login_erro_existe);
        }
        if (e instanceof com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
                || e instanceof com.google.firebase.auth.FirebaseAuthInvalidUserException) {
            return getString(R.string.login_erro_credenciais);
        }
        if (e instanceof com.google.firebase.FirebaseNetworkException) {
            return getString(R.string.login_erro_rede);
        }
        return getString(R.string.login_falhou, e.getLocalizedMessage());
    }

    private void abrirApp() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
