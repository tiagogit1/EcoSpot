package pt.ubi.ecoponto;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;

import android.view.View;

import org.hamcrest.Matcher;

/** Espera (até ao tempo dado) que uma vista apareça: o login e a rede são assíncronos. */
final class Esperar {
    private Esperar() {
    }

    static void ate(Matcher<View> vista, long ms) {
        long fim = System.currentTimeMillis() + ms;
        while (true) {
            try {
                onView(vista).check(matches(isDisplayed()));
                return;
            } catch (Throwable t) {
                if (System.currentTimeMillis() > fim) throw t;
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }
}
