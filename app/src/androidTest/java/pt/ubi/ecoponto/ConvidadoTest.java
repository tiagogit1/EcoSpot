package pt.ubi.ecoponto;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import static org.hamcrest.Matchers.allOf;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import pt.ubi.ecoponto.ui.LoginActivity;

/**
 * Modo convidado (precisa de rede e do fornecedor "Anónimo" ativo no Firebase):
 * vê o ranking e a triagem, mas Reportar e Perfil pedem conta.
 */
@RunWith(AndroidJUnit4.class)
public class ConvidadoTest {

    /**
     * O mapa pede a localização ao abrir: sem isto, o diálogo do sistema fica por
     * cima do ecrã principal e nenhum teste consegue tocar na app.
     */
    @org.junit.Rule
    public final androidx.test.rule.GrantPermissionRule localizacao =
            androidx.test.rule.GrantPermissionRule.grant(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION);


    @Before
    public void entrarComoConvidado() {
        FirebaseAuth.getInstance().signOut();
        ActivityScenario.launch(LoginActivity.class);
        onView(withId(R.id.btnConvidado)).perform(scrollTo(), click());
        Esperar.ate(withId(R.id.navegacao), 20_000);
    }

    @After
    public void sair() {
        // Apaga a conta anónima criada pelo teste.
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null && u.isAnonymous()) u.delete();
        FirebaseAuth.getInstance().signOut();
    }

    @Test
    public void reportarPedeConta() {
        onView(withId(R.id.nav_reportar)).perform(click());
        onView(withText(R.string.convidado_reportar_titulo)).check(matches(isDisplayed()));
        onView(withId(R.id.btnCriarConta)).check(matches(isDisplayed()));
    }

    @Test
    public void perfilMostraModoConvidado() {
        onView(withId(R.id.nav_perfil)).perform(click());
        onView(withText(R.string.convidado_perfil_titulo)).check(matches(isDisplayed()));
    }

    @Test
    public void rankingDizQueNaoAparece() {
        onView(withId(R.id.nav_ranking)).perform(click());
        onView(withText(R.string.convidado_ranking_titulo)).check(matches(isDisplayed()));
    }

    @Test
    public void triagemFuncionaSemConta() {
        onView(withId(R.id.nav_triagem)).perform(click());
        onView(allOf(withText("Lata de Coca-Cola"), isDisplayed())).perform(click());
        // Resposta do Open Food Facts: aparece o cartão com o contentor.
        Esperar.ate(withId(R.id.contentor), 30_000);
    }
}
