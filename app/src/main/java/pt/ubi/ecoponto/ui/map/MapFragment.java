package pt.ubi.ecoponto.ui.map;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.location.Location;
import android.os.Bundle;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.Dash;
import com.google.android.gms.maps.model.Gap;
import com.google.android.gms.maps.model.JointType;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MapStyleOptions;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.gms.maps.model.RoundCap;
import com.google.android.material.chip.Chip;
import com.google.maps.android.clustering.ClusterManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.ui.common.EmailPorConfirmar;
import pt.ubi.ecoponto.ui.common.Convidado;
import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.model.Rota;
import pt.ubi.ecoponto.data.repo.EcopontoRepository;
import pt.ubi.ecoponto.data.repo.UserRepository;
import pt.ubi.ecoponto.databinding.FragmentMapBinding;
import pt.ubi.ecoponto.util.AreaGeografica;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Mapa (Google Maps) com os ecopontos coloridos por material, filtros, rota a pé
 * até ao escolhido e validação de presença: "Ganhar pontos" só a menos de 15 m.
 */
public class MapFragment extends Fragment implements OnMapReadyCallback {

    private static final String ESTADO_FILTRO = "filtro";
    private static final float DISTANCIA_MAX_ADICIONAR = 100f;
    /** Afastado ao máximo, vê-se o concelho inteiro. */
    private static final float ZOOM_MINIMO = 10f;

    private FragmentMapBinding b;
    private MapViewModel vm;
    private GoogleMap mapa;
    private FusedLocationProviderClient gps;
    private MarcadorEcoponto icones;

    /** Agrupa os marcadores quando o mapa está afastado (android-maps-utils). */
    private ClusterManager<ItemEcoponto> grupos;
    private RenderizadorEcopontos renderizador;
    private final Map<Long, ItemEcoponto> itens = new HashMap<>();
    private final List<Polyline> linhasRota = new ArrayList<>();
    private Location posicao;
    private Ecoponto selecionado;
    private Rota rotaAtual;
    /** Material escolhido nos filtros; null = todos. */
    private String filtro;
    private boolean camaraCentrada;
    private boolean aOuvirGps;
    private boolean emPrimeiroPlano;

    private final ActivityResultLauncher<String[]> pedirPermissao = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> iniciarLocalizacao());

    private final LocationCallback aoMudarPosicao = new LocationCallback() {
        @Override
        public void onLocationResult(@NonNull LocationResult resultado) {
            Location l = resultado.getLastLocation();
            if (l != null) novaPosicao(l);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        b = FragmentMapBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        // ViewModel ao nível da Activity: os ecopontos sobrevivem à troca de separador e à rotação.
        vm = new ViewModelProvider(requireActivity()).get(MapViewModel.class);
        gps = LocationServices.getFusedLocationProviderClient(requireContext());
        icones = new MarcadorEcoponto(requireContext());
        camaraCentrada = false;
        if (savedInstanceState != null) filtro = savedInstanceState.getString(ESTADO_FILTRO);

        criarFiltros();

        SupportMapFragment f = (SupportMapFragment) getChildFragmentManager()
                .findFragmentById(R.id.mapa);
        if (f != null) f.getMapAsync(this);

        vm.aCarregar.observe(getViewLifecycleOwner(),
                sim -> b.progresso.setVisibility(Boolean.TRUE.equals(sim) ? View.VISIBLE : View.GONE));
        vm.mensagem.observe(getViewLifecycleOwner(), ev -> {
            String m = ev.porTratar(); // evento de uso único (não se repete ao rodar)
            if (m != null) Toast.makeText(requireContext(), m, Toast.LENGTH_LONG).show();
        });
        vm.ecopontos.observe(getViewLifecycleOwner(), lista -> desenharMarcadores());
        vm.rota.observe(getViewLifecycleOwner(), r -> {
            rotaAtual = r;
            desenharRota();
        });

        b.btnPermitir.setOnClickListener(v -> pedirPermissao.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}));
        b.fabProximo.setOnClickListener(v -> irParaMaisProximo());
        b.btnRota.setOnClickListener(v -> {
            if (posicao != null && selecionado != null) {
                vm.calcularRota(posicao.getLatitude(), posicao.getLongitude(), selecionado);
            }
        });
        b.btnPontos.setOnClickListener(v -> ganharPontos());
        b.btnAproximar.setOnClickListener(v -> {
            if (mapa != null) mapa.animateCamera(CameraUpdateFactory.zoomIn());
        });
        b.btnLegenda.setOnClickListener(v -> mostrarLegenda());
        b.btnAfastar.setOnClickListener(v -> {
            if (mapa != null) mapa.animateCamera(CameraUpdateFactory.zoomOut());
        });

        // Primeira abertura sem permissão: pede-a logo.
        if (savedInstanceState == null && !temPermissao()) {
            b.btnPermitir.performClick();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(ESTADO_FILTRO, filtro);
    }

    @Override
    public void onResume() {
        super.onResume();
        emPrimeiroPlano = true;
        iniciarLocalizacao();
    }

    @Override
    public void onPause() {
        super.onPause();
        emPrimeiroPlano = false;
        // Poupa bateria: sem atualizações de GPS com o ecrã em segundo plano.
        if (aOuvirGps) {
            gps.removeLocationUpdates(aoMudarPosicao);
            aOuvirGps = false;
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        itens.clear();
        grupos = null;
        renderizador = null;
        linhasRota.clear();
        mapa = null;
        b = null;
    }

    // ---------------------------------------------------------------- filtros

    private void criarFiltros() {
        List<String> opcoes = new ArrayList<>();
        opcoes.add(getString(R.string.filtro_todos));
        for (String s : getResources().getStringArray(R.array.filtros_materiais)) opcoes.add(s);

        for (int i = 0; i < opcoes.size(); i++) {
            String nome = opcoes.get(i);
            final String valor = i == 0 ? null : nome;
            Chip chip = new Chip(requireContext(), null,
                    com.google.android.material.R.attr.chipStyle);
            chip.setText(nome);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setId(View.generateViewId());
            pintarFiltro(chip, valor == null ? R.color.verde : MarcadorEcoponto.corDe(nome),
                    valor != null);
            chip.setChecked(valor == null ? filtro == null : valor.equals(filtro));
            chip.setOnCheckedChangeListener((c, marcado) -> {
                if (!marcado) return;
                filtro = valor;
                if (selecionado != null && !passaFiltro(selecionado)) selecionar(null);
                desenharMarcadores();
            });
            b.filtros.addView(chip);
        }
    }

    /**
     * Filtro com a cor do material: bolinha da cor à esquerda e, quando está
     * escolhido, fundo e contorno nessa cor. Fundo opaco para se ler sobre o mapa.
     */
    private void pintarFiltro(Chip chip, int corRes, boolean comBola) {
        int cor = ContextCompat.getColor(requireContext(), corRes);
        int superficie = corDoTema(com.google.android.material.R.attr.colorSurface);
        int texto = corDoTema(com.google.android.material.R.attr.colorOnSurface);
        int[][] estados = {{android.R.attr.state_checked}, {}};
        float dp = getResources().getDisplayMetrics().density;

        chip.setChipBackgroundColor(new android.content.res.ColorStateList(estados,
                new int[]{misturar(cor, superficie, 0.22f), superficie}));
        chip.setChipStrokeColor(new android.content.res.ColorStateList(estados,
                new int[]{cor, corDoTema(com.google.android.material.R.attr.colorOutlineVariant)}));
        chip.setChipStrokeWidth(dp * 1.2f);
        chip.setTextColor(texto);
        chip.setElevation(dp * 2);
        if (comBola) {
            android.graphics.drawable.GradientDrawable bola = new android.graphics.drawable.GradientDrawable();
            bola.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bola.setColor(cor);
            bola.setStroke(Math.round(dp), 0x33000000);
            chip.setChipIcon(bola);
            chip.setChipIconSize(dp * 12);
            chip.setChipIconVisible(true);
            chip.setIconStartPadding(dp * 6);
        }
    }

    private int corDoTema(int atributo) {
        android.util.TypedValue v = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(atributo, v, true);
        return v.resourceId != 0 ? ContextCompat.getColor(requireContext(), v.resourceId) : v.data;
    }

    /** Mistura a cor com o fundo (0 = só fundo, 1 = só cor). */
    private static int misturar(int cor, int fundo, float quanto) {
        return androidx.core.graphics.ColorUtils.blendARGB(fundo, cor, quanto);
    }

    /** Etiquetas coloridas com os materiais do ecoponto escolhido (não clicáveis). */
    private void mostrarMateriais(String tipos) {
        b.materiais.removeAllViews();
        if (tipos == null) return;
        float dp = getResources().getDisplayMetrics().density;
        int superficie = corDoTema(com.google.android.material.R.attr.colorSurface);
        for (String m : tipos.split(",\\s*")) {
            if (m.isEmpty()) continue;
            int cor = ContextCompat.getColor(requireContext(), MarcadorEcoponto.corDe(m));
            Chip c = new Chip(requireContext(), null,
                    com.google.android.material.R.attr.chipStyle);
            c.setText(m);
            c.setClickable(false);
            c.setFocusable(false);
            c.setCheckable(false);
            c.setEnsureMinTouchTargetSize(false);
            c.setChipMinHeight(dp * 28);
            c.setTextSize(13);
            c.setChipBackgroundColor(android.content.res.ColorStateList.valueOf(
                    misturar(cor, superficie, 0.18f)));
            c.setChipStrokeColor(android.content.res.ColorStateList.valueOf(cor));
            c.setChipStrokeWidth(dp);
            android.graphics.drawable.GradientDrawable bola = new android.graphics.drawable.GradientDrawable();
            bola.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bola.setColor(cor);
            c.setChipIcon(bola);
            c.setChipIconSize(dp * 10);
            c.setChipIconVisible(true);
            b.materiais.addView(c);
        }
    }

    private boolean passaFiltro(Ecoponto e) {
        return filtro == null || (e.tipos != null && e.tipos.contains(filtro));
    }

    // ------------------------------------------------------------------- mapa

    @SuppressLint("MissingPermission")
    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        mapa = googleMap;
        boolean escuro = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        mapa.setMapStyle(MapStyleOptions.loadRawResourceStyle(requireContext(),
                escuro ? R.raw.mapa_escuro : R.raw.mapa_claro));

        mapa.getUiSettings().setMapToolbarEnabled(false);
        mapa.getUiSettings().setCompassEnabled(true);
        mapa.getUiSettings().setMyLocationButtonEnabled(true);
        // O mapa fica limitado ao concelho da Covilhã, que é a área da app.
        AreaGeografica c = vm.concelho;
        mapa.setLatLngBoundsForCameraTarget(new LatLngBounds(
                new LatLng(c.minLat, c.minLon), new LatLng(c.maxLat, c.maxLon)));
        mapa.setMinZoomPreference(ZOOM_MINIMO);
        mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(
                new LatLng(c.centroLat(), c.centroLon()), ZOOM_MINIMO + 0.5f));
        desenharLimiteConcelho();

        grupos = new ClusterManager<>(requireContext(), mapa);
        renderizador = new RenderizadorEcopontos(requireContext(), mapa, grupos, icones);
        grupos.setRenderer(renderizador);
        mapa.setOnMarkerClickListener(grupos);
        grupos.setOnClusterItemClickListener(item -> {
            selecionar(item.ecoponto);
            mapa.animateCamera(CameraUpdateFactory.newLatLng(item.getPosition()));
            return true; // os detalhes aparecem no cartão inferior
        });
        // Tocar num grupo aproxima o mapa até se verem os ecopontos separados.
        grupos.setOnClusterClickListener(grupo -> {
            LatLngBounds.Builder limites = new LatLngBounds.Builder();
            for (ItemEcoponto i : grupo.getItems()) limites.include(i.getPosition());
            mapa.animateCamera(CameraUpdateFactory.newLatLngBounds(limites.build(), 160));
            return true;
        });
        mapa.setOnMapClickListener(p -> selecionar(null));
        mapa.setOnMapLongClickListener(this::pedirNovoEcoponto);
        // Ao parar de arrastar o mapa, mostra os ecopontos da zona visível.
        // Como só há os do concelho (algumas centenas), podem ver-se todos de uma vez.
        mapa.setOnCameraIdleListener(() -> {
            if (mapa == null) return;
            if (grupos != null) grupos.onCameraIdle();
            LatLngBounds v = mapa.getProjection().getVisibleRegion().latLngBounds;
            vm.areaVisivel(v.southwest.latitude, v.northeast.latitude,
                    v.southwest.longitude, v.northeast.longitude);
        });

        // Os controlos do mapa ficam abaixo dos filtros e acima do cartão.
        b.topo.post(this::ajustarMargensMapa);
        desenharMarcadores();
        desenharRota();
        iniciarLocalizacao();
    }

    /** Contorno discreto do concelho, para se perceber a área coberta pela app. */
    private void desenharLimiteConcelho() {
        int cor = ContextCompat.getColor(requireContext(), R.color.verde);
        for (double[][] anel : vm.concelho.aneis()) {
            PolylineOptions o = new PolylineOptions().width(5f).color((cor & 0x00FFFFFF) | 0x99000000)
                    .pattern(java.util.Arrays.asList(new Dash(20f), new Gap(12f))).zIndex(0.1f);
            for (double[] p : anel) o.add(new LatLng(p[0], p[1]));
            mapa.addPolyline(o);
        }
    }

    private void ajustarMargensMapa() {
        if (mapa == null || b == null) return;
        int baixo = b.cartao.getVisibility() == View.VISIBLE ? b.cartao.getHeight() + 24 : 0;
        mapa.setPadding(0, b.topo.getHeight(), 0, baixo);
    }

    /**
     * Sincroniza os ecopontos do mapa com a lista atual (já filtrada). Só refaz os
     * grupos quando o conjunto muda, para não piscar ao arrastar o mapa.
     */
    private void desenharMarcadores() {
        if (mapa == null || grupos == null) return;
        List<Ecoponto> lista = vm.ecopontos.getValue();
        Map<Long, Ecoponto> visiveis = new HashMap<>();
        if (lista != null) {
            for (Ecoponto e : lista) if (passaFiltro(e)) visiveis.put(e.id, e);
        }
        boolean mudou = visiveis.size() != itens.size();
        if (!mudou) {
            for (Map.Entry<Long, Ecoponto> e : visiveis.entrySet()) {
                ItemEcoponto atual = itens.get(e.getKey());
                if (atual == null || !Objects.equals(atual.ecoponto.tipos, e.getValue().tipos)) {
                    mudou = true;
                    break;
                }
            }
        }
        if (mudou) {
            itens.clear();
            grupos.clearItems();
            for (Ecoponto e : visiveis.values()) {
                ItemEcoponto item = new ItemEcoponto(e);
                itens.put(e.id, item);
                grupos.addItem(item);
            }
            grupos.cluster();
        }
        if (!vm.dicaMostrada && !visiveis.isEmpty()) {
            vm.dicaMostrada = true;
            Toast.makeText(requireContext(), R.string.mapa_dica_adicionar, Toast.LENGTH_LONG).show();
        }
    }

    /** Legenda: que material corresponde a cada cor dos marcadores. */
    private void mostrarLegenda() {
        int[][] linhas = {
                {R.color.ecoponto_amarelo, R.string.legenda_embalagens},
                {R.color.ecoponto_azul, R.string.legenda_papel},
                {R.color.ecoponto_verde, R.string.legenda_vidro},
                {R.color.ecoponto_vermelho, R.string.legenda_pilhas},
                {R.color.ecoponto_laranja, R.string.legenda_oleos},
                {R.color.ecoponto_roxo, R.string.legenda_roupa},
                {R.color.ecoponto_castanho, R.string.legenda_eletricos},
                {R.color.ecoponto_verde_escuro, R.string.legenda_lixo},
                {R.color.ecoponto_cinza, R.string.legenda_sem_info},
        };
        float dp = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout lista = new android.widget.LinearLayout(requireContext());
        lista.setOrientation(android.widget.LinearLayout.VERTICAL);
        lista.setPadding((int) (24 * dp), (int) (8 * dp), (int) (24 * dp), 0);
        for (int[] l : linhas) {
            android.widget.TextView t = new android.widget.TextView(requireContext());
            t.setText(l[1]);
            t.setTextSize(16);
            t.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
            t.setCompoundDrawablePadding((int) (12 * dp));
            android.graphics.drawable.GradientDrawable bola = new android.graphics.drawable.GradientDrawable();
            bola.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bola.setColor(ContextCompat.getColor(requireContext(), l[0]));
            bola.setSize((int) (18 * dp), (int) (18 * dp));
            t.setCompoundDrawablesRelativeWithIntrinsicBounds(bola, null, null, null);
            lista.addView(t);
        }
        // Forma do marcador: quadrado = ponto de entrega dentro de uma loja.
        android.widget.TextView loja = new android.widget.TextView(requireContext());
        loja.setText(R.string.legenda_loja);
        loja.setTextSize(16);
        loja.setPadding(0, (int) (10 * dp), 0, (int) (6 * dp));
        loja.setCompoundDrawablePadding((int) (12 * dp));
        android.graphics.drawable.GradientDrawable quadrado = new android.graphics.drawable.GradientDrawable();
        quadrado.setCornerRadius(4 * dp);
        quadrado.setColor(ContextCompat.getColor(requireContext(), R.color.ecoponto_vermelho));
        quadrado.setSize((int) (18 * dp), (int) (18 * dp));
        loja.setCompoundDrawablesRelativeWithIntrinsicBounds(quadrado, null, null, null);
        lista.addView(loja);
        android.widget.TextView rodape = new android.widget.TextView(requireContext());
        rodape.setText(R.string.mapa_legenda_rodape);
        rodape.setPadding(0, (int) (12 * dp), 0, 0);
        lista.addView(rodape);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.mapa_legenda)
                .setView(lista)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    /** Toque longo no mapa: adicionar um ecoponto que não aparece. */
    private void pedirNovoEcoponto(LatLng ponto) {
        if (Convidado.ativo(requireContext())) {
            Convidado.pedirConta(requireActivity(), R.string.convidado_adicionar);
            return;
        }
        if (!EmailPorConfirmar.verificar(requireActivity())) return;
        if (posicao == null) {
            Toast.makeText(requireContext(), R.string.mapa_espera_gps, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!vm.concelho.contem(ponto.latitude, ponto.longitude)) {
            Toast.makeText(requireContext(), R.string.mapa_so_concelho, Toast.LENGTH_LONG).show();
            return;
        }
        float[] d = new float[1];
        Location.distanceBetween(posicao.getLatitude(), posicao.getLongitude(),
                ponto.latitude, ponto.longitude, d);
        // Só se pode adicionar perto de onde se está: evita registos inventados.
        if (d[0] > DISTANCIA_MAX_ADICIONAR) {
            Toast.makeText(requireContext(), getString(R.string.mapa_adicionar_longe,
                    DISTANCIA_MAX_ADICIONAR), Toast.LENGTH_LONG).show();
            return;
        }
        String[] materiais = getResources().getStringArray(R.array.filtros_materiais);
        boolean[] escolhidos = new boolean[materiais.length];
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.mapa_adicionar_titulo)
                .setMultiChoiceItems(materiais, escolhidos, (dlg, i, marcado) -> escolhidos[i] = marcado)
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.adicionar, (dlg, w) -> {
                    List<String> tipos = new ArrayList<>();
                    for (int i = 0; i < materiais.length; i++) if (escolhidos[i]) tipos.add(materiais[i]);
                    if (tipos.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.mapa_escolhe_material,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    vm.adicionarEcoponto(getString(R.string.ecoponto), ponto.latitude, ponto.longitude,
                            String.join(", ", tipos));
                })
                .show();
    }

    private void desenharRota() {
        if (mapa == null || b == null) return;
        for (Polyline p : linhasRota) p.remove();
        linhasRota.clear();
        if (rotaAtual == null || rotaAtual.pontos.isEmpty()) {
            atualizarCartao();
            return;
        }

        List<LatLng> pontos = new ArrayList<>();
        LatLngBounds.Builder limites = new LatLngBounds.Builder();
        for (double[] p : rotaAtual.pontos) {
            LatLng ponto = new LatLng(p[0], p[1]);
            pontos.add(ponto);
            limites.include(ponto);
        }
        // Duas linhas sobrepostas: contorno branco por baixo, azul por cima.
        linhasRota.add(mapa.addPolyline(new PolylineOptions().addAll(pontos)
                .width(22f).color(0xFFFFFFFF).zIndex(0.5f)
                .startCap(new RoundCap()).endCap(new RoundCap()).jointType(JointType.ROUND)));
        linhasRota.add(mapa.addPolyline(new PolylineOptions().addAll(pontos)
                .width(14f).color(ContextCompat.getColor(requireContext(), R.color.rota)).zIndex(0.6f)
                .startCap(new RoundCap()).endCap(new RoundCap()).jointType(JointType.ROUND)));

        atualizarCartao();
        b.cartao.post(() -> {
            ajustarMargensMapa();
            if (mapa == null) return;
            if (rotaAtual.distanciaMetros < 150) {
                // Destino mesmo ao lado: basta aproximar.
                mapa.animateCamera(CameraUpdateFactory.newLatLngZoom(
                        pontos.get(pontos.size() - 1), 18f));
            } else {
                mapa.animateCamera(CameraUpdateFactory.newLatLngBounds(limites.build(), 120));
            }
        });
    }

    // ------------------------------------------------------------ localização

    private boolean temPermissao() {
        return ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    private void iniciarLocalizacao() {
        if (b == null) return;
        if (!temPermissao()) {
            b.semPermissao.setVisibility(View.VISIBLE);
            return;
        }
        b.semPermissao.setVisibility(View.GONE);
        // Ponto azul, círculo de precisão e botão "a minha posição" do próprio Google Maps.
        if (mapa != null) mapa.setMyLocationEnabled(true);
        if (aOuvirGps || !emPrimeiroPlano) return;
        LocationRequest pedido = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000)
                .setMinUpdateIntervalMillis(1500)
                .build();
        gps.requestLocationUpdates(pedido, aoMudarPosicao, Looper.getMainLooper());
        aOuvirGps = true;
        // Arranque mais rápido: usa já a última posição conhecida, sem esperar pelo GPS.
        if (posicao == null) {
            gps.getLastLocation().addOnSuccessListener(l -> {
                if (l != null && posicao == null) novaPosicao(l);
            });
        }
    }

    private void novaPosicao(Location l) {
        posicao = l;
        if (b == null) return;
        if (!camaraCentrada && mapa != null) {
            camaraCentrada = true;
            if (!vm.concelho.contem(l.getLatitude(), l.getLongitude())) {
                Toast.makeText(requireContext(), R.string.mapa_fora_concelho, Toast.LENGTH_LONG).show();
                atualizarCartao();
                return;
            }
            mapa.moveCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(l.getLatitude(), l.getLongitude()), 16f));
        }
        atualizarCartao();
    }

    private float distanciaAte(Ecoponto e) {
        float[] r = new float[1];
        Location.distanceBetween(posicao.getLatitude(), posicao.getLongitude(), e.lat, e.lon, r);
        return r[0];
    }

    private void irParaMaisProximo() {
        if (posicao == null) {
            Toast.makeText(requireContext(), R.string.mapa_espera_gps, Toast.LENGTH_SHORT).show();
            return;
        }
        final Location daqui = posicao;
        vm.procurarMaisProximo(daqui.getLatitude(), daqui.getLongitude(), filtro, melhor -> {
            if (b == null) return;
            if (melhor == null) {
                Toast.makeText(requireContext(), filtro == null
                        ? getString(R.string.mapa_nenhum_concelho)
                        : getString(R.string.mapa_nenhum_material, filtro.toLowerCase(Locale.ROOT)),
                        Toast.LENGTH_LONG).show();
                return;
            }
            selecionar(melhor);
            vm.calcularRota(daqui.getLatitude(), daqui.getLongitude(), melhor);
        });
    }

    private void selecionar(@Nullable Ecoponto e) {
        Ecoponto anterior = selecionado;
        if (anterior != e && rotaAtual != null) {
            // A rota anterior deixa de fazer sentido para outro destino.
            vm.rota.setValue(null);
        }
        selecionado = e;
        // Só redesenha os dois marcadores que mudaram de estado.
        if (anterior != null) realcar(anterior, false);
        if (e != null) realcar(e, true);
        atualizarCartao();
        if (b != null) b.cartao.post(this::ajustarMargensMapa);
    }

    private void realcar(Ecoponto e, boolean sim) {
        if (renderizador == null) return;
        if (sim) renderizador.setSelecionado(e.id);
        else if (selecionado == null) renderizador.setSelecionado(Long.MIN_VALUE);
        ItemEcoponto item = itens.get(e.id);
        Marker m = item == null ? null : renderizador.getMarker(item);
        if (m == null) return; // está dentro de um grupo
        m.setIcon(icones.icone(e.tipos, sim, e.daLoja()));
        m.setZIndex(sim ? 2f : 1f);
    }

    // --------------------------------------------------- cartão e geofencing

    private void atualizarCartao() {
        if (b == null) return;
        if (selecionado == null) {
            b.cartao.setVisibility(View.GONE);
            return;
        }
        b.cartao.setVisibility(View.VISIBLE);
        b.categoria.setText(selecionado.comunidade ? R.string.mapa_categoria_comunidade
                : selecionado.daLoja() ? R.string.mapa_categoria_loja
                : selecionado.soLixoComum() ? R.string.mapa_categoria_lixo
                : R.string.mapa_categoria_rua);
        b.nome.setText(selecionado.nome);
        mostrarMateriais(selecionado.tipos);
        b.fonte.setText(selecionado.fonte());

        if (posicao == null) {
            b.distancia.setText(R.string.mapa_espera_gps);
            b.btnRota.setEnabled(false);
            b.btnPontos.setEnabled(false);
            b.dica.setText("");
            return;
        }
        b.btnRota.setEnabled(true);

        float d = distanciaAte(selecionado);
        String texto = getString(R.string.mapa_linha_reta, formatarDistancia(d));
        if (rotaAtual != null) {
            texto += "\n" + getString(R.string.mapa_a_pe, formatarDistancia(rotaAtual.distanciaMetros),
                    Math.max(1, Math.round(rotaAtual.duracaoSegundos / 60)));
        }
        b.distancia.setText(texto);
        if (selecionado.soLixoComum() || EcopontoRepository.LIXO_COMUM.equals(selecionado.tipos)) {
            b.btnPontos.setEnabled(false);
            b.dica.setText(R.string.mapa_dica_lixo_comum);
            return;
        }
        if (selecionado.comunidade) {
            b.btnPontos.setEnabled(false);
            b.dica.setText(R.string.mapa_dica_comunidade);
            return;
        }

        // Validação de presença: dentro do raio e com uma localização verdadeira.
        boolean simulada = LocationCompat.isMock(posicao);
        boolean perto = d <= Gamification.RAIO_METROS;
        boolean jaVisitado = vm.visitadosHoje.contains(chaveVisita(selecionado));
        b.btnPontos.setEnabled(perto && !simulada && !jaVisitado);
        if (jaVisitado) {
            b.dica.setText(R.string.mapa_dica_ja_visitado);
        } else if (simulada) {
            b.dica.setText(R.string.mapa_dica_simulada);
        } else if (perto && Convidado.ativo(requireContext())) {
            b.dica.setText(R.string.mapa_dica_convidado);
        } else if (perto) {
            b.dica.setText(getString(R.string.mapa_dica_perto, Gamification.PONTOS_CHECKIN));
        } else {
            b.dica.setText(getString(R.string.mapa_dica_longe, Gamification.RAIO_METROS));
        }
    }

    /** Igual ao id do registo de visita no servidor: "ecopontoId_dia". */
    private static String chaveVisita(Ecoponto e) {
        return e.id + "_" + Gamification.dia(System.currentTimeMillis());
    }

    private static String formatarDistancia(double metros) {
        return metros < 1000
                ? String.format(Locale.getDefault(), "%.0f m", metros)
                : String.format(Locale.getDefault(), "%.1f km", metros / 1000);
    }

    private void ganharPontos() {
        if (Convidado.ativo(requireContext())) {
            Convidado.pedirConta(requireActivity(), R.string.convidado_pontos);
            return;
        }
        if (!EmailPorConfirmar.verificar(requireActivity())) return;
        if (selecionado == null || selecionado.comunidade
                || EcopontoRepository.LIXO_COMUM.equals(selecionado.tipos)) return;
        if (posicao == null) return;
        final Ecoponto visitado = selecionado;
        b.btnPontos.setEnabled(false);
        new UserRepository().checkin(selecionado, posicao.getLatitude(), posicao.getLongitude(),
                (v, erro) -> {
            if (!isAdded() || b == null) return;
            if (erro == null) vm.visitadosHoje.add(chaveVisita(visitado));
            Toast.makeText(requireContext(), erro == null
                    ? getString(R.string.mapa_pontos_ganhos, Gamification.PONTOS_CHECKIN)
                    : erro, Toast.LENGTH_LONG).show();
            atualizarCartao();
        });
    }
}
