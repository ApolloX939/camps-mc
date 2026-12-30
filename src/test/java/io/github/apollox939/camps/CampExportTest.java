package io.github.apollox939.camps;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CampExportTest {
    @TempDir
    Path tmp;

    private static void writeCode(File dir, String code) throws IOException {
        dir.mkdirs();
        YamlConfiguration yml = new YamlConfiguration();
        Camp.create(7, UUID.randomUUID(), "Alice").save(yml);
        yml.save(new File(dir, code + ".yml"));
        Files.write(new File(dir, code + ".nbt").toPath(), new byte[] {1, 2, 3, 4});
        Files.writeString(new File(dir, code + ".entities.yml").toPath(), "entities: []\n");
    }

    @Test
    void anExportImportsAsANewCodeWithTheSameFiles() throws IOException {
        File here = tmp.resolve("here").toFile(), there = tmp.resolve("there").toFile();
        writeCode(here, "ABCD2345");
        File out = tmp.resolve("exports/ABCD-2345.camp").toFile();
        new CampCodes(here, null).export("ABCD2345", out);
        String code = new CampCodes(there, null).importFile(out);
        assertTrue(CampCodes.wellFormed(code));
        for (String ext : new String[] {".yml", ".nbt", ".entities.yml"}) {
            assertArrayEquals(Files.readAllBytes(new File(here, "ABCD2345" + ext).toPath()),
                    Files.readAllBytes(new File(there, code + ext).toPath()), ext);
        }
        assertNotEquals(code, new CampCodes(there, null).importFile(out));   // again: another code
    }

    @Test
    void anyOtherFileIsRefusedAndLeavesNothing() throws IOException {
        File there = tmp.resolve("there").toFile();
        File junk = tmp.resolve("junk.camp").toFile();
        Files.write(junk.toPath(), new byte[] {9, 9, 9});
        assertThrows(IOException.class, () -> new CampCodes(there, null).importFile(junk));
        String[] left = there.list();
        assertFalse(left != null && left.length > 0);
    }
}
