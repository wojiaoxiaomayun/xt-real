package dev.xt.real;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Voices are optional, verified Gradium files, shared by checkpoints of the same language. */
final class Speaker {
    static final Speaker DEFAULT = new Speaker("", "", "", "", "", "");
    static final String RATE = "speech_rate";
    private static List<Speaker> catalog;
    final String lang, name, id, hash;
    private final int accent, gender;

    private Speaker(String lang, String region, String name, String gender, String id, String hash) {
        this.lang = lang;
        this.name = name;
        this.id = id;
        this.hash = hash;
        this.gender = gender.equals("female") ? R.string.female : R.string.male;
        accent = switch (region) {
            case "en-us" -> R.string.accent_us;
            case "en-gb" -> R.string.accent_uk;
            case "es-mx" -> R.string.accent_mx;
            case "es-es" -> R.string.accent_es;
            default -> 0;
        };
    }

    String displayName(Context c) {
        return this == DEFAULT ? c.getString(R.string.default_voice) : name;
    }

    String detail(Context c) {
        if (this == DEFAULT) return c.getString(R.string.included_voice);
        return (accent == 0 ? "" : c.getString(accent) + " · ") + c.getString(gender);
    }

    File file(Context c) { return new File(c.getNoBackupFilesDir(), "speaker-" + id + ".safetensors"); }

    static String key(VoicePack voice) { return "speaker_" + voice.lang; }

    static int rate(Context c) {
        int speed = c.getSharedPreferences("translator", Context.MODE_PRIVATE).getInt(RATE, 10);
        return Math.max(5, Math.min(20, speed));
    }

    static String rateLabel(int speed) { return speed / 10 + "." + speed % 10 + "×"; }

    static Speaker selected(Context c, VoicePack voice) {
        String id = c.getSharedPreferences("translator", Context.MODE_PRIVATE).getString(key(voice), "");
        if (!id.isEmpty()) for (Speaker s : catalog(c))
            if (s.id.equals(id) && s.lang.equals(voice.lang) && s.file(c).isFile()) return s;
        return DEFAULT;
    }

    static List<Speaker> available(Context c, VoicePack voice) {
        List<Speaker> options = new ArrayList<>();
        options.add(DEFAULT);
        for (Speaker s : catalog(c)) if (s.lang.equals(voice.lang) && s.file(c).isFile()) options.add(s);
        return options;
    }

    private static synchronized List<Speaker> catalog(Context c) {
        if (catalog != null) return catalog;
        List<Speaker> items = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                c.getAssets().open("phonon-speakers.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] f = line.split("\t");
                items.add(new Speaker(f[0], f[1], f[2], f[3], f[4], f[5]));
            }
        } catch (IOException missing) { return items; }
        catalog = items;
        return items;
    }

    static List<Speaker> install(Context c, List<Uri> sources) throws IOException {
        Map<String, Speaker> known = new HashMap<>();
        for (Speaker s : catalog(c)) known.put(s.hash, s);
        Map<Speaker, File> pending = new HashMap<>();
        try {
            if (sources.size() > known.size()) throw invalid();
            for (Uri uri : sources) {
                try (InputStream in = VoicePack.open(c, uri)) {
                    in.mark(4);
                    boolean archive = in.read() == 'P' && in.read() == 'K';
                    in.reset();
                    if (archive) {
                        try (ZipInputStream zip = new ZipInputStream(in)) {
                            int entries = 0;
                            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                                if (++entries > known.size() + 2) throw invalid();
                                if (entry.isDirectory()) {
                                    if (zip.read() != -1) throw invalid();
                                } else stage(c, zip, known, pending);
                            }
                        }
                    } else stage(c, in, known, pending);
                }
            }
            if (pending.isEmpty()) throw invalid();
            for (Map.Entry<Speaker, File> it : pending.entrySet())
                Files.move(it.getValue().toPath(), it.getKey().file(c).toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return new ArrayList<>(pending.keySet());
        } finally {
            for (File file : pending.values()) Files.deleteIfExists(file.toPath());
        }
    }

    private static void stage(Context c, InputStream in, Map<String, Speaker> known,
                              Map<Speaker, File> pending) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        for (int n; (n = in.read(buffer)) != -1; ) {
            if (data.size() + n > 256136) throw invalid();
            data.write(buffer, 0, n);
        }
        byte[] bytes = data.toByteArray();
        try {
            StringBuilder hash = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes))
                hash.append(String.format("%02x", b & 255));
            Speaker speaker = known.get(hash.toString());
            if (speaker == null || pending.containsKey(speaker)) throw invalid();
            File part = new File(speaker.file(c).getPath() + ".part");
            pending.put(speaker, part);
            Files.write(part.toPath(), bytes);
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static IOException invalid() { return new IOException("请选择官方音色文件"); }
}
