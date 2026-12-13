package tableturn;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * Prevents logging/debugging artifacts and unfinished source markers.
 */
public class SourceHygieneTest {
    @Test
    public void productionSourcesContainNoDebugOrUnfinishedMarkers() throws Exception {
        Path sourceRoot = Path.of("src", "main", "java");
        List<String> violations = new ArrayList<>();
        try (var paths = Files.walk(sourceRoot)) {
            for (Path path : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String source = Files.readString(path);
                if (source.contains("System.out.print")) {
                    violations.add(path + ": application stdout logging");
                }
                if (source.contains("TODO") || source.contains("FIXME")) {
                    violations.add(path + ": unfinished marker");
                }
            }
        }
        assertTrue("Source hygiene violations:\n" + String.join("\n", violations),
                violations.isEmpty());
    }
}
