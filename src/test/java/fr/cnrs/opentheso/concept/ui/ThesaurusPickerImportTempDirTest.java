package fr.cnrs.opentheso.concept.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ThesaurusPickerImportTempDirTest {

    private final String originalTmp = System.getProperty("java.io.tmpdir");

    @TempDir
    Path tmp;

    @AfterEach
    void restoreTmp() {
        System.setProperty("java.io.tmpdir", originalTmp);
    }

    @Test
    void resolveUploadDir_usesTheSharedImportFolderWhenWritable() {
        System.setProperty("java.io.tmpdir", tmp.toString());

        Path dir = ThesaurusPickerImportBean.resolveUploadDir();

        assertEquals(tmp.resolve("opentheso-import"), dir);
        assertTrue(Files.isWritable(dir));
    }

    @Test
    void resolveUploadDir_fallsBackWhenTheSharedFolderBelongsToAnotherAccount() throws Exception {
        System.setProperty("java.io.tmpdir", tmp.toString());
        Path shared = Files.createDirectory(tmp.resolve("opentheso-import"));
        assumeTrue(Files.getFileStore(shared).supportsFileAttributeView("posix"));
        Files.setPosixFilePermissions(shared, PosixFilePermissions.fromString("r-xr-xr-x"));
        assumeTrue(!Files.isWritable(shared), "le compte de test peut écrire partout (root)");
        try {
            Path dir = ThesaurusPickerImportBean.resolveUploadDir();

            assertTrue(dir.getFileName().toString().startsWith("opentheso-import-"));
            assertTrue(Files.isWritable(dir));
            Files.createTempFile(dir, "picker-", null);
        } finally {
            Files.setPosixFilePermissions(shared, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }
}
