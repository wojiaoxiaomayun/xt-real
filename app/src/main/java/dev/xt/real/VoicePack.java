package dev.xt.real;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** One native checkpoint per language, with a second, lighter option for English. */
enum VoicePack {
    LIGHT("31m-en", R.string.lang_en, "Would you like to grab a coffee tomorrow?"),
    FULL("40m-en", R.string.lang_en, LIGHT.example),
    JA("40m-ja", R.string.lang_ja, "明日、一緒にコーヒーを飲みませんか？"),
    KO("40m-ko", R.string.lang_ko, "내일 같이 커피 한잔하실래요?"),
    FR("40m-fr", R.string.lang_fr, "On prend un café ensemble demain ?"),
    DE("40m-de", R.string.lang_de, "Hast du morgen Zeit für einen Kaffee?"),
    ES("40m-es", R.string.lang_es, "¿Te apetece tomar un café mañana?"),
    PT("40m-pt", R.string.lang_pt, "Vamos tomar um café amanhã?"),
    IT("40m-it", R.string.lang_it, "Ti va di prendere un caffè domani?"),
    NL("40m-nl", R.string.lang_nl, "Zullen we morgen samen koffie drinken?"),
    PL("40m-pl", R.string.lang_pl, "Masz ochotę na kawę jutro?"),
    SV("40m-sv", R.string.lang_sv, "Vill du ta en fika i morgon?"),
    NO("40m-no", R.string.lang_no, "Har du lyst til å ta en kaffe i morgen?"),
    FI("40m-fi", R.string.lang_fi, "Lähdetkö huomenna kahville?"),
    AR("40m-ar", R.string.lang_ar, "هل تود شرب القهوة معي غدًا؟"),
    HI("40m-hi", R.string.lang_hi, "क्या आप कल मेरे साथ कॉफ़ी पीना चाहेंगे?");

    static final String EXAMPLE = LIGHT.example;
    private static final String[] FILES = {"config.json", "tokenizer.json", "default-voice.safetensors", "model.q8.gguf"};
    final String id, label, lang, example;
    final int language, detail;

    VoicePack(String id, int language, String example) {
        this.id = id;
        this.language = language;
        this.example = example;
        lang = id.substring(4);
        boolean light = id.startsWith("31m");
        label = light ? "Phonon 31M" : "Phonon 40M";
        detail = light ? R.string.light_size : R.string.full_size;
    }

    String url() { return "https://huggingface.co/gradium/phonon-" + id + "/tree/main"; }
    File dir(Context c) { return new File(c.getNoBackupFilesDir(), "phonon-" + id); }
    boolean ready(Context c) {
        File root = dir(c);
        for (String name : FILES) if (!new File(root, name).isFile()) return false;
        return true;
    }

    static VoicePack current(Context c) {
        String id = c.getSharedPreferences("translator", Context.MODE_PRIVATE).getString(Settings.VOICE, "");
        for (VoicePack voice : values()) if (voice.id.equals(id)) return voice;
        return LIGHT;
    }

    void remove(Context c) throws IOException {
        File root = dir(c);
        for (String name : FILES) Files.deleteIfExists(new File(root, name).toPath());
        Files.deleteIfExists(root.toPath());
    }

    private String[] manifest(Context c) throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                c.getAssets().open("phonon-models.txt"), StandardCharsets.US_ASCII))) {
            for (String line; (line = in.readLine()) != null; )
                if (line.startsWith(id + " ")) return line.split(" ");
        }
        throw new IOException("未找到模型清单");
    }

    // On disk files have only fixed names. An interrupted update cannot replace an installed pack.
    void install(Context c, List<Uri> sources, IntConsumer progress) throws IOException {
        if (ready(c)) return;
        File dest = dir(c);
        File temp = new File(dest.getPath() + ".part");
        if (!temp.isDirectory() && !temp.mkdir()) throw new IOException("无法创建模型目录");
        try {
            for (String name : FILES) Files.deleteIfExists(new File(temp, name).toPath());
            String[] meta = manifest(c);
            if (sources.size() == 1) {
                try (InputStream in = open(c, sources.get(0))) { unpack(in, temp, meta, progress); }
            } else if (sources.size() == FILES.length) {
                for (Uri uri : sources) {
                    try (InputStream in = open(c, uri)) {
                        // Downloads may have a suffix such as " (1)". Match by content instead.
                        File part = new File(temp, "incoming");
                        copy(in, part, Integer.parseInt(meta[8]), progress);
                        int index = -1;
                        for (int i = 0; i < FILES.length; i++)
                            if (part.length() == Integer.parseInt(meta[2 + i * 2])) index = i;
                        if (index < 0) throw invalid();
                        File target = new File(temp, FILES[index]);
                        if (target.exists()) throw invalid();
                        Files.move(part.toPath(), target.toPath());
                    }
                }
            } else throw invalid();
            verify(temp, meta);
            Files.move(temp.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            for (String name : FILES) Files.deleteIfExists(new File(temp, name).toPath());
            Files.deleteIfExists(new File(temp, "incoming").toPath());
            Files.deleteIfExists(temp.toPath());
        }
    }

    static InputStream open(Context c, Uri uri) throws IOException {
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("无法打开文件");
        return new BufferedInputStream(in);
    }

    static void unpack(InputStream input, File dir, String[] meta, IntConsumer progress) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(input)) {
            int count = 0;
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String path = entry.getName().replace('\\', '/');
                if (++count > 12 || path.startsWith("/") || path.contains("../")) throw invalid();
                if (entry.isDirectory()) {
                    if (zip.read() != -1) throw invalid();
                    continue;
                }
                int index = Arrays.asList(FILES).indexOf(path.substring(path.lastIndexOf('/') + 1));
                if (index < 0) throw invalid();
                File target = new File(dir, FILES[index]);
                if (target.exists()) throw invalid();
                copy(zip, target, Integer.parseInt(meta[2 + index * 2]), progress);
            }
        }
    }

    private static void copy(InputStream in, File out, int limit, IntConsumer progress) throws IOException {
        byte[] buf = new byte[128 * 1024];
        int size = 0, last = 0;
        try (FileOutputStream stream = new FileOutputStream(out)) {
            for (int n; (n = in.read(buf)) != -1; ) {
                size += n;
                if (size > limit) throw invalid();
                stream.write(buf, 0, n);
                int next = Math.min(94, (int)(size * 94L / limit));
                if (limit > 1_000_000 && next > last) progress.accept(last = next);
            }
            stream.getFD().sync();
        }
    }

    static void verify(File dir, String[] meta) throws IOException {
        for (int i = 0; i < FILES.length; i++) {
            File file = new File(dir, FILES[i]);
            if (file.length() != Integer.parseInt(meta[2 + 2 * i])) throw invalid();
            String expected = meta[3 + 2 * i];
            // HF publishes Git blob IDs for JSON and SHA-256 for the two LFS files.
            boolean git = expected.length() == 40;
            try (InputStream in = Files.newInputStream(file.toPath())) {
                MessageDigest digest = MessageDigest.getInstance(git ? "SHA-1" : "SHA-256");
                if (git) digest.update(("blob " + file.length() + "\0").getBytes(StandardCharsets.US_ASCII));
                byte[] buf = new byte[128 * 1024];
                for (int n; (n = in.read(buf)) != -1; ) digest.update(buf, 0, n);
                StringBuilder actual = new StringBuilder();
                for (byte b : digest.digest()) actual.append(String.format("%02x", b & 255));
                if (!expected.contentEquals(actual)) throw invalid();
            } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        }
    }

    private static IOException invalid() { return new IOException("请核对语言包版本和四个文件"); }
}
