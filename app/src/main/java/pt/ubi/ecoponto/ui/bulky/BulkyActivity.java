package pt.ubi.ecoponto.ui.bulky;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.databinding.ActivityBulkyBinding;
import pt.ubi.ecoponto.ui.common.Ecra;
import pt.ubi.ecoponto.ui.common.LinhaAdapter;

/**
 * Agendamento de recolha de "monstros" (resíduos volumosos) à porta de casa.
 * A lista "Os meus pedidos" atualiza-se em tempo real (novo pedido, estado e
 * resposta da Câmara).
 */
public class BulkyActivity extends AppCompatActivity {

    private ActivityBulkyBinding b;
    private final UserRepository repo = new UserRepository();
    private final LinhaAdapter adaptador = new LinhaAdapter();
    private ListenerRegistration registo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        b = ActivityBulkyBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        b.tipo.setSimpleItems(R.array.tipos_volumosos);
        b.lista.setLayoutManager(new LinearLayoutManager(this));
        b.lista.setAdapter(adaptador);

        b.data.setOnClickListener(v -> escolherData());
        b.btnPedir.setOnClickListener(v -> pedir());
    }

    @Override
    protected void onStart() {
        super.onStart();
        registo = repo.ouvirMinhasRecolhas((linhas, erro) -> {
            if (linhas != null) adaptador.definir(linhas);
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (registo != null) registo.remove();
        registo = null;
    }

    private void escolherData() {
        // Só permite datas a partir de hoje.
        MaterialDatePicker<Long> seletor = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.volumosos_data)
                .setCalendarConstraints(new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointForward.now()).build())
                .build();
        seletor.addOnPositiveButtonClickListener(utcMs -> {
            SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
            fmt.setTimeZone(TimeZone.getTimeZone("UTC")); // o seletor devolve meia-noite UTC
            b.data.setText(fmt.format(new Date(utcMs)));
        });
        seletor.show(getSupportFragmentManager(), "data");
    }

    /** Devolve o texto do campo e marca o erro se estiver vazio. */
    private static String obrigatorio(TextView campo, TextInputLayout caixa) {
        String t = campo.getText() == null ? "" : campo.getText().toString().trim();
        caixa.setError(t.isEmpty() ? "Campo obrigatório" : null);
        return t;
    }

    private void pedir() {
        String tipo = obrigatorio(b.tipo, b.campoTipo);
        String descricao = obrigatorio(b.descricao, b.campoDescricao);
        String morada = obrigatorio(b.morada, b.campoMorada);
        String data = obrigatorio(b.data, b.campoData);
        if (tipo.isEmpty() || descricao.isEmpty() || morada.isEmpty() || data.isEmpty()) return;

        b.progresso.setVisibility(View.VISIBLE);
        b.btnPedir.setEnabled(false);
        repo.criarRecolha(tipo, descricao, morada, data, (v, erro) -> {
            b.progresso.setVisibility(View.INVISIBLE);
            b.btnPedir.setEnabled(true);
            if (erro != null) {
                Toast.makeText(this, "Falha ao enviar o pedido: " + erro,
                        Toast.LENGTH_LONG).show();
                return;
            }
            // A lista atualiza-se sozinha (listener em tempo real).
            Toast.makeText(this, "Pedido de recolha registado.", Toast.LENGTH_LONG).show();
            b.tipo.setText("", false);
            b.descricao.setText("");
            b.data.setText("");
        });
    }
}
