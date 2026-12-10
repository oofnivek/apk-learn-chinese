package learnchinese.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Tone-mark helpers: read the tone of a syllable and rewrite it with another tone. */
final class Pinyin {
    // Each row: tones 1-4, then the bare vowel.
    private static final String[] MARKS = {"āáǎàa", "ēéěèe", "īíǐìi", "ōóǒòo", "ūúǔùu", "ǖǘǚǜü"};
    private static final String VOWELS = "aeiouü";

    private Pinyin() {}

    /** Tone 1-4, or 5 for neutral (no mark). */
    static int tone(String syl) {
        for (int i = 0; i < syl.length(); i++) {
            char ch = syl.charAt(i);
            for (String row : MARKS) {
                int k = row.indexOf(ch);
                if (k >= 0 && k < 4) return k + 1;
            }
        }
        return 5;
    }

    /** The syllable with its tone mark removed. */
    static String bare(String syl) {
        StringBuilder b = new StringBuilder(syl.length());
        for (int i = 0; i < syl.length(); i++) {
            char ch = syl.charAt(i);
            for (String row : MARKS) {
                int k = row.indexOf(ch);
                if (k >= 0 && k < 4) { ch = row.charAt(4); break; }
            }
            b.append(ch);
        }
        return b.toString();
    }

    /** Puts tone 1-5 on a bare syllable using the standard placement rule (a/e, then "ou", then last vowel). */
    static String mark(String bare, int tone) {
        if (tone < 1 || tone > 4) return bare;
        int pos = bare.indexOf('a');
        if (pos < 0) pos = bare.indexOf('e');
        if (pos < 0) pos = bare.indexOf("ou");
        if (pos < 0) {
            for (int i = bare.length() - 1; i >= 0; i--) {
                if (VOWELS.indexOf(bare.charAt(i)) >= 0) { pos = i; break; }
            }
        }
        if (pos < 0) return bare;
        String row = MARKS[VOWELS.indexOf(bare.charAt(pos))];
        return bare.substring(0, pos) + row.charAt(tone - 1) + bare.substring(pos + 1);
    }

    /** Same pinyin with one syllable given a different tone (1-4). Returns the input if it has no vowel. */
    static String variant(String pinyin, Random rnd) {
        String[] syl = pinyin.split(" ");
        int i = rnd.nextInt(syl.length);
        String bare = bare(syl[i]);
        int old = tone(syl[i]), t;
        do { t = 1 + rnd.nextInt(4); } while (t == old);
        syl[i] = mark(bare, t);
        return join(syl);
    }

    /** The pinyin with syllable number {@code syllable} rewritten in tone 1-4, or neutral (5). */
    static String withTone(String pinyin, int syllable, int tone) {
        String[] syl = pinyin.split(" ");
        syl[syllable] = mark(bare(syl[syllable]), tone);
        return join(syl);
    }

    /** Every standard Mandarin syllable (toneless), so sound-alike distractors are real syllables. */
    private static final Set<String> VALID = new HashSet<String>(Arrays.asList((
        "a ai an ang ao "
        + "ba bai ban bang bao bei ben beng bi bian biao bie bin bing bo bu "
        + "ca cai can cang cao ce cen ceng cha chai chan chang chao che chen cheng chi chong chou chu chua chuai chuan chuang chui chun chuo ci cong cou cu cuan cui cun cuo "
        + "da dai dan dang dao de dei den deng di dia dian diao die ding diu dong dou du duan dui dun duo "
        + "e ei en eng er "
        + "fa fan fang fei fen feng fo fou fu "
        + "ga gai gan gang gao ge gei gen geng gong gou gu gua guai guan guang gui gun guo "
        + "ha hai han hang hao he hei hen heng hong hou hu hua huai huan huang hui hun huo "
        + "ji jia jian jiang jiao jie jin jing jiong jiu ju juan jue jun "
        + "ka kai kan kang kao ke kei ken keng kong kou ku kua kuai kuan kuang kui kun kuo "
        + "la lai lan lang lao le lei leng li lia lian liang liao lie lin ling liu long lou lu luan lun luo lü lüe "
        + "ma mai man mang mao me mei men meng mi mian miao mie min ming miu mo mou mu "
        + "na nai nan nang nao ne nei nen neng ni nian niang niao nie nin ning niu nong nou nu nuan nuo nü nüe "
        + "o ou "
        + "pa pai pan pang pao pei pen peng pi pian piao pie pin ping po pou pu "
        + "qi qia qian qiang qiao qie qin qing qiong qiu qu quan que qun "
        + "ran rang rao re ren reng ri rong rou ru rua ruan rui run ruo "
        + "sa sai san sang sao se sen seng sha shai shan shang shao she shei shen sheng shi shou shu shua shuai shuan shuang shui shun shuo si song sou su suan sui sun suo "
        + "ta tai tan tang tao te teng ti tian tiao tie ting tong tou tu tuan tui tun tuo "
        + "wa wai wan wang wei wen weng wo wu "
        + "xi xia xian xiang xiao xie xin xing xiong xiu xu xuan xue xun "
        + "ya yan yang yao ye yi yin ying yo yong you yu yuan yue yun "
        + "za zai zan zang zao ze zei zen zeng zha zhai zhan zhang zhao zhe zhei zhen zheng zhi zhong zhou zhu zhua zhuai zhuan zhuang zhui zhun zhuo zi zong zou zu zuan zui zun zuo "
    ).trim().split(" ")));

    /** Initials that learners mix up; each group's members are swapped for one another. */
    private static final String[][] CONFUSABLE = {
        {"z", "zh", "j"}, {"c", "ch", "q"}, {"s", "sh", "x"}, {"n", "l", "r"},
        {"b", "p"}, {"d", "t"}, {"g", "k", "h"}, {"f", "h"}, {"m", "n"}, {"y", "w", ""},
    };
    private static final String[] INITIALS = {"zh", "ch", "sh", "b", "p", "m", "f", "d", "t", "n", "l",
        "g", "k", "h", "j", "q", "x", "r", "z", "c", "s", "y", "w"};

    private static String initial(String bare) {
        for (String i : INITIALS) if (bare.startsWith(i)) return i;
        return "";
    }

    /**
     * Real syllables that sound or look close to a toneless one: the same initial with one letter
     * of the final added, removed or changed (zhong → zhang, zheng), or a commonly confused
     * initial with the same final (zhong → chong, zong; wo → yo, o). The syllable itself is not included.
     */
    static List<String> nearSyllables(String bare) {
        Set<String> out = new HashSet<String>();
        String ini = initial(bare), fin = bare.substring(ini.length());
        for (String v : VALID) {
            if (v.equals(bare) || !initial(v).equals(ini)) continue;
            if (editDistance(v.substring(ini.length()), fin) <= 1) out.add(v);
        }
        for (String[] g : CONFUSABLE) {
            if (!Arrays.asList(g).contains(ini)) continue;
            for (String other : g) {
                String cand = other + fin;
                if (!other.equals(ini) && VALID.contains(cand)) out.add(cand);
            }
        }
        List<String> list = new ArrayList<String>(out);
        java.util.Collections.sort(list); // deterministic before the caller shuffles
        return list;
    }

    /**
     * A sound-alike of the pinyin: one syllable replaced by a near syllable, either keeping its
     * tone (so you must read the letters) or with a random tone. Null if none exists.
     */
    static String near(String pinyin, Random rnd) {
        String[] syl = pinyin.split(" ");
        int i = rnd.nextInt(syl.length);
        List<String> cands = nearSyllables(bare(syl[i]));
        if (cands.isEmpty()) return null;
        int t = tone(syl[i]);
        if (t == 5 || rnd.nextBoolean()) t = 1 + rnd.nextInt(4);
        syl[i] = mark(cands.get(rnd.nextInt(cands.size())), t);
        return join(syl);
    }

    private static int editDistance(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int sub = prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                cur[j] = Math.min(sub, Math.min(prev[j] + 1, cur[j - 1] + 1));
            }
            int[] tmp = prev; prev = cur; cur = tmp;
        }
        return prev[b.length()];
    }

    private static String join(String[] s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length; i++) { if (i > 0) b.append(' '); b.append(s[i]); }
        return b.toString();
    }
}
