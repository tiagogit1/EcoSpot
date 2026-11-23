package pt.ubi.ecoponto;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.firebase.auth.FirebaseAuth;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import pt.ubi.ecoponto.ui.LoginActivity;

/** Ecrã de entrada: validação dos campos antes de falar com o servidor. */
@RunWith(AndroidJUnit4.class)
public class LoginTest {

    private ActivityScenario<LoginActivity> ecra;

    @Before
    public void abrir() {
        FirebaseAuth.getInstance().signOut(); // o login salta para a app se houver sessão
        ecra = ActivityScenario.launch(LoginActivity.class);
    }

    @After
    public void fechar() {
        ecra.close();
    }

    @Test
    public void mostraConvidadoEPrivacidade() {
        onView(withId(R.id.btnConvidado)).perform(scrollTo()).check(matches(isDisplayed()));
        onView(withId(R.id.btnPrivacidade)).perform(scrollTo()).check(matches(isDisplayed()));
    }

    @Test
    public void emailInvalidoMostraErro() {
        onView(withId(R.id.email)).perform(replaceText("isto-nao-e-email"));
        onView(withId(R.id.password)).perform(replaceText("12345678"));
        closeSoftKeyboard();
        onView(withId(R.id.btnPrincipal)).perform(scrollTo(), click());
        onView(withId(R.id.campoEmail)).check(matches(hasDescendant(withText(R.string.login_erro_email))));
    }

    @Test
    public void registoRecusaNomeComNumeros() {
        onView(withId(R.id.btnAlternar)).perform(scrollTo(), click());
        onView(withId(R.id.campoNome)).check(matches(isDisplayed()));
        onView(withId(R.id.nome)).perform(replaceText("ana123"));
        onView(withId(R.id.email)).perform(replaceText("teste@exemplo.pt"));
        onView(withId(R.id.password)).perform(replaceText("12345678"));
        closeSoftKeyboard();
        onView(withId(R.id.btnPrincipal)).perform(scrollTo(), click());
        onView(withId(R.id.campoNome)).check(matches(hasDescendant(withText(R.string.nome_caracteres))));
    }

    @Test
    public void registoRecusaNomeQueImitaACamara() {
        onView(withId(R.id.btnAlternar)).perform(scrollTo(), click());
        onView(withId(R.id.nome)).perform(replaceText("Câmara Covilhã"));
        onView(withId(R.id.email)).perform(replaceText("teste@exemplo.pt"));
        onView(withId(R.id.password)).perform(replaceText("12345678"));
        closeSoftKeyboard();
        onView(withId(R.id.btnPrincipal)).perform(scrollTo(), click());
        onView(withId(R.id.campoNome)).check(matches(hasDescendant(withText(R.string.nome_reservado))));
    }
}
