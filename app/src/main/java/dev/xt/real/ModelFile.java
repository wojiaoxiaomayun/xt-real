package dev.xt.real;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.IntConsumer;

final class ModelFile {
    static final String URL = "https://huggingface.co/voxnexusai/VoxNexus-MT-0.6B-GGUF";
    static final String NAME = "VoxNexus-MT-0.6B-Q4_0.gguf";
    static final String SHA256 = "8e5bb02399d158d5d4ddf0f9a705115b60d8c2af4f301de43d2bcea7e2b9cd97";

    static File file(Context context) { return new File(context.getNoBackupFilesDir(), NAME); }
    static boolean ready(Context context) { return file(context).isFile(); }

    static void install(InputStream in, File target, String checksum, IntConsumer progress) throws IOException {
        if (in == null) throw new IOException("无法打开文件");
        File tmp = new File(target.getPath() + ".part");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[512 * 1024];
                long total = 0;
                int n, previous = 0;
                while ((n = in.read(buffer)) >= 0) {
                    total += n;
                    if (total > 350L * 1024 * 1024) throw new IOException("文件过大");
                    digest.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                    int percent = Math.min(99, (int) (total * 100 / 362850000));
                    if (percent > previous) progress.accept(previous = percent);
                }
                out.getFD().sync();
            }
            StringBuilder actual = new StringBuilder();
            for (byte b : digest.digest()) actual.append(String.format("%02x", b & 255));
            if (!checksum.contentEquals(actual)) throw new IOException("文件校验失败");
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }
}
