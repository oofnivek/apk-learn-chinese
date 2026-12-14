package learnchinese.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Kahoot-style quiz: a character's stroke animation on top, four pinyin answers below. */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {
    static final int PURPLE = 0xFF46178F, PURPLE_DARK = 0xFF2E0F5E;
    static final int GOOD = 0xFF26890C, BAD = 0xFFE21B3C;
    static final int[] TILE = {0xFFE21B3C, 0xFF1368CE, 0xFFD89E00, 0xFF26890C};
    static final String[] SHAPE = {"▲", "◆", "●", "■"};
    static final long LIMIT_MS = 20000;
    static final int[] COUNTS = {10, 20, 0}; // 0 = whole deck
    static final String[] MODES = {"Mixed", "Tones only"};

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private List<Deck.Card> deck;
    private SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean ttsOk, ttsWarned;

    // settings
    private int mode, countIdx;

    // round state
    private List<Deck.Card> round;
    private final List<Deck.Card> missed = new ArrayList<Deck.Card>();
    private int qi, score, streak, correct, answerIdx;
    private List<String> options;
    private boolean inQuestion, answered;
    private long start, pausedElapsed = -1;

    // question views
    private WebView web;
    private TimerBar bar;
    private TextView[] tiles;
    private TextView feedback, next, scoreView, streakView, speakBtn;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("quiz", MODE_PRIVATE);
        mode = prefs.getInt("mode", 0);
        countIdx = prefs.getInt("count", 0);
        deck = Deck.load(this);
        tts = new TextToSpeech(this, this);
        showHome();
    }

    @Override public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) return;
        int r = tts.setLanguage(Locale.SIMPLIFIED_CHINESE);
        ttsOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
    }

    // ---------------------------------------------------------------- home

    private void showHome() {
        leaveQuestion();
        LinearLayout root = root();
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = text("汉字 Quiz", 46, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title, lp(-1, -2, 0, dp(48)));
        TextView sub = text("Recognise simplified Chinese characters", 16, 0xDDFFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, lp(-1, -2, 0, dp(6)));

        int svgs = Svg.countWithSvg(this, deck);
        TextView info = text(deck.size() + " characters · " + svgs + " with stroke animation", 14, 0xAAFFFFFF, false);
        info.setGravity(Gravity.CENTER);
        root.addView(info, lp(-1, -2, 0, dp(4)));

        root.addView(label("Answers"), lp(-1, -2, 0, dp(36)));
        root.addView(segmented(MODES, mode, new Pick() { public void pick(int i) {
            mode = i; prefs.edit().putInt("mode", i).apply(); showHome();
        }}), lp(-1, dp(48), 0, dp(8)));
        TextView hint = text(mode == 0 ? "One tone trap and two sound-alike syllables"
                : "The same syllable in four tones", 13, 0xAAFFFFFF, false);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, lp(-1, -2, 0, dp(6)));

        root.addView(label("Questions"), lp(-1, -2, 0, dp(24)));
        String[] cl = new String[COUNTS.length];
        for (int i = 0; i < COUNTS.length; i++) cl[i] = COUNTS[i] == 0 ? "All" : String.valueOf(COUNTS[i]);
        root.addView(segmented(cl, countIdx, new Pick() { public void pick(int i) {
            countIdx = i; prefs.edit().putInt("count", i).apply(); showHome();
        }}), lp(-1, dp(48), 0, dp(8)));

        List<Entry> top = loadScores();
        if (!top.isEmpty()) {
            TextView bt = button("🏆  " + top.get(0).name + "  " + fmt(top.get(0).score) + "   ·   High scores ›",
                    0x33FFFFFF, Color.WHITE, 15);
            bt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showHighScores(); }});
            root.addView(bt, lp(-1, dp(48), 0, dp(24)));
        }

        root.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView startBtn = button(deck.isEmpty() ? "No characters in assets/chars.tsv" : "Start",
                Color.WHITE, PURPLE, 22);
        startBtn.setEnabled(!deck.isEmpty());
        startBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startRound(); }});
        root.addView(startBtn, lp(-1, dp(64), 0, 0));
        setContentView(root);
    }

    private String bestKey() { return "best_" + mode + "_" + COUNTS[countIdx]; }
    private String scoresKey() { return "scores_" + mode + "_" + COUNTS[countIdx]; }
    private String tableName() {
        return MODES[mode] + " · " + (COUNTS[countIdx] == 0 ? "All" : COUNTS[countIdx] + " questions");
    }

    // ---------------------------------------------------------------- high scores

    static final int TOP = 10;

    static final class Entry {
        final String name; final int score;
        Entry(String name, int score) { this.name = name; this.score = score; }
    }

    /** Top scores for the current mode and question count, best first. Stored as "AAA:1234;BBB:999". */
    private List<Entry> loadScores() {
        List<Entry> list = new ArrayList<Entry>();
        String raw = prefs.getString(scoresKey(), null);
        if (raw == null) {
            int old = prefs.getInt(bestKey(), 0); // single best score from older versions
            if (old > 0) list.add(new Entry("---", old));
            return list;
        }
        for (String part : raw.split(";")) {
            int c = part.lastIndexOf(':');
            if (c <= 0) continue;
            try { list.add(new Entry(part.substring(0, c), Integer.parseInt(part.substring(c + 1)))); }
            catch (NumberFormatException ignored) { }
        }
        return list;
    }

    private void saveScores(List<Entry> list) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < list.size() && i < TOP; i++) {
            if (b.length() > 0) b.append(';');
            b.append(list.get(i).name).append(':').append(list.get(i).score);
        }
        prefs.edit().putString(scoresKey(), b.toString()).remove(bestKey()).apply();
    }

    /** Where a score would land in the table (0-based), or -1 if it doesn't make the top 10. */
    private int rankFor(List<Entry> list, int sc) {
        if (sc <= 0) return -1;
        int i = 0;
        while (i < list.size() && list.get(i).score >= sc) i++; // ties go below older entries
        return i < TOP ? i : -1;
    }

    private void showHighScores() {
        leaveQuestion();
        LinearLayout root = root();
        TextView t = text("HIGH SCORES", 30, 0xFFFFD54F, true);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        root.addView(t, lp(-1, -2, 0, dp(32)));
        TextView sub = text(tableName(), 15, 0xDDFFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, lp(-1, -2, 0, dp(4)));
        ScrollView sv = new ScrollView(this);
        sv.addView(scoreTable(loadScores(), -1));
        root.addView(sv, lp(-1, 0, 1f, dp(20)));
        TextView home = button("Home", Color.WHITE, PURPLE, 20);
        home.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showHome(); }});
        root.addView(home, lp(-1, dp(60), 0, dp(12)));
        setContentView(root);
    }

    /** Arcade-style table: rank, initials, score; row {@code hi} is highlighted. */
    private View scoreTable(List<Entry> list, int hi) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(10), dp(16), dp(10));
        box.setBackground(round(PURPLE_DARK, 14));
        String[] ord = {"1ST", "2ND", "3RD"};
        for (int i = 0; i < TOP; i++) {
            Entry e = i < list.size() ? list.get(i) : null;
            int col = i == hi ? 0xFFFFD54F : e == null ? 0x55FFFFFF : Color.WHITE;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(4), dp(8), dp(4));
            if (i == hi) row.setBackground(round(0x33FFD54F, 8));
            TextView r = mono(i < 3 ? ord[i] : (i + 1) + "TH", col);
            row.addView(r, new LinearLayout.LayoutParams(dp(64), -2));
            row.addView(mono(e == null ? "..." : e.name, col), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView sc = mono(e == null ? "-" : fmt(e.score), col);
            sc.setGravity(Gravity.END);
            row.addView(sc, new LinearLayout.LayoutParams(-2, -2));
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        return box;
    }

    private TextView mono(String s, int color) {
        TextView t = text(s, 20, color, true);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        return t;
    }

    /** "NEW HIGH SCORE" screen: three letters, each with ▲ / ▼ to cycle A–Z. */
    private void showEnterInitials(final int rank) {
        leaveQuestion();
        LinearLayout root = root();
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView t = text("NEW HIGH SCORE!", 30, 0xFFFFD54F, true);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        root.addView(t, lp(-1, -2, 0, dp(40)));
        TextView s = text(fmt(score), 52, Color.WHITE, true);
        s.setGravity(Gravity.CENTER);
        root.addView(s, lp(-1, -2, 0, dp(8)));
        String[] ord = {"1ST", "2ND", "3RD"};
        TextView r = text((rank < 3 ? ord[rank] : (rank + 1) + "TH") + " PLACE · " + tableName(), 15, 0xDDFFFFFF, false);
        r.setGravity(Gravity.CENTER);
        root.addView(r, lp(-1, -2, 0, dp(4)));
        root.addView(label("Enter your initials"), lp(-2, -2, 0, dp(40)));

        String last = prefs.getString("initials", "AAA");
        final char[] name = (last.length() == 3 ? last : "AAA").toCharArray();
        LinearLayout slots = new LinearLayout(this);
        slots.setGravity(Gravity.CENTER);
        for (int i = 0; i < 3; i++) {
            final int k = i;
            LinearLayout colm = new LinearLayout(this);
            colm.setOrientation(LinearLayout.VERTICAL);
            colm.setGravity(Gravity.CENTER_HORIZONTAL);
            final TextView letter = text(String.valueOf(name[k]), 56, 0xFFFFD54F, true);
            letter.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            letter.setGravity(Gravity.CENTER);
            letter.setBackground(round(PURPLE_DARK, 14));
            TextView up = button("▲", 0x33FFFFFF, Color.WHITE, 22);
            TextView down = button("▼", 0x33FFFFFF, Color.WHITE, 22);
            up.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                name[k] = name[k] >= 'Z' ? 'A' : (char) (name[k] + 1);
                letter.setText(String.valueOf(name[k]));
            }});
            down.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                name[k] = name[k] <= 'A' ? 'Z' : (char) (name[k] - 1);
                letter.setText(String.valueOf(name[k]));
            }});
            colm.addView(up, new LinearLayout.LayoutParams(dp(76), dp(56)));
            LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(dp(76), dp(92));
            lpL.setMargins(0, dp(8), 0, dp(8));
            colm.addView(letter, lpL);
            colm.addView(down, new LinearLayout.LayoutParams(dp(76), dp(56)));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) cp.leftMargin = dp(14);
            slots.addView(colm, cp);
        }
        root.addView(slots, lp(-2, -2, 0, dp(12)));

        root.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView ok = button("Save", Color.WHITE, PURPLE, 22);
        ok.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String n = new String(name);
            prefs.edit().putString("initials", n).apply();
            List<Entry> list = loadScores();
            list.add(rank, new Entry(n, score));
            saveScores(list);
            showResults(rank);
        }});
        root.addView(ok, lp(-1, dp(64), 0, 0));
        setContentView(root);
    }

    // ---------------------------------------------------------------- quiz

    private void startRound() {
        round = new ArrayList<Deck.Card>(deck);
        Collections.shuffle(round, rnd);
        int n = COUNTS[countIdx];
        if (n > 0 && n < round.size()) round = new ArrayList<Deck.Card>(round.subList(0, n));
        qi = score = streak = correct = 0;
        missed.clear();
        showQuestion();
    }

    private void showQuestion() {
        leaveQuestion();
        final Deck.Card card = round.get(qi);
        options = buildOptions(card);
        answerIdx = options.indexOf(card.pinyin);

        LinearLayout root = root();

        // header: quit · progress · streak · score
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView quit = button("✕", 0x33FFFFFF, Color.WHITE, 18);
        quit.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showHome(); }});
        header.addView(quit, new LinearLayout.LayoutParams(dp(44), dp(40)));
        TextView prog = text((qi + 1) + " / " + round.size(), 18, Color.WHITE, true);
        prog.setGravity(Gravity.CENTER);
        header.addView(prog, new LinearLayout.LayoutParams(0, -2, 1f));
        streakView = text("", 16, Color.WHITE, true);
        streakView.setPadding(0, 0, dp(10), 0);
        header.addView(streakView);
        scoreView = pill(fmt(score), Color.WHITE, PURPLE, 16);
        header.addView(scoreView, new LinearLayout.LayoutParams(-2, dp(40)));
        root.addView(header, lp(-1, -2, 0, 0));
        updateStreak();

        bar = new TimerBar(this);
        root.addView(bar, lp(-1, dp(10), 0, dp(10)));

        // top half: the animated character
        FrameLayout cardBox = new FrameLayout(this);
        cardBox.setBackground(round(Color.WHITE, 18));
        cardBox.setClipToOutline(true);
        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        web.getSettings().setJavaScriptEnabled(true); // for SVGs that animate with a script
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        cardBox.addView(web, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout tools = new LinearLayout(this);
        TextView replay = button("↻", 0x2246178F, PURPLE, 20);
        replay.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { loadCharacter(card); }});
        tools.addView(replay, new LinearLayout.LayoutParams(dp(44), dp(44)));
        speakBtn = button("🔊", 0x2246178F, PURPLE, 18);
        speakBtn.setAlpha(0.3f); // pronunciation would give the answer away
        speakBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (answered) speak(card.hanzi);
        }});
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(44), dp(44));
        sp.leftMargin = dp(6);
        tools.addView(speakBtn, sp);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        tp.setMargins(dp(8), dp(8), dp(8), dp(8));
        cardBox.addView(tools, tp);
        root.addView(cardBox, new LinearLayout.LayoutParams(-1, 0, 1f));

        // middle strip: prompt, then result + Next
        LinearLayout strip = new LinearLayout(this);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setPadding(dp(14), 0, dp(6), 0);
        strip.setBackground(round(PURPLE_DARK, 14));
        feedback = text("Which pinyin is this?", 16, Color.WHITE, true);
        strip.addView(feedback, new LinearLayout.LayoutParams(0, -2, 1f));
        next = button(qi + 1 < round.size() ? "Next ›" : "Results ›", Color.WHITE, PURPLE, 16);
        next.setPadding(dp(16), 0, dp(16), 0);
        next.setVisibility(View.GONE);
        next.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            qi++;
            if (qi < round.size()) showQuestion(); else finishRound();
        }});
        strip.addView(next, new LinearLayout.LayoutParams(-2, dp(48)));
        root.addView(strip, lp(-1, dp(68), 0, dp(10)));

        // bottom half: 2x2 answer tiles
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        tiles = new TextView[4];
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            for (int col = 0; col < 2; col++) {
                final int i = r * 2 + col;
                if (i >= options.size()) { row.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1f)); continue; }
                tiles[i] = button(SHAPE[i] + "\n" + options.get(i), TILE[i], Color.WHITE, 30);
                tiles[i].setOnClickListener(new View.OnClickListener() { public void onClick(View v) { answer(i); }});
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1f);
                p.setMargins(col == 0 ? 0 : dp(5), r == 0 ? 0 : dp(5), col == 0 ? dp(5) : 0, r == 0 ? dp(5) : 0);
                row.addView(tiles[i], p);
            }
            grid.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        root.addView(grid, lp(-1, 0, 1f, dp(10)));

        setContentView(root);
        loadCharacter(card);
        inQuestion = true;
        answered = false;
        start = SystemClock.uptimeMillis();
        h.post(tick);
    }

    private void loadCharacter(Deck.Card card) {
        if (web != null) web.loadDataWithBaseURL("file:///android_asset/svg/", Svg.page(this, card.hanzi),
                "text/html", "utf-8", null);
    }

    private List<String> buildOptions(Deck.Card card) {
        Set<String> opts = new LinkedHashSet<String>();
        opts.add(card.pinyin);
        if (mode == 1) {
            // the four tones of one syllable (for a word: of one of its syllables)
            String[] syl = card.pinyin.split(" ");
            int s = rnd.nextInt(syl.length);
            List<Integer> tones = new ArrayList<Integer>();
            for (int t = 1; t <= 5; t++) tones.add(t);
            Collections.shuffle(tones, rnd);
            for (int t : tones) { if (opts.size() >= 4) break; opts.add(Pinyin.withTone(card.pinyin, s, t)); }
        } else {
            // one tone trap (same letters, wrong tone) + sound-alike syllables
            opts.add(Pinyin.variant(card.pinyin, rnd));
            for (int tries = 0; opts.size() < 4 && tries < 60; tries++) {
                String p = Pinyin.near(card.pinyin, rnd);
                if (p != null) opts.add(p);
            }
            for (int tries = 0; opts.size() < 4 && tries < 20; tries++) opts.add(Pinyin.variant(card.pinyin, rnd));
        }
        for (int tries = 0; opts.size() < 4 && tries < 100; tries++) {
            opts.add(Pinyin.variant(deck.get(rnd.nextInt(deck.size())).pinyin, rnd));
        }
        List<String> list = new ArrayList<String>(opts);
        Collections.shuffle(list, rnd); // the answer lands on a random tile every question
        return list;
    }

    private final Runnable tick = new Runnable() { public void run() {
        if (!inQuestion || answered) return;
        long e = SystemClock.uptimeMillis() - start;
        bar.setFraction(1f - (float) e / LIMIT_MS);
        if (e >= LIMIT_MS) answer(-1); else h.postDelayed(this, 40);
    }};

    private void answer(int i) {
        if (answered) return;
        answered = true;
        h.removeCallbacks(tick);
        long e = Math.min(SystemClock.uptimeMillis() - start, LIMIT_MS);
        Deck.Card card = round.get(qi);
        boolean ok = i == answerIdx;
        String head;
        if (ok) {
            streak++;
            correct++;
            int pts = (int) Math.round(1000 * (1 - e / (double) LIMIT_MS / 2)); // 1000 → 500 as time runs out
            int bonus = Math.min(500, 100 * (streak - 1));
            score += pts + bonus;
            head = "Correct! +" + (pts + bonus) + (bonus > 0 ? "  (streak bonus)" : "");
        } else {
            streak = 0;
            missed.add(card);
            head = i < 0 ? "Time's up!" : "Not quite!";
        }
        feedback.setText(head + "\n" + card.hanzi + "  " + card.pinyin
                + (card.meaning.isEmpty() ? "" : " — " + card.meaning));
        feedback.setTextSize(15);
        ((View) feedback.getParent()).setBackground(round(ok ? GOOD : BAD, 14));
        for (int j = 0; j < tiles.length; j++) {
            if (tiles[j] == null) continue;
            tiles[j].setClickable(false);
            if (j == answerIdx) tiles[j].setText("✓\n" + options.get(j));
            else if (j == i) tiles[j].setText("✗\n" + options.get(j));
            if (j != answerIdx) tiles[j].setAlpha(j == i ? 0.6f : 0.3f);
        }
        bar.setFraction(1f - (float) e / LIMIT_MS);
        scoreView.setText(fmt(score));
        updateStreak();
        speakBtn.setAlpha(1f);
        next.setVisibility(View.VISIBLE);
        speak(card.hanzi);
    }

    private void updateStreak() { streakView.setText(streak >= 2 ? "🔥 " + streak : ""); }

    private void speak(String s) {
        if (ttsOk) {
            tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "q");
        } else if (!ttsWarned) {
            ttsWarned = true;
            Toast.makeText(this, "Chinese text-to-speech isn't installed on this phone", Toast.LENGTH_LONG).show();
        }
    }

    /** Stops the timer and releases the WebView of the current question, if any. */
    private void leaveQuestion() {
        inQuestion = false;
        pausedElapsed = -1;
        h.removeCallbacks(tick);
        if (web != null) {
            ViewGroup p = (ViewGroup) web.getParent();
            if (p != null) p.removeView(web);
            web.destroy();
            web = null;
        }
    }

    // ---------------------------------------------------------------- results

    private void finishRound() {
        int rank = rankFor(loadScores(), score);
        if (rank >= 0) showEnterInitials(rank); else showResults(-1);
    }

    /** @param rank the table row this round's score was saved to, or -1 */
    private void showResults(int rank) {
        leaveQuestion();
        LinearLayout root = root();
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        List<Entry> top = loadScores();
        int best = top.isEmpty() ? 0 : top.get(0).score;
        boolean record = rank == 0;

        TextView t = text(record ? "New best!" : "Results", 28, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        root.addView(t, lp(-1, -2, 0, dp(32)));
        TextView s = text(fmt(score), 56, Color.WHITE, true);
        s.setGravity(Gravity.CENTER);
        root.addView(s, lp(-1, -2, 0, dp(8)));
        TextView c = text(correct + " / " + round.size() + " correct" + (record || best == 0 ? "" : " · best " + fmt(best)),
                18, 0xDDFFFFFF, false);
        c.setGravity(Gravity.CENTER);
        root.addView(c, lp(-1, -2, 0, dp(4)));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.addView(label("High scores · " + tableName()), lp(-1, -2, 0, dp(8)));
        list.addView(scoreTable(top, rank), lp(-1, -2, 0, dp(8)));
        if (!missed.isEmpty()) {
            list.addView(label("To review (tap to hear)"), lp(-1, -2, 0, dp(20)));
            for (final Deck.Card k : missed) {
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(8), dp(14), dp(8));
                row.setBackground(ripple(round(PURPLE_DARK, 14)));
                row.addView(text(k.hanzi, 34, Color.WHITE, false));
                TextView d = text(k.pinyin + (k.meaning.isEmpty() ? "" : "\n" + k.meaning), 16, Color.WHITE, false);
                d.setPadding(dp(16), 0, 0, 0);
                row.addView(d);
                row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { speak(k.hanzi); }});
                list.addView(row, lp(-1, -2, 0, dp(8)));
            }
        }
        sv.addView(list);
        root.addView(sv, lp(-1, 0, 1f, dp(16)));

        TextView again = button("Play again", Color.WHITE, PURPLE, 20);
        again.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { startRound(); }});
        root.addView(again, lp(-1, dp(60), 0, dp(12)));
        TextView home = button("Home", 0x33FFFFFF, Color.WHITE, 18);
        home.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { showHome(); }});
        root.addView(home, lp(-1, dp(52), 0, dp(8)));
        setContentView(root);
    }

    // ---------------------------------------------------------------- lifecycle

    @Override protected void onPause() {
        super.onPause();
        if (inQuestion && !answered && pausedElapsed < 0) {
            pausedElapsed = SystemClock.uptimeMillis() - start;
            h.removeCallbacks(tick);
        }
        if (tts != null) tts.stop();
    }

    @Override protected void onResume() {
        super.onResume();
        if (inQuestion && !answered && pausedElapsed >= 0) {
            start = SystemClock.uptimeMillis() - pausedElapsed;
            pausedElapsed = -1;
            h.post(tick);
        }
    }

    @Override protected void onDestroy() {
        leaveQuestion();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- view helpers

    private interface Pick { void pick(int i); }

    private LinearLayout root() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PURPLE);
        root.setFitsSystemWindows(true); // targetSdk 35+ is edge-to-edge
        root.setPadding(dp(14), dp(14), dp(14), dp(14));
        return root;
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.topMargin = top;
        return p;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 13, 0xBBFFFFFF, true);
        t.setLetterSpacing(0.08f);
        return t;
    }

    private TextView pill(String s, int bg, int fg, float sp) {
        TextView t = text(s, sp, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setBackground(round(bg, 20));
        return t;
    }

    private TextView button(String s, int bg, int fg, float sp) {
        TextView t = pill(s, bg, fg, sp);
        t.setBackground(ripple(round(bg, 14)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    private View segmented(String[] labels, int sel, final Pick pick) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            TextView b = button(labels[i], i == sel ? Color.WHITE : 0x33FFFFFF, i == sel ? PURPLE : Color.WHITE, 16);
            b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pick.pick(k); }});
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i > 0) p.leftMargin = dp(8);
            row.addView(b, p);
        }
        return row;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Drawable ripple(GradientDrawable bg) {
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bg, null);
    }

    private static String fmt(int n) { return String.format(Locale.US, "%,d", n); }

    /** Kahoot-like countdown bar: shrinks and turns yellow, then red, as time runs out. */
    static final class TimerBar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float f = 1f;

        TimerBar(Context c) { super(c); }

        void setFraction(float v) { f = Math.max(0f, Math.min(1f, v)); invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float rad = getHeight() / 2f;
            p.setColor(0x33FFFFFF);
            r.set(0, 0, getWidth(), getHeight());
            c.drawRoundRect(r, rad, rad, p);
            p.setColor(f > 0.5f ? Color.WHITE : f > 0.25f ? 0xFFFFC107 : 0xFFFF5252);
            r.set(0, 0, getWidth() * f, getHeight());
            c.drawRoundRect(r, rad, rad, p);
        }
    }
}
