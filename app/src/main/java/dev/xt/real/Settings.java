package dev.xt.real;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

final class Settings {
    static final String APP = "app", ON = "on", FROM = "from", TO = "to";
    static final String MODE = "mode", APPS = "apps", SOURCES = "sources", DETECT = "auto";
    static final String THEME = "theme";
    enum Theme {
        COAST("海岸蓝", R.style.Coast), IRIS("鸢尾紫", R.style.Iris),
        ROSE("蔷薇粉", R.style.Rose), AMBER("琥珀橙", R.style.Amber),
        LAGOON("松石青", R.style.Lagoon), GRAPHITE("石墨灰", R.style.Graphite);

        final String label;
        final int style;
        Theme(String label, int style) {
            this.label = label;
            this.style = style;
        }
        static Theme current(Context context) {
            String name = context.getSharedPreferences("translator", Context.MODE_PRIVATE).getString(THEME, "");
            for (Theme theme : values()) if (theme.name().equals(name)) return theme;
            return COAST;
        }
    }

    enum Mode {
        MANUAL(1, "仅手动", "点选、长按或三击消息",
                "用浮钮点选消息，或长按、三击消息。", R.drawable.ic_touch),
        SELECTED(3, "选中文本翻译", "选中文字后点悬浮按钮",
                "选中一段文字，再点悬浮按钮。", R.drawable.ic_selection),
        COMBINED(4, "点选 + 粘贴", "点选消息或粘贴翻译",
                "点浮钮后，直接点文字或点「粘贴」。", R.drawable.ic_paste);

        final int id, icon;
        final String label, hint, description;
        Mode(int id, String label, String hint, String description, int icon) {
            this.id = id;
            this.label = label;
            this.hint = hint;
            this.description = description;
            this.icon = icon;
        }

        static Mode fromId(int id) {
            // Only preserve gesture triggers for users who explicitly selected manual mode.
            for (Mode mode : values()) if (mode.id == id) return mode;
            return SELECTED;
        }
    }

    final SharedPreferences prefs;
    final String from, to;
    final Set<String> apps, sources;
    final boolean enabled;
    final Mode mode;

    Settings(Context context) {
        prefs = context.getSharedPreferences("translator", Context.MODE_PRIVATE);
        // Old installations store a single package and language. Never broaden access on upgrade.
        Set<String> selected = new TreeSet<>(prefs.getStringSet(APPS,
                Collections.singleton(prefs.getString(APP, ""))));
        selected.remove("");
        selected.remove(context.getPackageName());
        apps = Collections.unmodifiableSet(selected);
        to = prefs.getString(TO, "zho_Hans");
        Set<String> langs = new TreeSet<>(prefs.getStringSet(SOURCES,
                Collections.singleton(prefs.getString(FROM, "eng_Latn"))));
        langs.retainAll(Arrays.asList(CODES));
        langs.remove(to);
        sources = Collections.unmodifiableSet(langs);
        from = langs.size() == 1 ? langs.iterator().next() : DETECT;
        mode = Mode.fromId(prefs.getInt(MODE, Mode.SELECTED.id));
        enabled = prefs.getBoolean(ON, false) && !apps.isEmpty() && ModelFile.ready(context);
    }

    boolean gestures() { return mode == Mode.MANUAL; }
    boolean canPick() { return mode == Mode.MANUAL || mode == Mode.COMBINED; }

    String sourceLabel() {
        return sources.size() > 1 ? "自动 · " + sources.size() + " 种" : name(from);
    }

    void direction(Set<String> input, String target) {
        prefs.edit().putStringSet(SOURCES, new TreeSet<>(input)).remove(FROM).putString(TO, target).apply();
    }

    static final String[] CODES = {
        "eng_Latn", "zho_Hans", "zho_Hant", "jpn_Jpan", "kor_Hang", "fra_Latn", "deu_Latn",
        "spa_Latn", "rus_Cyrl", "por_Latn", "ita_Latn", "tha_Thai", "vie_Latn", "ind_Latn",
        "zsm_Latn", "tgl_Latn", "hin_Deva", "arb_Arab", "ben_Beng", "urd_Arab", "mar_Deva",
        "tel_Telu", "tur_Latn", "tam_Taml", "pes_Arab", "guj_Gujr", "pol_Latn", "mya_Mymr",
        "ukr_Cyrl", "nld_Latn", "khm_Khmr", "ces_Latn", "heb_Hebr"
    };
    static final String[] NAMES = {
        "英语", "简体中文", "繁体中文", "日语", "韩语", "法语", "德语",
        "西班牙语", "俄语", "葡萄牙语", "意大利语", "泰语", "越南语", "印尼语",
        "马来语", "菲律宾语", "印地语", "阿拉伯语", "孟加拉语", "乌尔都语", "马拉地语",
        "泰卢固语", "土耳其语", "泰米尔语", "波斯语", "古吉拉特语", "波兰语", "缅甸语",
        "乌克兰语", "荷兰语", "高棉语", "捷克语", "希伯来语"
    };

    static String name(String code) {
        if (DETECT.equals(code)) return "自动识别";
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return NAMES[i];
        return code;
    }
}
