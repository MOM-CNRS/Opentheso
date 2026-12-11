package fr.cnrs.opentheso.concept.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Vue Tableau : filtres et export sont calculés dans le navigateur ({@code table.js}).
 * Les tests de ce script sont dans {@code src/test/js} ; sans Node.js, ils sont ignorés.
 */
class TableViewScriptTest {

    private static final Path JS = Path.of("src/main/resources/META-INF/resources/resources/js/table.js");
    private static final Path SIDEBAR = Path.of("src/main/resources/META-INF/resources/includes/sidebar.xhtml");

    @Test
    void filtersAndViewExport() throws Exception {
        assumeTrue(nodeAvailable(), "Node.js absent");
        Process process = new ProcessBuilder("node", "src/test/js/table-view.test.js").redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertTrue(process.waitFor(60, TimeUnit.SECONDS));
        assertEquals(0, process.exitValue(), output);
    }

    @Test
    void labelsExistInEveryLanguage() throws IOException {
        Set<String> keys = new TreeSet<>();
        collect(Files.readString(JS), "otT\\(\"(js\\.[\\w.]+)\"", keys);
        collect(Files.readString(SIDEBAR), "'(view\\.table\\.[\\w.]+)'", keys);
        for (String field : List.of("created", "modified")) {
            for (String bound : List.of("FromTo", "From", "To")) {
                keys.add("js.table.period." + field + bound);
            }
        }
        for (String lang : List.of("fr", "en", "de", "es", "ar")) {
            Properties labels = new Properties();
            try (var in = new InputStreamReader(Files.newInputStream(
                    Path.of("src/main/resources/language/site_" + lang + ".properties")), StandardCharsets.UTF_8)) {
                labels.load(in);
            }
            for (String key : keys) {
                assertTrue(!labels.getProperty(key, "").isBlank(), lang + " : " + key);
            }
        }
    }

    private static void collect(String source, String regex, Set<String> out) {
        Matcher matcher = Pattern.compile(regex).matcher(source);
        while (matcher.find()) {
            out.add(matcher.group(1));
        }
    }

    private static boolean nodeAvailable() {
        try {
            Process process = new ProcessBuilder("node", "--version").redirectErrorStream(true).start();
            process.getInputStream().readAllBytes();
            return process.waitFor() == 0;
        } catch (IOException ex) {
            return false;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
