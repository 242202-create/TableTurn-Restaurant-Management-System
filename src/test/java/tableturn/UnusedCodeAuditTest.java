package tableturn;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * Detects private methods that are never called from production source.
 */
public class UnusedCodeAuditTest {
    private static final Pattern PRIVATE_METHOD = Pattern.compile(
            "(?m)^\\s*private\\s+(?:static\\s+)?"
                    + "[A-Za-z0-9_<>, ?\\[\\]]+\\s+([A-Za-z0-9_]+)\\s*\\([^;]*\\)\\s*(?:\\{|throws)");

    @Test
    public void noPrivateMethod_allSources_isUnreferenced() throws Exception {
        List<String> unused = new ArrayList<>();
        try (var paths = Files.walk(Path.of("src", "main", "java"))) {
            for (Path path : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String source = Files.readString(path);
                Matcher matcher = PRIVATE_METHOD.matcher(source);
                while (matcher.find()) {
                    String name = matcher.group(1);
                    int references = count(source, name);
                    if (references <= 1) {
                        unused.add(path.getFileName() + ": " + name);
                    }
                }
            }
        }
        assertTrue("Unused private methods:\n" + String.join("\n", unused), unused.isEmpty());
    }

    private int count(String source, String name) {
        Matcher matcher = Pattern.compile(
                "(?:\\b" + Pattern.quote(name) + "\\s*\\(|::" + Pattern.quote(name) + "\\b)")
                .matcher(source);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}
