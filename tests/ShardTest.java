package app.genrix.offline;

import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Run with JDK 17. Simulates resuming two fully transferred, unverified shards. */
public final class ShardTest {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("genrix-shards").toFile();
        String[] names = {"model-00001-of-00002.gguf", "model-00002-of-00002.gguf"};
        String[] hashes = new String[2];
        for (int i = 0; i < names.length; ++i) {
            byte[] bytes = new byte[100 + i];
            Files.write(new File(dir, names[i] + ".part").toPath(), bytes);
            hashes[i] = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        ModelPack pack = new ModelPack(dir, "https://huggingface.co/", names,
                new long[]{100,101}, hashes, false);
        if (pack.ready() || pack.progress() != 201) throw new AssertionError();
        pack.install((n, checking) -> {if (n != 201 || !checking) throw new AssertionError();});
        if (!pack.ready()) throw new AssertionError();
        pack.remove();
        if (pack.ready() || pack.progress() != 0 || !dir.delete()) throw new AssertionError();
        System.out.println("Multipart resume, checksums and removal passed");
    }
}
