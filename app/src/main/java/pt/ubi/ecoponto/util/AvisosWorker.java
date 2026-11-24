package pt.ubi.ecoponto.util;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.concurrent.TimeUnit;

import pt.ubi.ecoponto.R;
import pt.ubi.ecoponto.ui.MainActivity;

/**
 * Verifica de 15 em 15 minutos (com rede) se a Câmara mudou o estado de algum
 * reporte ou pedido de recolha do utilizador e mostra uma notificação.
 *
 * O projeto está no plano gratuito do Firebase, sem Cloud Functions nem envio de
 * notificações pelo servidor; por isso é a app que vai ver, com o WorkManager
 * (que respeita a bateria e continua a funcionar com a app fechada).
 */
public class AvisosWorker extends Worker {

    public static final String CANAL = "respostas";
    private static final String NOME = "avisos-camara";
    private static final String PREFS = "avisos";

    public AvisosWorker(@NonNull Context c, @NonNull WorkerParameters p) {
        super(c, p);
    }

    /** Agenda a verificação periódica (não duplica se já estiver agendada). */
    public static void agendar(Context c) {
        PeriodicWorkRequest pedido = new PeriodicWorkRequest.Builder(
                AvisosWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(
                NOME, ExistingPeriodicWorkPolicy.KEEP, pedido);
    }

    /** Ao terminar a sessão: deixa de verificar e esquece os estados guardados. */
    public static void cancelar(Context c) {
        WorkManager.getInstance(c).cancelUniqueWork(NOME);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
    }

    public static void criarCanal(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationChannel canal = new NotificationChannel(CANAL,
                c.getString(R.string.notif_canal), NotificationManager.IMPORTANCE_DEFAULT);
        canal.setDescription(c.getString(R.string.notif_canal_info));
        c.getSystemService(NotificationManager.class).createNotificationChannel(canal);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context c = getApplicationContext();
        if (FirebaseApp.getApps(c).isEmpty()) return Result.success();
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null || u.isAnonymous()) return Result.success();
        try {
            SharedPreferences prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            verificar(c, prefs, ed, "reports", true, u.getUid());
            verificar(c, prefs, ed, "recolhas", false, u.getUid());
            ed.apply();
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }

    /**
     * Só lê os pedidos que a Câmara alterou desde a última verificação: o gestor
     * escreve sempre "atualizadoEm" (data do servidor) quando muda o estado, por isso
     * cada verificação custa tantas leituras quantos os pedidos alterados (quase
     * sempre zero), em vez de todo o histórico. Guarda a data mais recente vista,
     * que é do servidor: um relógio errado no telemóvel não faz perder avisos.
     */
    private static void verificar(Context c, SharedPreferences prefs, SharedPreferences.Editor ed,
                                  String colecao, boolean reporte, String uid) throws Exception {
        String chaveDesde = "desde/" + colecao;
        boolean primeira = !prefs.contains(chaveDesde + "/s");
        Timestamp desde = new Timestamp(prefs.getLong(chaveDesde + "/s", 0),
                prefs.getInt(chaveDesde + "/n", 0));

        Query q = FirebaseFirestore.getInstance().collection(colecao).whereEqualTo("uid", uid);
        // Na primeira vez lê tudo, só para guardar o estado atual (sem avisar).
        if (!primeira) q = q.whereGreaterThan("atualizadoEm", desde);
        QuerySnapshot r = Tasks.await(q.get(), 30, TimeUnit.SECONDS);

        Timestamp maisRecente = desde;
        for (DocumentSnapshot d : r.getDocuments()) {
            String estado = d.getString("estado");
            Timestamp t = d.getTimestamp("atualizadoEm");
            if (t != null && t.compareTo(maisRecente) > 0) maisRecente = t;
            if (estado == null) continue;
            String chave = (reporte ? "r/" : "c/") + d.getId();
            String antes = prefs.getString(chave, null);
            if (!primeira && !estado.equals(antes)) {
                String tipo = d.getString("tipo") == null ? "" : d.getString("tipo");
                notificar(c, d.getId().hashCode(),
                        c.getString(reporte ? R.string.notif_titulo_reporte : R.string.notif_titulo_recolha, estado),
                        c.getString(R.string.notif_texto, tipo, estado));
            }
            ed.putString(chave, estado);
        }
        ed.putLong(chaveDesde + "/s", maisRecente.getSeconds());
        ed.putInt(chaveDesde + "/n", maisRecente.getNanoseconds());
    }

    private static void notificar(Context c, int id, String titulo, String texto) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        PendingIntent abrir = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationManagerCompat.from(c).notify(id, new NotificationCompat.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_folha)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(texto))
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build());
    }
}
