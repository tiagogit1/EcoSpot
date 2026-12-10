package pt.ubi.ecoponto;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.swipeUp;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import pt.ubi.ecoponto.data.repo.RgpdRepository;
import pt.ubi.ecoponto.ui.LoginActivity;
import pt.ubi.ecoponto.util.Gamification;

/**
 * Fluxos de uma conta registada, de ponta a ponta, contra os emuladores do Firebase
 * (com as regras verdadeiras do firestore.rules).
 */
@RunWith(AndroidJUnit4.class)
public class ContaRegistadaTest {

    /**
     * O mapa pede a localização ao abrir: sem isto, o diálogo do sistema fica por
     * cima do ecrã principal e nenhum teste consegue tocar na app.
     */
    @org.junit.Rule
    public final androidx.test.rule.GrantPermissionRule localizacao =
            androidx.test.rule.GrantPermissionRule.grant(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION);


    private static final String PP = "abc12345";

    /** Texto da app na língua em que está, para os testes passarem em português e em inglês. */
    private static String texto(int id, Object... args) {
        return EcoSpotApp.naLingua(ApplicationProvider.getApplicationContext()).getString(id, args);
    }

    @Before
    public void semSessao() {
        FirebaseAuth.getInstance().signOut();
    }

    /** Cria uma conta pelo ecrã de registo e espera pela app. @return uid */
    private String registar(String nome) throws Exception {
        ActivityScenario.launch(LoginActivity.class);
        onView(withId(R.id.btnAlternar)).perform(scrollTo(), click());
        onView(withId(R.id.nome)).perform(replaceText(nome));
        onView(withId(R.id.email)).perform(replaceText("t" + System.nanoTime() + "@exemplo.pt"));
        onView(withId(R.id.password)).perform(replaceText(PP));
        closeSoftKeyboard();
        onView(withId(R.id.btnPrincipal)).perform(scrollTo(), click());
        Esperar.ate(withId(R.id.navegacao), 20_000);
        String uid = FirebaseAuth.getInstance().getUid();
        assertNotNull(uid);
        // O perfil é criado no arranque (com o nome do registo).
        long fim = System.currentTimeMillis() + 15_000;
        while (Emulador.documento("users/" + uid) == null && System.currentTimeMillis() < fim) {
            Thread.sleep(300);
        }
        assertEquals(nome, Emulador.texto("users/" + uid, "nome"));
        return uid;
    }

    private static void confirmarEmail(String uid) throws Exception {
        Emulador.confirmarEmail(uid);
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        Tasks.await(u.reload(), 10, TimeUnit.SECONDS);
        Tasks.await(u.getIdToken(true), 10, TimeUnit.SECONDS);
    }

    /** Escreve no campo de texto do diálogo aberto e carrega no botão. */
    private static void escreverNoDialogo(String texto, int botao) {
        onView(isAssignableFrom(EditText.class)).inRoot(isDialog()).perform(replaceText(texto));
        onView(withText(botao)).inRoot(isDialog()).perform(click());
    }

    @Test
    public void registoNomeFreguesiaExportarEApagar() throws Exception {
        String uid = registar("Ana Teste");

        // Email por confirmar: o Perfil avisa.
        onView(withId(R.id.nav_perfil)).perform(click());
        Esperar.ate(withId(R.id.avisoEmail), 5_000);
        confirmarEmail(uid);

        // Definições → nome.
        onView(withId(R.id.btnDefinicoes)).perform(click());
        onView(withId(R.id.linhaNome)).perform(click());
        escreverNoDialogo("ana123", R.string.guardar);
        onView(withText(R.string.nome_caracteres)).inRoot(isDialog()).check(matches(isDisplayed()));
        escreverNoDialogo("Câmara Covilhã", R.string.guardar);
        onView(withText(R.string.nome_reservado)).inRoot(isDialog()).check(matches(isDisplayed()));
        escreverNoDialogo("Ana Silva", R.string.guardar);
        Esperar.ate(allOf(withId(R.id.nomeAtual), withText("Ana Silva")), 10_000);
        assertEquals("Ana Silva", Emulador.texto("users/" + uid, "nome"));
        assertEquals("Ana Silva", Emulador.texto("ranking/" + uid, "nome"));

        // Segunda mudança logo a seguir: a app avisa do prazo de 30 dias.
        onView(withId(R.id.linhaNome)).perform(click());
        escreverNoDialogo("Ana Costa", R.string.guardar);
        onView(withText(containsString(texto(R.string.nome_espera, "").split("\\.")[0]))).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withText(R.string.cancelar)).inRoot(isDialog()).perform(click());
        assertEquals("Ana Silva", Emulador.texto("users/" + uid, "nome"));

        // Freguesia (perfil e ranking).
        onView(withId(R.id.linhaFreguesia)).perform(click());
        onView(withText("Boidobra")).inRoot(isDialog()).perform(click());
        Esperar.ate(allOf(withId(R.id.freguesiaAtual), withText("Boidobra")), 10_000);
        assertEquals("Boidobra", Emulador.texto("ranking/" + uid, "freguesia"));

        // Exportar os dados (o conteúdo do ficheiro).
        CountDownLatch fim = new CountDownLatch(1);
        AtomicReference<String> json = new AtomicReference<>(), erro = new AtomicReference<>();
        new RgpdRepository().exportarDados((j, e) -> {
            json.set(j);
            erro.set(e);
            fim.countDown();
        });
        assertTrue(fim.await(15, TimeUnit.SECONDS));
        assertNull(erro.get());
        assertTrue(json.get(), json.get().contains("Ana Silva") && json.get().contains("Boidobra"));

        // Apagar a conta: pede a palavra-passe, apaga tudo e volta ao login.
        // Com edge-to-edge, o scrollTo deixa a linha meio escondida pela margem da barra do sistema.
        for (int i = 0; i < 4; i++) onView(withId(R.id.raiz)).perform(swipeUp());
        onView(withId(R.id.linhaApagar)).perform(click());
        escreverNoDialogo(PP, R.string.definicoes_apagar_confirmar);
        Esperar.ate(withId(R.id.btnConvidado), 20_000);
        assertNull(FirebaseAuth.getInstance().getCurrentUser());
        assertNull(Emulador.documento("users/" + uid));
        assertNull(Emulador.documento("ranking/" + uid));
    }

    @Test
    public void nomeTiradoDoEmailPassaAMunicipe() throws Exception {
        String uid = registar("Ana Teste");
        // Simula uma conta antiga, com o nome público igual à parte do email antes do @.
        String email = FirebaseAuth.getInstance().getCurrentUser().getEmail();
        Map<String, Object> d = new HashMap<>();
        d.put("nome", email.substring(0, email.indexOf('@')));
        Emulador.escrever("ranking/" + uid, d);
        String caminho = "users/" + uid;
        org.json.JSONObject perfil = Emulador.documento(caminho);
        // Mantém os outros campos do perfil e só troca o nome.
        Map<String, Object> todos = new HashMap<>();
        java.util.Iterator<String> k = perfil.getJSONObject("fields").keys();
        while (k.hasNext()) {
            String c = k.next();
            org.json.JSONObject v = perfil.getJSONObject("fields").getJSONObject(c);
            todos.put(c, v.has("integerValue") ? (Object) Long.parseLong(v.getString("integerValue"))
                    : v.optString("stringValue"));
        }
        todos.put("nome", email.substring(0, email.indexOf('@')));
        Emulador.escrever(caminho, todos);

        // Ao abrir a app outra vez, o nome passa a "Munícipe".
        ActivityScenario.launch(pt.ubi.ecoponto.ui.MainActivity.class);
        long fim = System.currentTimeMillis() + 15_000;
        while (!"Munícipe".equals(Emulador.texto(caminho, "nome")) && System.currentTimeMillis() < fim) {
            Thread.sleep(300);
        }
        assertEquals("Munícipe", Emulador.texto(caminho, "nome"));
    }

    /**
     * Dá pontos ao perfil (e à entrada do ranking) diretamente na base de dados,
     * mantendo os outros campos do perfil.
     */
    private static void pontuar(String uid, long pontos) throws Exception {
        long agora = System.currentTimeMillis();
        org.json.JSONObject perfil = Emulador.documento("users/" + uid);
        Map<String, Object> todos = new HashMap<>();
        java.util.Iterator<String> k = perfil.getJSONObject("fields").keys();
        while (k.hasNext()) {
            String c = k.next();
            org.json.JSONObject v = perfil.getJSONObject("fields").getJSONObject(c);
            todos.put(c, v.has("integerValue") ? (Object) Long.parseLong(v.getString("integerValue"))
                    : v.optString("stringValue"));
        }
        Map<String, Object> publico = new HashMap<>();
        publico.put("nome", todos.get("nome"));
        publico.put("pontos", pontos);
        publico.put("semana", Gamification.semana(agora));
        publico.put("pontosSemana", pontos);
        publico.put("mes", Gamification.mes(agora));
        publico.put("pontosMes", pontos);
        todos.putAll(publico);
        Emulador.escrever("users/" + uid, todos);
        Emulador.escrever("ranking/" + uid, publico);
    }

    /** Entrada no ranking de outra pessoa, com pontos nesta semana. */
    private static void rival(String id, String nome, long pontos) throws Exception {
        long agora = System.currentTimeMillis();
        Map<String, Object> r = new HashMap<>();
        r.put("nome", nome);
        r.put("pontos", pontos);
        r.put("semana", Gamification.semana(agora));
        r.put("pontosSemana", pontos);
        r.put("mes", Gamification.mes(agora));
        r.put("pontosMes", pontos);
        Emulador.escrever("ranking/" + id, r);
    }

    /** Quantas entradas têm mais pontos do que n nesta semana (outros testes também escrevem no ranking). */
    private static int acimaNaSemana(long n) throws Exception {
        long semana = Gamification.semana(System.currentTimeMillis());
        org.json.JSONObject col = new org.json.JSONObject(Emulador.colecao("ranking"));
        org.json.JSONArray docs = col.optJSONArray("documents");
        int acima = 0;
        for (int i = 0; docs != null && i < docs.length(); i++) {
            org.json.JSONObject f = docs.getJSONObject(i).getJSONObject("fields");
            if (!f.has("semana") || !f.has("pontosSemana")) continue;
            long s = Long.parseLong(f.getJSONObject("semana").getString("integerValue"));
            long p = Long.parseLong(f.getJSONObject("pontosSemana").getString("integerValue"));
            if (s == semana && p > n) acima++;
        }
        return acima;
    }

    @Test
    public void rankingMostraAMinhaPosicaoEQuantoFalta() throws Exception {
        String uid = registar("Rita Rank");
        rival("rival_topo", "Zeca Topo", 5_000);
        rival("rival_meio", "Bea Meio", 3_000);
        pontuar(uid, 100);
        int esperada = acimaNaSemana(100) + 1; // contada no servidor, empates partilham o lugar

        onView(withId(R.id.nav_ranking)).perform(click());

        // A lista mostra os rivais e a própria linha, marcada com "(tu)".
        Esperar.ate(withText("Zeca Topo"), 15_000);
        Esperar.ate(withText(texto(R.string.ranking_tu, "Rita Rank")), 15_000);
        // O cartão mostra a posição certa e quanto falta para subir.
        Esperar.ate(allOf(withId(R.id.minhaPosicao), withText(texto(R.string.ranking_posicao, esperada))), 15_000);
        onView(withId(R.id.minhaMeta)).check(matches(isDisplayed())); // "Faltam N pts para chegares ao X.º"
        onView(withId(R.id.minhaInfo)).check(matches(withText(containsString(texto(R.string.ranking_info_pontos, 100, texto(R.string.ranking_periodo_semana))))));

        // No separador "Geral" continua a aparecer na lista.
        onView(withText(R.string.ranking_geral)).perform(click());
        Esperar.ate(withText(texto(R.string.ranking_tu, "Rita Rank")), 15_000);
        onView(withId(R.id.minhaInfo)).check(matches(withText(containsString(texto(R.string.ranking_periodo_geral)))));
    }

    @Test
    public void perfilComMuitosReportesFazScroll() throws Exception {
        String uid = registar("Rui Scroll");
        int n = 15;
        for (int i = 1; i <= n; i++) {
            Map<String, Object> r = new HashMap<>();
            r.put("uid", uid);
            r.put("tipo", String.format(java.util.Locale.ROOT, "Contentor %02d", i));
            r.put("descricao", "Teste de scroll");
            r.put("lat", 40);
            r.put("lng", -7);
            r.put("estado", "Pendente");
            Emulador.escrever("reports/scroll_" + uid + "_" + i, r);
        }

        onView(withId(R.id.nav_perfil)).perform(click());
        Esperar.ate(withText("Contentor 01"), 15_000);

        // A lista tem a altura de todos os reportes (não fica espremida no espaço que sobra).
        long fim = System.currentTimeMillis() + 10_000;
        while (true) {
            try {
                onView(withId(R.id.lista)).check((v, e) -> {
                    androidx.recyclerview.widget.RecyclerView lista = (androidx.recyclerview.widget.RecyclerView) v;
                    assertEquals(n, lista.getAdapter().getItemCount());
                    float minimo = n * 48 * v.getResources().getDisplayMetrics().density;
                    assertTrue("lista com " + v.getHeight() + " px", v.getHeight() >= minimo);
                });
                break;
            } catch (Throwable t) {
                if (System.currentTimeMillis() > fim) throw t;
                Thread.sleep(300);
            }
        }

        // O ecrã faz scroll até ao fim: o botão de terminar sessão aparece inteiro.
        for (int i = 0; i < 6; i++) onView(withId(R.id.scrollPerfil)).perform(swipeUp());
        onView(withId(R.id.btnSair)).check(matches(isCompletelyDisplayed()));
    }

    @Test
    public void emailPorConfirmarNaoReporta() throws Exception {
        registar("Rui Teste");
        onView(withId(R.id.nav_reportar)).perform(click());
        onView(withId(R.id.btnEnviar)).perform(scrollTo(), click());
        onView(withText(R.string.email_titulo)).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withText(R.string.cancelar)).inRoot(isDialog()).perform(click());
    }

    @Test
    public void denunciarNomeEGestorRepoe() throws Exception {
        // Alguém com um nome impróprio no ranking (criado diretamente, sem regras).
        long agora = System.currentTimeMillis();
        Map<String, Object> p = new HashMap<>();
        p.put("nome", "Nome Feio");
        p.put("pontos", 500);
        p.put("semana", Gamification.semana(agora));
        p.put("pontosSemana", 500);
        p.put("mes", Gamification.mes(agora));
        p.put("pontosMes", 500);
        Emulador.escrever("ranking/feio", p);
        Emulador.escrever("users/feio", p);

        String uid = registar("Bea Teste");
        confirmarEmail(uid);

        // Munícipe denuncia.
        onView(withId(R.id.nav_ranking)).perform(click());
        Esperar.ate(withText(containsString("Nome Feio")), 15_000);
        onView(withText(containsString("Nome Feio"))).perform(click());
        onView(withText(R.string.ranking_denunciar)).inRoot(isDialog()).perform(click());
        long fim = System.currentTimeMillis() + 10_000;
        while (!Emulador.colecao("reports").contains("conta: feio") && System.currentTimeMillis() < fim) {
            Thread.sleep(300);
        }
        assertTrue(Emulador.colecao("reports").contains("conta: feio"));

        // A mesma conta passa a gestor e repõe o nome.
        Map<String, Object> g = new HashMap<>();
        g.put("nome", "Câmara");
        Emulador.escrever("gestores/" + uid, g);
        onView(withId(R.id.nav_mapa)).perform(click());
        onView(withId(R.id.nav_ranking)).perform(click()); // novo ViewModel: lê "gestor"
        Thread.sleep(2_000);
        Esperar.ate(withText(containsString("Nome Feio")), 15_000);
        onView(withText(containsString("Nome Feio"))).perform(click());
        onView(withText(R.string.gestao_repor)).inRoot(isDialog()).perform(click());
        fim = System.currentTimeMillis() + 10_000;
        while (!"Munícipe".equals(Emulador.texto("ranking/feio", "nome")) && System.currentTimeMillis() < fim) {
            Thread.sleep(300);
        }
        assertEquals("Munícipe", Emulador.texto("ranking/feio", "nome"));
        assertEquals("Munícipe", Emulador.texto("users/feio", "nome"));
    }
}
