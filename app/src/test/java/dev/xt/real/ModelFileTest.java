package dev.xt.real;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import static org.junit.Assert.*;

public class ModelFileTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void invalidDownloadPreservesOldFileAndCleansStaging() throws Exception {
        File target = tmp.newFile("model.gguf");
        Files.write(target.toPath(), new byte[]{5});
        assertThrows(IOException.class, () -> ModelFile.install(
                new ByteArrayInputStream("incomplete".getBytes()), target, ModelFile.SHA256, x -> {}));
        assertArrayEquals(new byte[]{5}, Files.readAllBytes(target.toPath()));
        assertFalse(new File(target + ".part").exists());
    }

    @Test public void validChecksumCommitsFile() throws Exception {
        File target = tmp.newFile("model.gguf");
        ModelFile.install(new ByteArrayInputStream("abc".getBytes()), target,
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", x -> {});
        assertArrayEquals("abc".getBytes(), Files.readAllBytes(target.toPath()));
    }
}
