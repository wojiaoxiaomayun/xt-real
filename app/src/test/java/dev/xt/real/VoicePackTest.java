package dev.xt.real;

import static org.junit.Assert.*;

import android.content.Context;
import android.net.Uri;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class VoicePackTest {
    @Test public void invalidArchiveCannotReplaceTranslationOrOtherVoice() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        File model = ModelFile.file(c);
        assertTrue(model.createNewFile());
        ServiceFlowTest.mockEnglish(c);
        File file = new File(c.getCacheDir(), "bad.zip");
        try {
            for (String name : List.of("../config.json", "model.q8.gguf", "phonon_manifest.json", "config.json")) {
                try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file.toPath()))) {
                    out.putNextEntry(new ZipEntry(name));
                    out.write(new byte[5000]);
                }
                assertThrows(IOException.class, () -> VoicePack.FULL.install(c, List.of(Uri.fromFile(file)), i -> {}));
                assertFalse(VoicePack.FULL.ready(c));
                assertFalse(new File(VoicePack.FULL.dir(c) + ".part").exists());
                assertFalse(new File(c.getNoBackupFilesDir(), "config.json").exists());
                assertTrue(VoicePack.LIGHT.ready(c));
                assertTrue(model.isFile());
            }
        } finally {
            VoicePack.LIGHT.remove(c);
            model.delete();
            file.delete();
        }
    }

    @Test public void zipChecksFixedFilenamesAndHashes() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        String[] names = {"config.json","tokenizer.json","default-voice.safetensors","model.q8.gguf"};
        String sha = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";
        String git = "b6fc4c620b67d95f953a5c1c1230aaab5db5a1b0";
        String[] meta = {"english","rev","5",git,"5",git,"5",sha,"5",sha};
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : names) {
                zip.putNextEntry(new ZipEntry("phonon/" + name));
                zip.write("hello".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            }
        }
        File dir = VoicePack.LIGHT.dir(c);
        assertTrue(dir.mkdir());
        try {
            VoicePack.unpack(new ByteArrayInputStream(bytes.toByteArray()), dir, meta, i -> {});
            VoicePack.verify(dir, meta);
            assertTrue(VoicePack.LIGHT.ready(c));
            Files.write(new File(dir, names[3]).toPath(), new byte[5]);
            assertThrows(IOException.class, () -> VoicePack.verify(dir, meta));
        } finally { VoicePack.LIGHT.remove(c); }
    }

    @Test public void phrasesKeepWordsTogetherAndHandleLongLines() {
        String sentence = "A little coffee tomorrow. ".repeat(23).trim();
        List<String> chunks = Speech.phrases(sentence);
        assertEquals(sentence, String.join(" ", chunks));
        assertTrue(chunks.stream().allMatch(line -> line.length() <= 220));
        assertTrue(Speech.phrases(" \n ").isEmpty());
        String longText = "a".repeat(219) + "😀" + "a".repeat(400);
        assertEquals(longText, String.join("", Speech.phrases(longText)));
    }

    @Test public void languageCatalogAndSpeakerImportsAreScoped() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        java.util.Set<String> languages = new java.util.HashSet<>();
        for (VoicePack pack : VoicePack.values()) {
            languages.add(pack.lang);
            assertEquals(pack, java.util.Arrays.stream(VoicePack.values()).filter(p -> p.id.equals(pack.id))
                    .findFirst().orElseThrow());
            assertFalse(pack.example.isEmpty());
        }
        assertEquals(15, languages.size());
        assertEquals("0.5×", Speaker.rateLabel(5));
        assertEquals("2.0×", Speaker.rateLabel(20));
        File wrong = new File(c.getCacheDir(), "unknown.safetensors");
        Files.write(wrong.toPath(), new byte[256136]);
        assertThrows(IOException.class, () -> Speaker.install(c, List.of(Uri.fromFile(wrong))));
        assertEquals(1, Speaker.available(c, VoicePack.LIGHT).size());
    }
}
