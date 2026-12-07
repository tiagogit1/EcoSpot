package pt.ubi.ecoponto.ui.bulky;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import pt.ubi.ecoponto.util.Rotulos;
import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.data.repo.ContactosRepository;
import pt.ubi.ecoponto.ui.common.ContactosCartao;
import pt.ubi.ecoponto.util.Contactos;
import pt.ubi.ecoponto.ui.common.EmailPorConfirmar;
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
    private BulkyViewModel vm;
    private final LinhaAdapter adaptador = new LinhaAdapter();
    private com.google.firebase.firestore.ListenerRegistration registoContactos;

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (registoContactos != null) registoContactos.remove();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        androidx.activity.EdgeToEdge.enable(this);
        b = ActivityBulkyBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        Ecra.ajustarMargens(b.raiz, true);

        b.tipo.setSimpleItems(R.array.tipos_volumosos);
        // Quem faz a recolha e o ecocentro (para levar os objetos sem esperar).
        registoContactos = new ContactosRepository().ouvir(this, (l, e) ->
                ContactosCartao.mostrar(b.contactos, R.string.contactos_volumosos,
                        R.string.contactos_volumosos_info, Contactos.doTema(l, Contactos.TEMA_VOLUMOSOS)));
        b.lista.setLayoutManager(new LinearLayoutManager(this));
        b.lista.setAdapter(adaptador);

        b.data.setOnClickListener(v -> escolherData());
        b.btnPedir.setOnClickListener(v -> pedir());

        // A lista e o envio vivem no ViewModel: sobrevivem à rotação do ecrã.
        vm = new ViewModelProvider(this).get(BulkyViewModel.class);
        vm.pedidos.observe(this, adaptador::definir);
        vm.aEnviar.observe(this, sim -> {
            boolean ocupado = Boolean.TRUE.equals(sim);
            b.progresso.setVisibility(ocupado ? View.VISIBLE : View.INVISIBLE);
            b.btnPedir.setEnabled(!ocupado);
        });
        vm.enviado.observe(this, ev -> {
            if (ev.porTratar() == null) return;
            Toast.makeText(this, R.string.volumosos_registado, Toast.LENGTH_LONG).show();
            b.tipo.setText("", false);
            b.descricao.setText("");
            b.data.setText("");
        });
        vm.erro.observe(this, ev -> {
            String e = ev.porTratar();
            if (e != null) {
                Toast.makeText(this, getString(R.string.volumosos_falha, e), Toast.LENGTH_LONG).show();
            }
        });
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
        caixa.setError(t.isEmpty() ? caixa.getContext().getString(R.string.campo_obrigatorio) : null);
        return t;
    }

    private void pedir() {
        if (!EmailPorConfirmar.verificar(this)) return;
        String tipo = Rotulos.valor(getResources(), R.array.tipos_volumosos,
                R.array.valores_tipos_volumosos, obrigatorio(b.tipo, b.campoTipo));
        String descricao = obrigatorio(b.descricao, b.campoDescricao);
        String morada = obrigatorio(b.morada, b.campoMorada);
        String data = obrigatorio(b.data, b.campoData);
        if (tipo.isEmpty() || descricao.isEmpty() || morada.isEmpty() || data.isEmpty()) return;

        vm.pedir(tipo, descricao, morada, data);
    }
}
