package es.emilio.cubotimer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.SecureRandom;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends Activity implements StackmatPad.Listener {

    private enum St { IDLE, INSPECT, HOLD, READY, RUNNING, STOPPED }

    private static final int C_BG = 0xFF101418;
    private static final int C_TEXT = 0xFFE8EAED;
    private static final int C_DIM = 0xFF8A9199;
    private static final int C_RED = 0xFFFF5252;
    private static final int C_GREEN = 0xFF4CD964;
    private static final int C_ORANGE = 0xFFFFB300;
    private static final int C_CHIP = 0xFF1E242B;
    private static final long HOLD_MS = 300;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new SecureRandom();

    private Store store;
    private String puzzle;
    private List<Solve> solves;
    private String scramble = "";

    private boolean optInspection, optTwoHands, optFocus, optSound;

    private St st = St.IDLE;
    private boolean inspecting, pendingInspect, beep8, beep12;
    private long inspectStart, startTime;
    private int inspectPenalty;

    private LinearLayout topBar, bottomBar;
    private TextView puzzleBtn, scrambleTv, timerTv, hintTv, statsTv;
    private TextView plus2Btn, dnfBtn, delBtn;
    private StackmatPad pad;
    private ToneGenerator tone;

    private final Runnable readyR = () -> {
        if (st == St.HOLD) {
            setState(St.READY);
            vibrate(15);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateLiveDisplay();
            if (st == St.RUNNING || inspecting) h.postDelayed(this, 25);
        }
    };

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store = new Store(this);
        optInspection = store.flag("inspection", false);
        optTwoHands = store.flag("twoHands", true);
        optFocus = store.flag("focus", true);
        optSound = store.flag("sound", true);
        puzzle = store.str("puzzle", "3x3");
        solves = store.load(puzzle);
        try {
            tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
        } catch (RuntimeException ignored) {
            tone = null;
        }
        buildUi();
        newScramble();
        showLastOrZero();
        updateStats();
        setState(St.IDLE);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (st != St.IDLE && st != St.STOPPED) cancelAttempt();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        h.removeCallbacksAndMessages(null);
        if (tone != null) tone.release();
    }

    // ------------------------------------------------------------------ interfaz

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView chip(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(C_TEXT);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(44));
        t.setPadding(dp(14), dp(9), dp(14), dp(9));
        GradientDrawable g = new GradientDrawable();
        g.setColor(C_CHIP);
        g.setCornerRadius(dp(20));
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null));
        t.setClickable(true);
        return t;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        // Barra superior
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(8), dp(12), dp(4));
        puzzleBtn = chip(puzzle + "  ▾");
        puzzleBtn.setTypeface(Typeface.DEFAULT_BOLD);
        puzzleBtn.setOnClickListener(v -> { if (st == St.IDLE) choosePuzzle(); });
        topBar.addView(puzzleBtn);
        View spacer = new View(this);
        topBar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView reBtn = chip("↻");
        reBtn.setOnClickListener(v -> { if (st == St.IDLE) newScramble(); });
        TextView listBtn = chip("☰");
        listBtn.setOnClickListener(v -> { if (st == St.IDLE) showTimes(); });
        TextView setBtn = chip("⚙");
        setBtn.setOnClickListener(v -> { if (st == St.IDLE) showSettings(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(dp(8));
        topBar.addView(reBtn, lp);
        topBar.addView(listBtn, new LinearLayout.LayoutParams(lp));
        topBar.addView(setBtn, new LinearLayout.LayoutParams(lp));
        root.addView(topBar);

        // Zona central: pads + textos superpuestos (no clicables, el toque llega al pad)
        FrameLayout frame = new FrameLayout(this);
        pad = new StackmatPad(this);
        pad.setTwoHands(optTwoHands);
        pad.setListener(this);
        frame.addView(pad, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER_HORIZONTAL);
        overlay.setPadding(dp(24), dp(22), dp(24), dp(40));

        scrambleTv = new TextView(this);
        scrambleTv.setTextColor(C_TEXT);
        scrambleTv.setGravity(Gravity.CENTER);
        scrambleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        scrambleTv.setLineSpacing(dp(3), 1f);
        overlay.addView(scrambleTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        overlay.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        timerTv = new TextView(this);
        timerTv.setTextSize(88);
        timerTv.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        timerTv.setFontFeatureSettings("tnum");
        timerTv.setTextColor(C_TEXT);
        timerTv.setGravity(Gravity.CENTER);
        timerTv.setSingleLine(true);
        overlay.addView(timerTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        hintTv = new TextView(this);
        hintTv.setTextSize(14);
        hintTv.setTextColor(C_DIM);
        hintTv.setGravity(Gravity.CENTER);
        overlay.addView(hintTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        overlay.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        statsTv = new TextView(this);
        statsTv.setTextSize(14);
        statsTv.setTextColor(C_DIM);
        statsTv.setTypeface(Typeface.MONOSPACE);
        statsTv.setGravity(Gravity.CENTER);
        statsTv.setLineSpacing(dp(2), 1f);
        overlay.addView(statsTv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        frame.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Barra inferior: acciones sobre el último tiempo
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(dp(12), dp(4), dp(12), dp(10));
        plus2Btn = chip("+2");
        dnfBtn = chip("DNF");
        delBtn = chip("Borrar");
        plus2Btn.setOnClickListener(v -> togglePenalty(Solve.PLUS2));
        dnfBtn.setOnClickListener(v -> togglePenalty(Solve.DNF));
        delBtn.setOnClickListener(v -> confirmDeleteLast());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bp.setMargins(dp(4), 0, dp(4), 0);
        bottomBar.addView(plus2Btn, bp);
        bottomBar.addView(dnfBtn, new LinearLayout.LayoutParams(bp));
        bottomBar.addView(delBtn, new LinearLayout.LayoutParams(bp));
        root.addView(bottomBar);

        // Respetar barras del sistema (edge-to-edge obligatorio en Android 15+)
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });

        setContentView(root);
    }

    // ------------------------------------------------------------------ máquina de estados

    @Override
    public void onPads(boolean left, boolean right, boolean down, long t) {
        boolean armed = optTwoHands ? (left && right) : (left || right);
        boolean any = left || right;
        switch (st) {
            case IDLE:
                if (optInspection) {
                    if (down) pendingInspect = true;
                    else if (!any && pendingInspect) {
                        pendingInspect = false;
                        startInspection();
                    }
                } else if (armed) {
                    toHold();
                }
                break;
            case INSPECT:
                if (armed) toHold();
                break;
            case HOLD:
                if (!armed) {
                    h.removeCallbacks(readyR);
                    setState(inspecting ? St.INSPECT : St.IDLE);
                }
                break;
            case READY:
                if (!armed) startSolve(t);
                break;
            default:
                break;
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (st == St.RUNNING) {
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
                if (!optTwoHands || bothHalvesTouched(e)) stopSolve(e.getEventTime());
            }
            return true;
        }
        if (st == St.STOPPED) {
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) setState(St.IDLE);
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    /** Modo stackmat: hay al menos un dedo en cada mitad de la pantalla. */
    private boolean bothHalvesTouched(MotionEvent e) {
        float half = getWindow().getDecorView().getWidth() / 2f;
        boolean l = false, r = false;
        for (int i = 0; i < e.getPointerCount(); i++) {
            if (e.getX(i) < half) l = true; else r = true;
        }
        return l && r;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (st == St.RUNNING) {
            stopSolve(event.getEventTime());
            return true;
        }
        if (st == St.STOPPED) return true;
        if (keyCode == KeyEvent.KEYCODE_BACK && (st == St.INSPECT || st == St.HOLD || st == St.READY)) {
            cancelAttempt();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (st == St.STOPPED) {
            setState(St.IDLE);
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private void toHold() {
        setState(St.HOLD);
        h.removeCallbacks(readyR);
        h.postDelayed(readyR, HOLD_MS);
    }

    private void startInspection() {
        inspecting = true;
        beep8 = beep12 = false;
        inspectStart = SystemClock.uptimeMillis();
        setState(St.INSPECT);
        h.removeCallbacks(tick);
        h.post(tick);
    }

    private void startSolve(long t) {
        if (inspecting) {
            long el = t - inspectStart;
            inspectPenalty = el > 17000 ? Solve.DNF : el > 15000 ? Solve.PLUS2 : Solve.OK;
            inspecting = false;
        } else {
            inspectPenalty = Solve.OK;
        }
        startTime = t;
        setState(St.RUNNING);
        h.removeCallbacks(tick);
        h.post(tick);
    }

    private void stopSolve(long t) {
        long ms = Math.max(0, t - startTime);
        h.removeCallbacks(tick);
        Solve s = new Solve(ms, inspectPenalty, System.currentTimeMillis(), scramble);
        solves.add(s);
        store.save(puzzle, solves);
        setState(St.STOPPED);
        timerTv.setText(s.display());
        newScramble();
        updateStats();
    }

    private void cancelAttempt() {
        h.removeCallbacks(readyR);
        h.removeCallbacks(tick);
        inspecting = false;
        pendingInspect = false;
        setState(St.IDLE);
        showLastOrZero();
    }

    private void setState(St s) {
        st = s;
        int color;
        String hint;
        switch (s) {
            case INSPECT:
                color = C_ORANGE;
                hint = optTwoHands ? "Pon las dos manos cuando estés listo" : "Mantén pulsado cuando estés listo";
                break;
            case HOLD:
                color = C_RED;
                hint = "Mantén…";
                if (!inspecting) timerTv.setText(Stats.fmt(0));
                break;
            case READY:
                color = C_GREEN;
                hint = "¡Suelta para empezar!";
                break;
            case RUNNING:
                color = C_TEXT;
                hint = optFocus ? "" : optTwoHands ? "Pon las dos manos para parar" : "Toca para parar";
                break;
            case STOPPED:
                color = C_TEXT;
                hint = "";
                break;
            default:
                color = C_TEXT;
                if (optInspection) hint = "Toca para empezar la inspección (15 s)";
                else if (optTwoHands) hint = "Pon las dos manos, espera al verde y suelta";
                else hint = "Mantén pulsado, espera al verde y suelta";
        }
        timerTv.setTextColor(color);
        hintTv.setText(hint);
        pad.setTint(color == C_TEXT ? 0xFFFFFFFF : color);

        boolean focus = optFocus && s == St.RUNNING;
        int vis = focus ? View.INVISIBLE : View.VISIBLE;
        topBar.setVisibility(vis);
        bottomBar.setVisibility(vis);
        scrambleTv.setVisibility(vis);
        statsTv.setVisibility(vis);
        pad.setHidden(focus);
        updateBottomButtons();
    }

    private void updateLiveDisplay() {
        long now = SystemClock.uptimeMillis();
        if (st == St.RUNNING) {
            timerTv.setText(Stats.fmt(now - startTime));
        } else if (inspecting) {
            long el = now - inspectStart;
            String txt;
            if (el < 15000) txt = String.valueOf((15000 - el + 999) / 1000);
            else if (el < 17000) txt = "+2";
            else txt = "DNF";
            timerTv.setText(txt);
            if (optSound && tone != null) {
                if (!beep8 && el >= 8000) { beep8 = true; tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150); }
                if (!beep12 && el >= 12000) { beep12 = true; tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 250); }
            }
            if (!beep8 && el >= 8000) beep8 = true;
            if (!beep12 && el >= 12000) beep12 = true;
        }
    }

    private void vibrate(long ms) {
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
    }

    // ------------------------------------------------------------------ datos

    private void newScramble() {
        scramble = Scrambler.scramble(puzzle, rnd);
        scrambleTv.setTextSize(Scrambler.textSize(puzzle));
        scrambleTv.setText(scramble);
    }

    private void showLastOrZero() {
        timerTv.setText(solves.isEmpty() ? Stats.fmt(0) : solves.get(solves.size() - 1).display());
    }

    private void updateStats() {
        StringBuilder sb = new StringBuilder();
        int[] ns = {5, 12, 50, 100};
        sb.append(String.format(Locale.US, "%-6s %8s   %8s%n", "", "actual", "mejor"));
        sb.append(String.format(Locale.US, "%-6s %8s   %8s%n", "single",
                solves.isEmpty() ? "–" : solves.get(solves.size() - 1).display(), Stats.fmt(Stats.bestSingle(solves))));
        for (int n : ns) {
            if (n > 12 && solves.size() < n) continue;
            sb.append(String.format(Locale.US, "%-6s %8s   %8s%n", "ao" + n,
                    Stats.fmt(Stats.current(solves, n)), Stats.fmt(Stats.best(solves, n))));
        }
        sb.append(String.format(Locale.US, "%d tiempos · media %s", solves.size(), Stats.fmt(Stats.mean(solves))));
        statsTv.setText(sb.toString());
        updateBottomButtons();
    }

    private void updateBottomButtons() {
        if (plus2Btn == null) return;
        boolean has = !solves.isEmpty();
        Solve last = has ? solves.get(solves.size() - 1) : null;
        plus2Btn.setEnabled(has);
        dnfBtn.setEnabled(has);
        delBtn.setEnabled(has);
        float a = has ? 1f : 0.35f;
        plus2Btn.setAlpha(a);
        dnfBtn.setAlpha(a);
        delBtn.setAlpha(a);
        plus2Btn.setTextColor(last != null && last.penalty == Solve.PLUS2 ? C_ORANGE : C_TEXT);
        dnfBtn.setTextColor(last != null && last.penalty == Solve.DNF ? C_RED : C_TEXT);
    }

    private void togglePenalty(int p) {
        if (st != St.IDLE || solves.isEmpty()) return;
        Solve s = solves.get(solves.size() - 1);
        s.penalty = s.penalty == p ? Solve.OK : p;
        store.save(puzzle, solves);
        showLastOrZero();
        updateStats();
    }

    private void confirmDeleteLast() {
        if (st != St.IDLE || solves.isEmpty()) return;
        Solve s = solves.get(solves.size() - 1);
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar " + s.display() + "?")
                .setPositiveButton("Borrar", (d, w) -> deleteSolve(solves.size() - 1))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void deleteSolve(int idx) {
        if (idx < 0 || idx >= solves.size()) return;
        solves.remove(idx);
        store.save(puzzle, solves);
        showLastOrZero();
        updateStats();
    }

    // ------------------------------------------------------------------ diálogos

    private void choosePuzzle() {
        int cur = 0;
        for (int i = 0; i < Scrambler.PUZZLES.length; i++) if (Scrambler.PUZZLES[i].equals(puzzle)) cur = i;
        new AlertDialog.Builder(this)
                .setTitle("Puzzle / sesión")
                .setSingleChoiceItems(Scrambler.PUZZLES, cur, (d, w) -> {
                    puzzle = Scrambler.PUZZLES[w];
                    store.setStr("puzzle", puzzle);
                    solves = store.load(puzzle);
                    puzzleBtn.setText(puzzle + "  ▾");
                    newScramble();
                    showLastOrZero();
                    updateStats();
                    d.dismiss();
                })
                .show();
    }

    private void showTimes() {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(puzzle + " · " + solves.size() + " tiempos")
                .setPositiveButton("Cerrar", null);
        if (solves.isEmpty()) {
            b.setMessage("Todavía no hay tiempos en esta sesión.");
        } else {
            int n = solves.size();
            String[] items = new String[n];
            for (int i = 0; i < n; i++) {
                Solve s = solves.get(n - 1 - i);
                items[i] = String.format(Locale.US, "#%d    %s", n - i, s.display());
            }
            b.setItems(items, (d, w) -> showSolveOptions(n - 1 - w));
            b.setNeutralButton("Borrar sesión", (d, w) -> confirmClear());
        }
        b.show();
    }

    private void showSolveOptions(int idx) {
        Solve s = solves.get(idx);
        String[] opts = {"Sin penalización", "+2", "DNF", "Ver mezcla", "Borrar"};
        new AlertDialog.Builder(this)
                .setTitle("#" + (idx + 1) + "   " + s.display())
                .setItems(opts, (d, w) -> {
                    switch (w) {
                        case 0: case 1: case 2:
                            s.penalty = w;
                            store.save(puzzle, solves);
                            showLastOrZero();
                            updateStats();
                            break;
                        case 3:
                            showScramble(s);
                            break;
                        default:
                            deleteSolve(idx);
                    }
                })
                .show();
    }

    private void showScramble(Solve s) {
        String when = DateFormat.getMediumDateFormat(this).format(new Date(s.date)) + " "
                + DateFormat.getTimeFormat(this).format(new Date(s.date));
        new AlertDialog.Builder(this)
                .setTitle(s.display() + "  ·  " + when)
                .setMessage(s.scramble)
                .setPositiveButton("Cerrar", null)
                .setNeutralButton("Copiar", (d, w) -> {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("mezcla", s.scramble));
                    Toast.makeText(this, "Mezcla copiada", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar toda la sesión " + puzzle + "?")
                .setMessage("Se eliminarán " + solves.size() + " tiempos. No se puede deshacer.")
                .setPositiveButton("Borrar todo", (d, w) -> {
                    solves.clear();
                    store.save(puzzle, solves);
                    showLastOrZero();
                    updateStats();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showSettings() {
        String[] labels = {
                "Inspección WCA de 15 s",
                "Modo stackmat (dos manos)",
                "Ocultar todo mientras cronometra",
                "Pitidos a los 8 y 12 s"
        };
        boolean[] vals = {optInspection, optTwoHands, optFocus, optSound};
        new AlertDialog.Builder(this)
                .setTitle("Ajustes")
                .setMultiChoiceItems(labels, vals, (d, w, c) -> vals[w] = c)
                .setPositiveButton("Guardar", (d, w) -> {
                    optInspection = vals[0];
                    optTwoHands = vals[1];
                    optFocus = vals[2];
                    optSound = vals[3];
                    store.setFlag("inspection", optInspection);
                    store.setFlag("twoHands", optTwoHands);
                    store.setFlag("focus", optFocus);
                    store.setFlag("sound", optSound);
                    pad.setTwoHands(optTwoHands);
                    setState(St.IDLE);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
