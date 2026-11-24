package pt.ubi.ecoponto;

import android.os.Bundle;

import androidx.test.runner.AndroidJUnitRunner;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Os testes de interface nunca tocam no Firebase verdadeiro: antes de qualquer teste,
 * a autenticação e o Firestore passam a apontar para os emuladores do Firebase no
 * computador (10.0.2.2 é o computador visto do emulador Android).
 *
 * Correr (na pasta do projeto, com um emulador Android ligado):
 *   npx firebase-tools emulators:exec --only auth,firestore --project ecoponto-pdm \
 *       "./gradlew connectedDebugAndroidTest"
 */
public class RunnerEmulador extends AndroidJUnitRunner {

    static final String HOST = "10.0.2.2";
    static final int PORTA_AUTH = 9099;
    static final int PORTA_FIRESTORE = 8080;

    @Override
    public void onCreate(Bundle argumentos) {
        super.onCreate(argumentos);
        if (FirebaseApp.getApps(getTargetContext()).isEmpty()) {
            FirebaseApp.initializeApp(getTargetContext());
        }
        FirebaseAuth.getInstance().useEmulator(HOST, PORTA_AUTH);
        FirebaseFirestore.getInstance().useEmulator(HOST, PORTA_FIRESTORE);
    }
}
