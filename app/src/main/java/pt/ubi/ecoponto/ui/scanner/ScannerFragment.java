package pt.ubi.ecoponto.ui.scanner;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import java.util.ArrayList;
import java.util.List;

import pt.ubi.ecoponto.R;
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
    /** Códigos da lista de consultas recentes, pela mesma ordem (para tocar e voltar a ver). */
    private final List<String> codigosHistorico = new ArrayList<>();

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
        adaptador.aoTocar(i -> {
            if (i >= 0 && i < codigosHistorico.size()) {
                b.codigo.setText(codigosHistorico.get(i));
                vm.procurar(codigosHistorico.get(i)); // vem da cache, funciona sem rede
            }
        });

        criarExemplos();
        b.btnLer.setOnClickListener(v -> lerCodigo());
        b.btnProcurar.setOnClickListener(v -> procurarManual());
        b.codigo.setOnEditorActionListener((v, acao, evento) -> {
            // Botão "pesquisar" do teclado, ou Enter de um teclado físico/emulador.
            boolean enter = evento != null && evento.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && evento.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (acao != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            procurarManual();
            return true;
        });

        vm.aCarregar.observe(getViewLifecycleOwner(), sim -> {
            boolean ocupado = Boolean.TRUE.equals(sim);
            b.progresso.setVisibility(ocupado ? View.VISIBLE : View.INVISIBLE);
            b.btnLer.setEnabled(!ocupado);
            b.btnProcurar.setEnabled(!ocupado);
        });
        vm.mensagem.observe(getViewLifecycleOwner(), ev -> {
            String m = ev.porTratar(); // evento de uso único (não se repete ao rodar)
            if (m != null) Toast.makeText(requireContext(), m, Toast.LENGTH_LONG).show();
        });
        vm.resultado.observe(getViewLifecycleOwner(), p -> mostrar());
        vm.naoEncontrado.observe(getViewLifecycleOwner(), c -> mostrar());
        vm.historico.observe(getViewLifecycleOwner(), produtos -> {
            List<Linha> linhas = new ArrayList<>();
            codigosHistorico.clear();
            for (ProdutoCache p : produtos) {
                linhas.add(new Linha(p.nome, p.codigo, nomes(Triagem.deTexto(p.contentores))));
                codigosHistorico.add(p.codigo);
            }
            adaptador.definir(linhas);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    /** Botões com produtos reais: tocar preenche o código e procura (útil numa demonstração). */
    private void criarExemplos() {
        for (String item : getResources().getStringArray(R.array.triagem_exemplos)) {
            String[] partes = item.split("\\|");
            if (partes.length != 2) continue;
            com.google.android.material.chip.Chip chip = new com.google.android.material.chip.Chip(
                    requireContext(), null, com.google.android.material.R.attr.chipStyle);
            chip.setText(partes[0]);
            chip.setContentDescription(getString(R.string.triagem_exemplo_descricao, partes[0]));
            chip.setOnClickListener(v -> {
                b.codigo.setText(partes[1]);
                esconderTeclado();
                procurarCodigo(partes[1]);
            });
            b.exemplos.addView(chip);
        }
    }

    // ------------------------------------------------------------------ leitura

    /** Leitor do Google Play Services: abre a câmara sem a app precisar da permissão CAMERA. */
    private void lerCodigo() {
        // Só códigos de produtos (EAN/UPC): um código QR ou outro formato não identifica
        // um produto e acabava a ser enviado ao Open Food Facts.
        GmsBarcodeScannerOptions opcoes = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8,
                        Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                .enableAutoZoom()
                .build();
        GmsBarcodeScanner leitor = GmsBarcodeScanning.getClient(requireContext(), opcoes);
        leitor.startScan()
                .addOnSuccessListener(codigo -> {
                    if (b == null || !isAdded()) return;
                    String valor = Triagem.limparCodigo(codigo.getRawValue());
                    b.codigo.setText(valor);
                    esconderTeclado();
                    procurarCodigo(valor);
                })
                .addOnFailureListener(e -> {
                    if (!isAdded()) return;
                    // Primeira utilização: o módulo do leitor ainda está a ser descarregado.
                    boolean aInstalar = e instanceof MlKitException
                            && ((MlKitException) e).getErrorCode() == MlKitException.UNAVAILABLE;
                    if (aInstalar) {
                        ModuleInstall.getClient(requireContext()).installModules(
                                ModuleInstallRequest.newBuilder().addApi(leitor).build());
                    }
                    Toast.makeText(requireContext(), aInstalar ? R.string.triagem_leitor_a_instalar
                            : R.string.triagem_leitor_falhou, Toast.LENGTH_LONG).show();
                });
        // Cancelar (botão voltar) não é um erro: não mostra nada.
    }

    private void procurarManual() {
        String codigo = Triagem.limparCodigo(b.codigo.getText() == null ? "" : b.codigo.getText().toString());
        b.codigo.setText(codigo);
        b.codigo.setSelection(codigo.length());
        esconderTeclado();
        procurarCodigo(codigo);
    }

    /** Valida (tamanho e algarismo de controlo) e só depois vai à internet. */
    private void procurarCodigo(String codigo) {
        if (!codigo.matches("\\d{8}|\\d{12,14}")) {
            b.campoCodigo.setError(getString(R.string.triagem_codigo_invalido));
            return;
        }
        if (!Triagem.codigoValido(codigo)) {
            b.campoCodigo.setError(getString(R.string.triagem_codigo_errado));
            return;
        }
        b.campoCodigo.setError(null);
        vm.procurar(codigo);
    }

    private void esconderTeclado() {
        InputMethodManager imm = (InputMethodManager) requireContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(b.codigo.getWindowToken(), 0);
        b.codigo.clearFocus();
    }

    // ---------------------------------------------------------------- resultado

    private void mostrar() {
        if (b == null) return;
        ProdutoCache p = vm.resultado.getValue();
        String naoExiste = vm.naoEncontrado.getValue();
        if (p == null && naoExiste == null) {
            b.cartao.setVisibility(View.GONE);
            return;
        }
        b.cartao.setVisibility(View.VISIBLE);
        if (p == null) {
            b.produto.setText(getString(R.string.triagem_codigo_valor, naoExiste));
            b.contentor.setText(R.string.triagem_nao_encontrado_titulo);
            b.detalhe.setText(R.string.triagem_nao_encontrado_detalhe);
            pintar(java.util.Collections.singletonList(Triagem.Contentor.DESCONHECIDO));
            mostrarContribuir(naoExiste);
            return;
        }

        List<Triagem.Contentor> contentores = Triagem.deTexto(p.contentores);
        boolean semInfo = contentores.contains(Triagem.Contentor.DESCONHECIDO);
        b.produto.setText(p.nome);
        b.contentor.setText(nomes(contentores));
        pintar(contentores);

        StringBuilder detalhe = new StringBuilder();
        for (Triagem.Contentor c : contentores) {
            if (detalhe.length() > 0) detalhe.append('\n');
            detalhe.append(getString(c.descricao));
        }
        if (contentores.size() > 1) {
            detalhe.append('\n').append(getString(R.string.triagem_varios_materiais));
        }
        if (semInfo) detalhe.append('\n').append(getString(R.string.triagem_sem_info_detalhe));
        b.detalhe.setText(detalhe);
        if (semInfo) mostrarContribuir(p.codigo);
        else b.btnContribuir.setVisibility(View.GONE);
    }

    /** Uma faixa de cor por contentor, ao lado do cartão. */
    private void pintar(List<Triagem.Contentor> contentores) {
        b.cores.removeAllViews();
        for (Triagem.Contentor c : contentores) {
            View faixa = new View(requireContext());
            faixa.setBackgroundColor(ContextCompat.getColor(requireContext(), c.cor));
            b.cores.addView(faixa, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
    }

    /** Abre a página do produto no Open Food Facts para quem quiser acrescentar a embalagem. */
    private void mostrarContribuir(String codigo) {
        b.btnContribuir.setVisibility(View.VISIBLE);
        b.btnContribuir.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://pt.openfoodfacts.org/produto/" + codigo)));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(requireContext(), R.string.triagem_sem_navegador, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private String nomes(List<Triagem.Contentor> contentores) {
        List<String> r = new ArrayList<>();
        for (Triagem.Contentor c : contentores) r.add(getString(c.nome));
        return String.join(" + ", r);
    }
}
