package learnchinese.app;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The quiz deck, read from assets/chars.tsv (hanzi TAB pinyin TAB meaning). */
final class Deck {
    static final class Card {
        final String hanzi, pinyin, meaning;
        Card(String hanzi, String pinyin, String meaning) {
            this.hanzi = hanzi; this.pinyin = pinyin; this.meaning = meaning;
        }
    }

    private Deck() {}

    static List<Card> load(Context c) {
        List<Card> out = new ArrayList<Card>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                c.getAssets().open("chars.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.replace("﻿", "").trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                if (f.length < 2) continue;
                String pinyin = f[1].trim().replaceAll("\\s+", " ");
                out.add(new Card(f[0].trim(), pinyin, f.length > 2 ? f[2].trim() : ""));
            }
        } catch (IOException e) {
            // empty deck: the home screen says so
        }
        return out;
    }
}
