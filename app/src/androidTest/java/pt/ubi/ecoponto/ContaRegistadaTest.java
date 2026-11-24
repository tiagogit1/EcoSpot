package pt.ubi.ecoponto;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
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

import pt.ubi.ecoponto.data.repo.UserRepository;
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
        onView(withText(containsString("Já mudaste o nome"))).inRoot(isDialog()).check(matches(isDisplayed()));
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
        new UserRepository().exportarDados((j, e) -> {
            json.set(j);
            erro.set(e);
            fim.countDown();
        });
        assertTrue(fim.await(15, TimeUnit.SECONDS));
        assertNull(erro.get());
        assertTrue(json.get(), json.get().contains("Ana Silva") && json.get().contains("Boidobra"));

        // Apagar a conta: pede a palavra-passe, apaga tudo e volta ao login.
        onView(withId(R.id.linhaApagar)).perform(scrollTo(), click());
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
