package dev.xt.real;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class MessageDeltaTest {
    private final MessageDelta diff = new MessageDelta();

    private List<String> feed(boolean scroll, boolean left, String... values) {
        List<MessageDelta.Line> lines = new ArrayList<>();
        for (String v : values) {
            boolean incoming = !v.startsWith(">");
            lines.add(new MessageDelta.Line(incoming ? v : v.substring(1), incoming));
        }
        return diff.changes(lines, scroll, left, "eng_Latn");
    }

    private List<String> chat(String... values) { return feed(false, true, values); }

    @Test public void initialAndRepeatedSnapshotsAreSilent() {
        assertTrue(chat("history", "hello").isEmpty());
        assertTrue(chat("history", "hello").isEmpty());
        assertEquals(Arrays.asList("OK", "OK"), chat("hello", "OK", "OK"));
        assertTrue(chat("hello", "OK", "OK").isEmpty());
    }

    @Test public void skipSentTimeAndTargetScriptEvenWhenAppendedTogether() {
        chat("old");
        assertEquals(Arrays.asList("See you!"), chat("old", ">sent", "下午 3:20", "你好", "See you!"));
        assertEquals(Arrays.asList("both"), feed(false, false, "See you!", ">both"));
    }

    @Test public void emptyChatReceivesFirstMessage() {
        chat();
        assertEquals(Arrays.asList("first"), chat("first"));
    }

    @Test public void handlesFixedLabelsAfterTheChat() {
        chat("past", "last", "fixed footer");
        assertEquals(Arrays.asList("new"), chat("last", "new", "fixed footer"));
        assertTrue(chat("unrelated", "fixed footer").isEmpty());
    }

    @Test public void newConversationAndLostOverlapAreBaselines() {
        chat("first");
        assertTrue(chat("other chat", "history").isEmpty());
        diff.clear();
        assertTrue(chat("history", "still old").isEmpty());
    }

    @Test public void ignoreScrollbackAndReturnToKnownBottom() {
        chat("three", "four");
        assertTrue(feed(true, true, "two", "three").isEmpty());
        assertTrue(chat("one", "two").isEmpty());
        assertTrue(chat("two", "three").isEmpty());
        assertTrue(chat("three", "four").isEmpty());
        assertEquals(Arrays.asList("five"), chat("four", "five"));
    }

    @Test public void languageCodesAndScripts() {
        assertEquals(33, Settings.CODES.length);
        assertEquals(Settings.CODES.length, Settings.NAMES.length);
        assertEquals(33, Arrays.stream(Settings.CODES).distinct().count());
        assertFalse(MessageDelta.isTranslatable("123💬", "eng_Latn"));
        assertFalse(MessageDelta.isTranslatable("https://example.com", "eng_Latn"));
        assertTrue(MessageDelta.isTranslatable("ありがとう", "jpn_Jpan"));
        assertTrue(MessageDelta.isTranslatable("你好👋", "zho_Hans"));
        assertFalse(MessageDelta.isTranslatable("hello", "zho_Hans"));
    }
}
