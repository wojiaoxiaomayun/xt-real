package dev.xt.real;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/** lid.176 ISO labels in the same order as Settings.CODES (FLORES). */
final class LanguageId {
    private static final String[] ISO = {
        "en", "zh", "zh", "ja", "ko", "fr", "de", "es", "ru", "pt", "it", "th", "vi", "id",
        "ms", "tl", "hi", "ar", "bn", "ur", "mr", "te", "tr", "ta", "fa", "gu", "pl", "my",
        "uk", "nl", "km", "cs", "he"
    };

    static String identify(String value, Set<String> allowed, String target) {
        String text = value.replace('\n', ' ').replace('\r', ' ').replace('\0', ' ').trim();
        if (text.isEmpty()) return null;
        float[] scores = new float[6];
        String[] labels = FastText.rank(text.getBytes(StandardCharsets.UTF_8), scores);
        String lower = text.toLowerCase(Locale.ROOT);
        if (scores[0] < 0.35f && !text.equals(lower)) {
            float[] other = new float[scores.length];
            String[] retry = FastText.rank(lower.getBytes(StandardCharsets.UTF_8), other);
            if (other[0] > scores[0]) {
                scores = other;
                labels = retry;
            }
        }
        return choose(labels, scores, allowed, target);
    }

    static String choose(String[] labels, float[] scores, Set<String> allowed, String target) {
        if (labels == null || labels.length == 0 || scores[0] < 0.14f) return null;
        for (int i = 0; i < labels.length; i++) {
            if (scores[i] < 0.14f || scores[i] < scores[0] * 0.55f) break;
            String label = labels[i];
            if (label.equals("zh") || label.equals("wuu") || label.equals("yue")) {
                // The detector doesn't distinguish scripts. Respect an explicit script choice.
                if (allowed.contains("zho_Hant") && !allowed.contains("zho_Hans")) return "zho_Hant";
                if (allowed.contains("zho_Hans")) return "zho_Hans";
                if (target.startsWith("zho_")) return target;
                if (allowed.isEmpty()) return "zho_Hans";
                continue;
            }
            for (int j = 0; j < ISO.length; j++) {
                if (!label.equals(ISO[j])) continue;
                String code = Settings.CODES[j];
                if (code.equals(target) || allowed.isEmpty() || allowed.contains(code)) return code;
                break;
            }
        }
        return null;
    }
}
