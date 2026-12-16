package dev.xt.real;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** One window at a time. Only an append after a known tail counts as a new message. */
final class MessageDelta {
    static final class Line {
        final String text;
        final boolean incoming;
        Line(String text, boolean incoming) { this.text = text; this.incoming = incoming; }

        boolean matches(Line other) {
            return incoming == other.incoming && text.equals(other.text);
        }
    }

    private List<Line> previous;
    private boolean browsing;
    private static final Pattern META = Pattern.compile(
            "(?i)^(?:(?:今天|昨天|上午|下午|晚上|凌晨|yesterday|today)\\s*)?\\d{1,2}[:：]\\d{2}(?:\\s*[ap]m)?$"
            + "|^(?:发送|已读|未读|已送达|正在输入[.…。]*|send|seen|delivered|typing[.…]*|online|offline|read)$"
            + "|^(?:https?://|www\\.)\\S+$");

    void clear() {
        previous = null;
        browsing = false;
    }

    void baseline(List<Line> current) {
        previous = current;
        browsing = false;
    }

    List<String> changes(List<Line> current, boolean awayFromBottom, boolean leftOnly, String source) {
        if (previous == null) {
            baseline(current);
            return Collections.emptyList();
        }
        if (awayFromBottom) {
            browsing = true;
            return Collections.emptyList();
        }
        if (current.isEmpty()) return Collections.emptyList();
        int limit = current.size();
        int end = matchTail(previous, current);
        // Some chat apps put a fixed text label after the last bubble. Look for
        // a second anchor before that label, never accept an unanchored insert.
        if (end == limit && !browsing) {
            int suffix = 0;
            int size = previous.size();
            while (suffix < size && suffix < limit
                    && previous.get(size - 1 - suffix).matches(current.get(limit - 1 - suffix))) suffix++;
            if (suffix > 0 && suffix < size && suffix < limit) {
                int insert = matchTail(previous.subList(0, size - suffix), current.subList(0, limit - suffix));
                if (insert > 0) {
                    end = insert;
                    limit -= suffix;
                }
            }
        }
        if (end < 0) {
            // During a scroll retain the last known bottom, even across many pages of history.
            if (!browsing) baseline(current);
            return Collections.emptyList();
        }
        baseline(current);
        List<String> additions = new ArrayList<>();
        for (int i = end; i < limit; i++) {
            Line line = current.get(i);
            if ((!leftOnly || line.incoming) && isTranslatable(line.text, source))
                additions.add(line.text);
        }
        return additions;
    }

    private static int matchTail(List<Line> before, List<Line> now) {
        if (before.isEmpty()) return 0;
        int best = 0, end = -1;
        for (int j = 0; j < now.size(); j++) {
            int count = 0;
            while (j >= count && count < before.size()
                    && now.get(j - count).matches(before.get(before.size() - 1 - count))) count++;
            // Prefer an exact prefix or the longest shared sequence. Repeated messages count.
            if (count > best) {
                best = count;
                end = j + 1;
            }
        }
        return end;
    }

    static boolean isTranslatable(String text, String source) {
        if (text.isEmpty() || text.length() > 2000 || META.matcher(text).matches()) return false;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) continue;
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            if (source.endsWith("_Latn") && script != Character.UnicodeScript.LATIN) continue;
            if (source.startsWith("zho_") && script != Character.UnicodeScript.HAN) continue;
            if (source.equals("jpn_Jpan") && script != Character.UnicodeScript.HAN
                    && script != Character.UnicodeScript.HIRAGANA && script != Character.UnicodeScript.KATAKANA) continue;
            if (source.equals("kor_Hang") && script != Character.UnicodeScript.HANGUL) continue;
            if (source.endsWith("_Cyrl") && script != Character.UnicodeScript.CYRILLIC) continue;
            if (source.endsWith("_Arab") && script != Character.UnicodeScript.ARABIC) continue;
            return true;
        }
        return false;
    }
}
