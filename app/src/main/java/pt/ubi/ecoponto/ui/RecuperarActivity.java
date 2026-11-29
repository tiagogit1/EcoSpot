package pt.ubi.ecoponto.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.ActionCodeSettings;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.databinding.ActivityRecuperarBinding;
import pt.ubi.ecoponto.ui.common.Ecra;

/**
 * Recuperar acesso: pede o email e envia o link do Firebase para criar uma nova
 * palavra-passe. Por segurança, a mensagem é a mesma quer a conta exista quer
 * não (não revela que emails estão registados).
 */
public class RecuperarActivity extends AppCompatActivity {

    public static final String EXTRA_EMAIL = "email";
    private static final String ESTADO_ENVIADO = "enviado";
    private static final long ESPERA_REENVIO_MS = 60_000;
    /** Alojada no Firebase Hosting do projeto (pasta hosting/concluido). */
    static final String URL_CONCLUIDO = "https://ecoponto-pdm.web.app/concluido";

    private ActivityRecuperarBinding b;
    private boolean enviado;
    private CountDownTimer contagem;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.activity.EdgeToEdge.enable(this);
        b = ActivityRecuperarBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        String email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (savedInstanceState == null && email != null) b.email.setText(email);
        enviado = savedInstanceState != null && savedInstanceState.getBoolean(ESTADO_ENVIADO);
        mostrarPasso();

        b.btnVoltar.setOnClickListener(v -> finish());
        b.btnVoltarLogin.setOnClickListener(v -> finish());
        b.btnEnviar.setOnClickListener(v -> enviar());
        b.email.setOnEditorActionListener((v, acao, ev) -> {
            if (acao != EditorInfo.IME_ACTION_SEND) return false;
            enviar();
            return true;
        });
        b.btnReenviar.setOnClickListener(v -> enviar());
        b.btnOutroEmail.setOnClickListener(v -> {
            enviado = false;
            mostrarPasso();
            b.email.requestFocus();
        });
        b.btnAbrirEmail.setOnClickListener(v -> abrirEmail());
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(ESTADO_ENVIADO, enviado);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (contagem != null) contagem.cancel();
    }

    private String email() {
        return b.email.getText() == null ? "" : b.email.getText().toString().trim();
    }

    private void mostrarPasso() {
        b.formulario.setVisibility(enviado ? View.GONE : View.VISIBLE);
        b.enviado.setVisibility(enviado ? View.VISIBLE : View.GONE);
        b.passo2.setAlpha(enviado ? 1f : 0.2f);
        b.passoTexto.setText(enviado ? R.string.recuperar_passo2 : R.string.recuperar_passo1);
        b.ilustracao.setImageResource(enviado ? R.drawable.ic_verificado : R.drawable.ic_cadeado);
        if (enviado) b.enviadoTexto.setText(getString(R.string.recuperar_enviado_texto, email()));
    }

    private void enviar() {
        String email = email();
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            b.campoEmail.setError(getString(R.string.login_erro_email));
            return;
        }
        b.campoEmail.setError(null);
        ocupado(true);
        // O Firebase não deixa editar o texto do email neste projeto (bloqueio do Google
        // para projetos novos): pede-se o modelo em português para não chegar em inglês.
        FirebaseAuth.getInstance().setLanguageCode("pt-PT");
        pedirEmail(email, true);
    }

    /**
     * Envia o email de recuperação. Com "continuação", a página do Google mostra no
     * fim um botão "Continuar" que leva à página da EcoSpot (palavra-passe alterada).
     * Se o Firebase recusar esse endereço, envia o email simples.
     */
    private void pedirEmail(String email, boolean comContinuacao) {
        com.google.android.gms.tasks.Task<Void> pedido = comContinuacao
                ? FirebaseAuth.getInstance().sendPasswordResetEmail(email, continuacao())
                : FirebaseAuth.getInstance().sendPasswordResetEmail(email);
        pedido.addOnCompleteListener(t -> {
                    Exception e = t.getException();
                    // Rede ou demasiados pedidos: avisa. Outros erros (ex.: conta que não
                    // existe) mostram o mesmo ecrã de sucesso, para não revelar quem está registado.
                    if (e instanceof FirebaseNetworkException) {
                        ocupado(false);
                        Toast.makeText(this, R.string.recuperar_sem_rede, Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (e instanceof FirebaseTooManyRequestsException) {
                        ocupado(false);
                        Toast.makeText(this, R.string.recuperar_muitos_pedidos, Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (comContinuacao && e instanceof FirebaseAuthException
                            && !(e instanceof FirebaseAuthInvalidUserException)) {
                        pedirEmail(email, false); // endereço de continuação recusado
                        return;
                    }
                    ocupado(false);
                    enviado = true;
                    mostrarPasso();
                    esperarParaReenviar();
                });
    }

    /** Página final da EcoSpot, aberta pelo botão "Continuar" da página do Google. */
    static ActionCodeSettings continuacao() {
        return ActionCodeSettings.newBuilder()
                .setUrl(URL_CONCLUIDO)
                .setHandleCodeInApp(false)
                .build();
    }

    private void ocupado(boolean sim) {
        b.progresso.setVisibility(sim ? View.VISIBLE : View.INVISIBLE);
        b.btnEnviar.setEnabled(!sim);
        b.btnReenviar.setEnabled(!sim);
    }

    /** Evita pedidos repetidos: o botão "Reenviar" só volta após 60 s. */
    private void esperarParaReenviar() {
        if (contagem != null) contagem.cancel();
        b.btnReenviar.setEnabled(false);
        contagem = new CountDownTimer(ESPERA_REENVIO_MS, 1000) {
            @Override
            public void onTick(long falta) {
                b.btnReenviar.setText(getString(R.string.recuperar_reenviar_em, (falta + 999) / 1000));
            }

            @Override
            public void onFinish() {
                b.btnReenviar.setText(R.string.recuperar_reenviar);
                b.btnReenviar.setEnabled(true);
            }
        }.start();
    }

    private void abrirEmail() {
        Intent i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.recuperar_sem_app_email, Toast.LENGTH_LONG).show();
        }
    }
}
