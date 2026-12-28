package dev.audioboost.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

public class BoostService extends Service {
    static final String APPLY = "apply", UP = "up", DOWN = "down", STOP = "stop";
    private static final String CHANNEL = "boost";

    // Stato letto dall'activity: tutto gira sul main thread dello stesso processo.
    static boolean running;
    static String error;
    static int sessions;
    static Runnable listener;

    private BoostEngine engine;
    private int engineMode = -1;
    private BroadcastReceiver receiver;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("boost", MODE_PRIVATE); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Boost attivo", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (engine == null) return;
                int id = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
                if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) engine.openSession(id);
                else engine.closeSession(id);
                sessions = engine.sessionCount();
                changed();
            }
        };
        IntentFilter f = new IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        f.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null || intent.getAction() == null ? APPLY : intent.getAction();
        SharedPreferences p = prefs(this);
        int db = p.getInt("db", 6);
        if (action.equals(UP)) db += 2;
        if (action.equals(DOWN)) db -= 2;
        db = Math.max(0, Math.min(BoostEngine.MAX_DB, db));
        p.edit().putInt("db", db).apply();

        try {
            Notification n = notification(db);
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(1, n);
        } catch (RuntimeException e) {
            Log.w("AudioBoost", e);
            error = "Android ha bloccato l'avvio in background: riapri l'app e riattiva.";
            stopSelf();
            return START_NOT_STICKY;
        }
        if (action.equals(STOP)) {
            error = null;
            stopSelf();
            return START_NOT_STICKY;
        }
        int mode = p.getInt("mode", BoostEngine.LOUDNESS);
        try {
            if (engine == null || mode != engineMode) {
                if (engine != null) engine.release();
                engine = null;
                sessions = 0;
                engine = new BoostEngine(mode, db);
                engineMode = mode;
            } else {
                engine.setGain(db);
            }
            running = true;
            error = null;
        } catch (RuntimeException e) {
            Log.w("AudioBoost", e);
            error = "Questo metodo non funziona sul tuo telefono: provane un altro.";
            stopSelf();
            return START_NOT_STICKY;
        }
        changed();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        unregisterReceiver(receiver);
        if (engine != null) engine.release();
        engine = null;
        running = false;
        sessions = 0;
        changed();
    }

    private static void changed() { if (listener != null) listener.run(); }

    private Notification.Action action(String name, String label) {
        PendingIntent pi = PendingIntent.getService(this, 0,
                new Intent(this, BoostService.class).setAction(name), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_stat), label, pi).build();
    }

    private Notification notification(int db) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Boost attivo: +" + db + " dB")
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(action(DOWN, "−2 dB")).addAction(action(UP, "+2 dB")).addAction(action(STOP, "Spegni"))
                .build();
    }
}
