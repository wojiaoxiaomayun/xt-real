package dev.xt.real;

import org.junit.Test;
import java.util.Set;

import static org.junit.Assert.*;

public class LanguageIdTest {
    @Test public void limitsCandidatesAndRejectsLowConfidence() {
        Set<String> allowed = Set.of("eng_Latn", "jpn_Jpan");
        String[] labels = {"fr", "en"};
        assertNull(LanguageId.choose(labels, new float[]{.95f, .02f}, allowed, "zho_Hans"));
        assertNull(LanguageId.choose(labels, new float[]{.1f, .08f}, allowed, "zho_Hans"));
        assertEquals("eng_Latn", LanguageId.choose(labels, new float[]{.31f, .28f}, allowed, "zho_Hans"));
        assertEquals("fra_Latn", LanguageId.choose(labels, new float[]{.95f, .02f}, Set.of(), "zho_Hans"));
    }

    @Test public void targetAndChineseScriptMapping() {
        String[] zh = {"zh"};
        float[] strong = {.98f};
        assertEquals("zho_Hant", LanguageId.choose(zh, strong, Set.of("jpn_Jpan", "zho_Hant"), "eng_Latn"));
        assertEquals("zho_Hans", LanguageId.choose(zh, strong, Set.of(), "eng_Latn"));
        assertEquals("zho_Hant", LanguageId.choose(zh, strong, Set.of(), "zho_Hant"));
        assertEquals("eng_Latn", LanguageId.choose(new String[]{"en"}, strong, Set.of("fra_Latn", "deu_Latn"), "eng_Latn"));
        assertNull(LanguageId.choose(new String[]{"el"}, strong, Set.of(), "eng_Latn"));
    }
}
