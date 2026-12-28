package dev.audioboost.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    private static final int ACCENT = 0xFFFFB020, TEXT = 0xFFF2F3F5, MUTED = 0xFFA4A9B4, CARD = 0xFF20242C, RED = 0xFFFF7A66;
    private static final String[] MODES = {
        "Standard: tutto l'audio", "Alternativo: tutto l'audio, con limitatore", "Per app: solo le app compatibili (es. lettori musicali)"
    };

    private SharedPreferences prefs;
    private AudioManager audio;
    private TextView value, status, warning, volumeLabel;
    private SeekBar gain, volume;
    private Button power;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = BoostService.prefs(this);
        audio = getSystemService(AudioManager.class);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        LinearLayout root = column();
        root.setPadding(dp(20), dp(20), dp(20), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((v, in) -> {
                Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(scroll);

        root.addView(text("Audio Boost", 24, TEXT, true));

        LinearLayout main = card(root);
        value = text("", 56, ACCENT, true);
        value.setGravity(Gravity.CENTER);
        main.addView(value);
        status = text("", 15, MUTED, false);
        status.setGravity(Gravity.CENTER);
        main.addView(status);
        gain = seek(BoostEngine.MAX_DB, this::setDb);
        gain.setContentDescription("Amplificazione in decibel");
        main.addView(gain, margins(16));

        LinearLayout chips = new LinearLayout(this);
        for (int db : new int[] {0, 5, 10, 15, 20}) {
            Button c = button("+" + db, 0xFF2D323D, TEXT);
            c.setMinWidth(0); c.setMinimumWidth(0); c.setPadding(0, 0, 0, 0);
            c.setOnClickListener(v -> { gain.setProgress(db); setDb(db); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            lp.setMargins(dp(3), 0, dp(3), 0);
            chips.addView(c, lp);
        }
        main.addView(chips, margins(12));
        power = button("", ACCENT, 0xFF14161B);
        power.setTextSize(17);
        power.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(56));
        pl.topMargin = dp(16);
        main.addView(power, pl);
        warning = text("Oltre +10 dB il suono può distorcere e, a lungo, danneggiare udito e altoparlante. Con le cuffie parti da valori bassi.", 14, RED, false);
        main.addView(warning, margins(14));

        LinearLayout vol = card(root);
        volumeLabel = text("", 16, TEXT, true);
        vol.addView(volumeLabel);
        volume = seek(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), v -> {
            try { audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0); } catch (SecurityException ignored) { }
            refresh();
        });
        volume.setContentDescription("Volume multimediale");
        vol.addView(volume, margins(10));

        LinearLayout method = card(root);
        method.addView(text("Metodo", 16, TEXT, true));
        method.addView(text("Se non senti differenza, prova un altro metodo.", 14, MUTED, false), margins(4));
        RadioGroup group = new RadioGroup(this);
        for (int i = 0; i < MODES.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(i + 1);
            r.setText(MODES[i]);
            r.setTextColor(TEXT);
            r.setTextSize(15);
            r.setMinHeight(dp(48));
            r.setEnabled(i != BoostEngine.DYNAMICS || Build.VERSION.SDK_INT >= 28);
            group.addView(r, new RadioGroup.LayoutParams(-1, -2));
        }
        group.check(prefs.getInt("mode", 0) + 1);
        group.setOnCheckedChangeListener((g, id) -> {
            prefs.edit().putInt("mode", id - 1).apply();
            if (BoostService.running) send(BoostService.APPLY); else { BoostService.error = null; refresh(); }
        });
        method.addView(group, margins(8));
    }

    @Override protected void onResume() {
        super.onResume();
        BoostService.listener = this::refresh;
        refresh();
    }

    @Override protected void onPause() {
        BoostService.listener = null;
        super.onPause();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) refresh(); // il pannello del volume di sistema toglie e ridà il focus
    }

    private void setDb(int db) {
        prefs.edit().putInt("db", db).apply();
        if (BoostService.running) send(BoostService.APPLY); else refresh();
    }

    private void toggle() {
        if (BoostService.running) { send(BoostService.STOP); return; }
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        send(BoostService.APPLY);
    }

    private void send(String action) {
        startForegroundService(new Intent(this, BoostService.class).setAction(action));
    }

    private void refresh() {
        int db = prefs.getInt("db", 6);
        boolean on = BoostService.running;
        value.setText("+" + db + " dB");
        value.setTextColor(on ? ACCENT : MUTED);
        gain.setProgress(db);
        warning.setVisibility(db > 10 ? View.VISIBLE : View.GONE);
        power.setText(on ? "Spegni" : "Attiva boost");
        boolean perApp = prefs.getInt("mode", 0) == BoostEngine.PER_APP;
        if (BoostService.error != null) status.setText(BoostService.error);
        else if (!on) status.setText("Spento");
        else if (!perApp) status.setText("Attivo");
        else if (BoostService.sessions == 0) status.setText("In attesa: ferma e riavvia la riproduzione nell'app");
        else status.setText("Attivo su " + BoostService.sessions + (BoostService.sessions == 1 ? " app" : " flussi"));
        status.setTextColor(BoostService.error != null ? RED : MUTED);
        int v = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        volume.setProgress(v);
        volumeLabel.setText("Volume multimediale: " + v + "/" + volume.getMax());
    }

    // --- costruzione della vista ---
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout card(LinearLayout root) {
        LinearLayout l = column();
        l.setBackground(round(CARD, 18));
        l.setPadding(dp(18), dp(18), dp(18), dp(18));
        root.addView(l, margins(16));
        return l;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private LinearLayout.LayoutParams margins(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top);
        return lp;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s, int bg, int fg) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), round(bg, 12), null));
        b.setStateListAnimator(null);
        return b;
    }

    private SeekBar seek(int max, IntConsumer onUser) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setMinimumHeight(dp(48));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) { if (user) onUser.accept(p); }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        return s;
    }
}
