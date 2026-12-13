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
 * Verifies that public source declarations have Javadoc evidence.
 */
public class PublicApiDocumentationTest {
    private static final Pattern PUBLIC_DECLARATION = Pattern.compile(
            "(?m)^\\s*public\\s+(?!class\\s|interface\\s|record\\s|enum\\s)"
                    + "(?:static\\s+|synchronized\\s+|final\\s+)*"
                    + "[A-Za-z0-9_<>, ?\\[\\]]+\\s+[A-Za-z0-9_]+\\s*\\([^;]*\\)\\s*\\{");

    @Test
    public void publicMethods_allSources_haveJavadoc() throws Exception {
        Path sourceRoot = Path.of("src", "main", "java", "tableturn");
        List<String> missing = new ArrayList<>();
        try (var paths = Files.list(sourceRoot)) {
            for (Path path : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String source = Files.readString(path);
                Matcher matcher = PUBLIC_DECLARATION.matcher(source);
                while (matcher.find()) {
                    String before = source.substring(0, matcher.start());
                    int lastClose = before.lastIndexOf('}');
                    int lastComment = before.lastIndexOf("*/");
                    if (lastComment < lastClose) {
                        missing.add(path.getFileName() + ": " + matcher.group().trim());
                    }
                }
            }
        }
        assertTrue("Missing public method Javadoc:\n" + String.join("\n", missing),
                missing.isEmpty());
    }
}
