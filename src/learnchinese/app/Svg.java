package learnchinese.app;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stroke-animation SVGs in assets/svg/. A character's file may be named after the character
 * itself (妈.svg), its decimal code point (22920.svg, as in makemeahanzi), or its hex code point
 * (5988.svg / u5988.svg). The SVG is inlined in a page shown by a WebView, so CSS or SMIL
 * animations inside it play as-is. Characters without an SVG fall back to a plain reveal.
 */
final class Svg {
    private static Set<String> names;

    private Svg() {}

    private static Set<String> names(Context c) {
        if (names == null) {
            names = new HashSet<String>();
            try {
                String[] l = c.getAssets().list("svg");
                if (l != null) names.addAll(Arrays.asList(l));
            } catch (IOException e) { /* none */ }
        }
        return names;
    }

    static String find(Context c, int cp) {
        String hex = Integer.toHexString(cp);
        String[] cands = {
            new String(Character.toChars(cp)) + ".svg", cp + ".svg",
            hex + ".svg", hex.toUpperCase() + ".svg", "u" + hex + ".svg", "U+" + hex.toUpperCase() + ".svg",
        };
        Set<String> n = names(c);
        for (String s : cands) if (n.contains(s)) return s;
        return null;
    }

    /** True when every character of the text has an SVG. */
    static boolean has(Context c, String text) {
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (find(c, cp) == null) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    static int countWithSvg(Context c, List<Deck.Card> deck) {
        int n = 0;
        for (Deck.Card k : deck) if (has(c, k.hanzi)) n++;
        return n;
    }

    /** A full HTML page showing the text's characters side by side, each animated. */
    static String page(Context c, String text) {
        int count = text.codePointCount(0, text.length());
        StringBuilder body = new StringBuilder();
        String bg = null;
        int n = 0;
        for (int i = 0; i < text.length(); n++) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            String file = find(c, cp);
            String svg = file == null ? null : read(c, "svg/" + file);
            body.append("<div class=c>");
            if (svg != null && svg.contains("<svg")) {
                svg = svg.substring(svg.indexOf("<svg"));
                if (bg == null) bg = background(svg);
                body.append(prefixIds(svg, "c" + n + "-"));
            } else {
                body.append("<span class=f>").append(new String(Character.toChars(cp))).append("</span>");
            }
            body.append("</div>");
        }
        return "<!DOCTYPE html><html><head><meta charset=utf-8>"
            + "<meta name=viewport content='width=device-width,initial-scale=1,user-scalable=no'>"
            + "<style>"
            + "html,body{margin:0;height:100%;overflow:hidden;background:" + (bg != null ? bg : "#fff") + "}"
            + "body{display:flex;align-items:center;justify-content:center;box-sizing:border-box;padding:"
            + (bg != null ? "0" : "4%") + "}"
            + ".c{flex:1 1 0;min-width:0;height:100%;display:flex;align-items:center;justify-content:center}"
            + ".c>svg{width:100%!important;height:100%!important;display:block}"
            + ".f{font-size:min(80vh," + (88 / count) + "vw);line-height:1;color:#222;font-family:sans-serif;"
            + "animation:reveal 1.6s ease-out both}"
            + "@keyframes reveal{from{clip-path:inset(0 0 100% 0);opacity:.2}to{clip-path:inset(0);opacity:1}}"
            + "</style></head><body>" + body + "</body></html>";
    }

    /** The fill of the SVG's first full-size rect (its background), so the card can match it. */
    private static String background(String svg) {
        Matcher m = Pattern.compile("<rect\\b[^>]*>").matcher(svg);
        if (!m.find()) return null;
        String rect = m.group();
        if (rect.contains(" x=\"") && !rect.contains(" x=\"0\"")) return null;
        Matcher f = Pattern.compile("fill=\"(#[0-9a-fA-F]{3,8}|[a-zA-Z]+)\"").matcher(rect);
        return f.find() ? f.group(1) : null;
    }

    /** Makes ids unique per character, so two inlined SVGs from the same generator don't clash. */
    private static String prefixIds(String svg, String p) {
        return svg.replaceAll("\\bid=\"([^\"]+)\"", "id=\"" + p + "$1\"")
                  .replace("url(#", "url(#" + p)
                  .replace("href=\"#", "href=\"#" + p);
    }

    private static String read(Context c, String path) {
        try (InputStream in = c.getAssets().open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
