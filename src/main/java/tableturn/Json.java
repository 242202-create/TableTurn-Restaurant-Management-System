package tableturn;

import java.util.*;

/** Tiny JSON parser/writer (no external libraries needed). */
public final class Json {
    private Json() {}

    /**
     * Parses one complete JSON value.
     *
     * @param s JSON text
     * @return parsed Java value
     * @throws IllegalArgumentException when the text is malformed or has trailing data
     */
    public static Object parse(String s) {
        P p = new P(s);
        Object v = p.value();
        p.ws();
        if (p.i != s.length()) throw new IllegalArgumentException("Extra data");
        return v;
    }

    // ---------- helpers to read values safely ----------
    /**
     * Converts a value to text, using an empty string for {@code null}.
     *
     * @param o value to convert
     * @return text representation
     */
    public static String s(Object o) { return o == null ? "" : o.toString(); }

    /**
     * Converts a value to a finite number or returns NaN when conversion fails.
     *
     * @param o value to convert
     * @return parsed finite number, or NaN if invalid
     */
    public static double n(Object o) {
        double d;
        if (o instanceof Number) d = ((Number) o).doubleValue();
        else {
            try { d = Double.parseDouble(s(o).trim()); } catch (Exception e) { return Double.NaN; }
        }
        return Double.isFinite(d) ? d : Double.NaN;
    }

    /**
     * Converts a number to a finite value, using zero for invalid input.
     *
     * @param o value to convert
     * @return finite number or zero
     */
    public static double n0(Object o) { double d = n(o); return Double.isNaN(d) ? 0 : d; }

    /**
     * Converts booleans and textual "true" values to a boolean.
     *
     * @param o value to convert
     * @return true only when the value is boolean true or textual "true"
     */
    public static boolean b(Object o) {
        return o instanceof Boolean ? (Boolean) o : "true".equalsIgnoreCase(s(o));
    }

    // ---------- parser ----------
    private static final class P {
        final String s; int i;
        P(String s) { this.s = s; }

        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        Object value() {
            ws();
            char c = s.charAt(i);
            if (c == '{') {
                i++;
                Map<String, Object> m = new LinkedHashMap<>();
                ws();
                if (s.charAt(i) == '}') { i++; return m; }
                while (true) {
                    ws();
                    String k = str();
                    ws();
                    if (s.charAt(i++) != ':') throw new IllegalArgumentException("Expected :");
                    m.put(k, value());
                    ws();
                    char d = s.charAt(i++);
                    if (d == '}') break;
                    if (d != ',') throw new IllegalArgumentException("Expected ,");
                }
                return m;
            }
            if (c == '[') {
                i++;
                List<Object> l = new ArrayList<>();
                ws();
                if (s.charAt(i) == ']') { i++; return l; }
                while (true) {
                    l.add(value());
                    ws();
                    char d = s.charAt(i++);
                    if (d == ']') break;
                    if (d != ',') throw new IllegalArgumentException("Expected ,");
                }
                return l;
            }
            if (c == '"') return str();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int st = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (st == i) throw new IllegalArgumentException("Bad JSON");
            return Double.parseDouble(s.substring(st, i));
        }

        String str() {
            if (s.charAt(i) != '"') throw new IllegalArgumentException("Expected string");
            i++;
            StringBuilder b = new StringBuilder();
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') break;
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n': b.append('\n'); break;
                        case 't': b.append('\t'); break;
                        case 'r': b.append('\r'); break;
                        case 'b': b.append('\b'); break;
                        case 'f': b.append('\f'); break;
                        case 'u': b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; break;
                        default: b.append(e);
                    }
                } else b.append(c);
            }
            return b.toString();
        }
    }

    // ---------- writer ----------
    /**
     * Encodes supported Java values as JSON.
     *
     * @param o value to encode
     * @return JSON text
     */
    public static String stringify(Object o) {
        StringBuilder b = new StringBuilder();
        w(o, b);
        return b.toString();
    }

    private static void w(Object o, StringBuilder b) {
        if (o == null) b.append("null");
        else if (o instanceof String) q((String) o, b);
        else if (o instanceof Boolean) b.append(o);
        else if (o instanceof Number) {
            double d = ((Number) o).doubleValue();
            if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d); else b.append(d);
        } else if (o instanceof Map) {
            b.append('{');
            boolean f = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
                if (!f) b.append(',');
                f = false;
                q(String.valueOf(e.getKey()), b);
                b.append(':');
                w(e.getValue(), b);
            }
            b.append('}');
        } else if (o instanceof Collection) {
            b.append('[');
            boolean f = true;
            for (Object x : (Collection<?>) o) {
                if (!f) b.append(',');
                f = false;
                w(x, b);
            }
            b.append(']');
        } else q(o.toString(), b);
    }

    private static void q(String s, StringBuilder b) {
        b.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c);
            }
        }
        b.append('"');
    }
}
