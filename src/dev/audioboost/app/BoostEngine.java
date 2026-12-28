package dev.audioboost.app;

import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Build;
import android.util.Log;
import java.util.HashMap;
import java.util.Map;

/** Applica il guadagno. Le modalita' 0 e 1 agiscono sul mix globale (sessione 0), la 2 sulle singole app. */
final class BoostEngine {
    static final int LOUDNESS = 0, DYNAMICS = 1, PER_APP = 2;
    static final int MAX_DB = 20;

    private final int mode;
    private int db;
    private LoudnessEnhancer global;
    private DynamicsProcessing dynamics;
    private final Map<Integer, LoudnessEnhancer> sessions = new HashMap<>();

    /** Lancia RuntimeException se il telefono non supporta il metodo. */
    BoostEngine(int mode, int db) {
        this.mode = mode;
        this.db = db;
        try {
            if (mode == LOUDNESS) {
                global = create(0);
            } else if (mode == DYNAMICS) {
                if (Build.VERSION.SDK_INT < 28) throw new UnsupportedOperationException("Android 9+");
                createDynamics();
            }
        } catch (RuntimeException | Error e) {
            release();
            throw new IllegalStateException(e);
        }
    }

    private LoudnessEnhancer create(int session) {
        LoudnessEnhancer e = new LoudnessEnhancer(session);
        try {
            e.setTargetGain(db * 100); // millibel
            if (e.setEnabled(true) != 0) throw new IllegalStateException("effetto non attivabile");
            return e;
        } catch (RuntimeException x) {
            e.release();
            throw x;
        }
    }

    private void createDynamics() {
        DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0, false, 0, false, 0, true)
                .setInputGainAllChannelsTo(db)
                .setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(
                        true, true, 0, 1f, 60f, 10f, -1f, 0f))
                .build();
        dynamics = new DynamicsProcessing(1000, 0, cfg);
        if (dynamics.setEnabled(true) != 0) throw new IllegalStateException("effetto non attivabile");
    }

    void setGain(int value) {
        db = value;
        if (global != null) global.setTargetGain(db * 100);
        if (dynamics != null) dynamics.setInputGainAllChannelsTo(db);
        for (LoudnessEnhancer e : sessions.values()) {
            try { e.setTargetGain(db * 100); } catch (RuntimeException x) { Log.w("AudioBoost", x); }
        }
    }

    void openSession(int id) {
        if (mode != PER_APP || id <= 0 || sessions.containsKey(id)) return;
        try { sessions.put(id, create(id)); } catch (RuntimeException x) { Log.w("AudioBoost", x); }
    }

    void closeSession(int id) {
        LoudnessEnhancer e = sessions.remove(id);
        if (e != null) e.release();
    }

    int sessionCount() { return sessions.size(); }

    void release() {
        if (global != null) { global.release(); global = null; }
        if (dynamics != null) { dynamics.release(); dynamics = null; }
        for (LoudnessEnhancer e : sessions.values()) e.release();
        sessions.clear();
    }
}
