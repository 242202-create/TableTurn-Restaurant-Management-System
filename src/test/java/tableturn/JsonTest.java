package tableturn;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class JsonTest {
    @Test
    public void parse_validObject_roundTrips() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("name", "TableTurn");
        input.put("tables", 10.0);

        Object parsed = Json.parse(Json.stringify(input));
        assertTrue(parsed instanceof Map);
        assertEquals("TableTurn", ((Map<?, ?>) parsed).get("name"));
    }

    @Test
    public void parse_invalidJson_throws() {
        try {
            Json.parse("{");
            fail("Expected invalid JSON exception");
        } catch (RuntimeException expected) {
            assertTrue(expected instanceof IllegalArgumentException
                    || expected instanceof IndexOutOfBoundsException);
        }
    }

    @Test
    public void number_finiteOrInvalid_returnsValueOrNaN() {
        assertEquals(12.5, Json.n("12.5"), 0.0001);
        assertTrue(Double.isNaN(Json.n("not-a-number")));
    }
}
