package pt.ubi.ecoponto.ui.scanner;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.util.ArrayList;
import java.util.List;

import pt.ubi.ecoponto.data.model.Linha;
import pt.ubi.ecoponto.data.model.ProdutoCache;
import pt.ubi.ecoponto.databinding.FragmentScannerBinding;
import pt.ubi.ecoponto.ui.common.LinhaAdapter;
import pt.ubi.ecoponto.util.Triagem;

/** "Onde deito isto?": lê um código de barras e indica o contentor certo. */
public class ScannerFragment extends Fragment {

    private FragmentScannerBinding b;
    private ScannerViewModel vm;
    private final LinhaAdapter adaptador = new LinhaAdapter();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        b = FragmentScannerBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(requireActivity()).get(ScannerViewModel.class);

        b.lista.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.lista.setAdapter(adaptador);

        b.btnLer.setOnClickListener(v -> lerCodigo());
        b.btnProcurar.setOnClickListener(v -> procurarManual());
        b.codigo.setOnEditorActionListener((v, acao, evento) -> {
            if (acao != EditorInfo.IME_ACTION_SEARCH) return false;
            procurarManual();
            return true;
        });

        vm.aCarregar.observe(getViewLifecycleOwner(), sim -> {
            boolean ocupado = Boolean.TRUE.equals(sim);
            b.progresso.setVisibility(ocupado ? View.VISIBLE : View.INVISIBLE);
            b.btnLer.setEnabled(!ocupado);
            b.btnProcurar.setEnabled(!ocupado);
        });
        vm.mensagem.observe(getViewLifecycleOwner(), m -> {
            if (m == null) return;
            Toast.makeText(requireContext(), m, Toast.LENGTH_LONG).show();
            vm.mensagem.setValue(null);
        });
        vm.resultado.observe(getViewLifecycleOwner(), this::mostrarResultado);
        vm.historico.observe(getViewLifecycleOwner(), produtos -> {
            List<Linha> linhas = new ArrayList<>();
            for (ProdutoCache p : produtos) {
                linhas.add(new Linha(p.nome, p.codigo, nomes(Triagem.deTexto(p.contentores))));
            }
            adaptador.definir(linhas);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    /** Leitor do Google Play Services: abre a câmara sem a app precisar da permissão CAMERA. */
    private void lerCodigo() {
        GmsBarcodeScanning.getClient(requireContext()).startScan()
                .addOnSuccessListener(codigo -> {
                    String valor = codigo.getRawValue();
                    if (valor != null && b != null) {
                        b.codigo.setText(valor);
                        vm.procurar(valor);
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "Não foi possível abrir o leitor. "
                                + "Escreve o código manualmente.", Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void procurarManual() {
        String codigo = b.codigo.getText() == null ? "" : b.codigo.getText().toString().trim();
        boolean valido = codigo.matches("\\d{8,14}");
        b.campoCodigo.setError(valido ? null : "8 a 14 dígitos");
        if (valido) vm.procurar(codigo);
    }

    private void mostrarResultado(@Nullable ProdutoCache p) {
        if (p == null) {
            b.cartao.setVisibility(View.GONE);
            return;
        }
        List<Triagem.Contentor> contentores = Triagem.deTexto(p.contentores);
        b.cartao.setVisibility(View.VISIBLE);
        b.produto.setText(p.nome);
        b.contentor.setText(nomes(contentores));
        b.cor.setBackgroundColor(ContextCompat.getColor(requireContext(), contentores.get(0).cor));

        StringBuilder detalhe = new StringBuilder();
        for (Triagem.Contentor c : contentores) {
            if (detalhe.length() > 0) detalhe.append('\n');
            detalhe.append(c.descricao);
        }
        if (contentores.size() > 1) {
            detalhe.append("\nEmbalagem com vários materiais: separa-os antes de depositar.");
        }
        b.detalhe.setText(detalhe);
    }

    private static String nomes(List<Triagem.Contentor> contentores) {
        List<String> r = new ArrayList<>();
        for (Triagem.Contentor c : contentores) r.add(c.nome);
        return String.join(" + ", r);
    }
}
