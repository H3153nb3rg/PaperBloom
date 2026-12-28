import java.util.*;

/** Minimal JSON reader/writer, enough for the parameter sidecars. */
public class Json {

  public static String write(Object o) {
    StringBuilder sb = new StringBuilder();
    write(sb, o, "");
    return sb.append('\n').toString();
  }

  private static void write(StringBuilder sb, Object o, String indent) {
    if (o instanceof Map) {
      String in = indent + "  ";
      sb.append("{");
      String sep = "\n";
      for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
        sb.append(sep).append(in);
        string(sb, e.getKey().toString());
        sb.append(": ");
        write(sb, e.getValue(), in);
        sep = ",\n";
      }
      sb.append("\n").append(indent).append("}");
    } else if (o instanceof List) {
      sb.append("[");
      String sep = "";
      for (Object v : (List<?>) o) { sb.append(sep); write(sb, v, indent); sep = ", "; }
      sb.append("]");
    } else if (o instanceof Double || o instanceof Float) {
      sb.append(((Number) o).doubleValue());         // full precision, so sidecars reproduce exactly
    } else if (o == null || o instanceof Number || o instanceof Boolean) {
      sb.append(o);
    } else string(sb, o.toString());
  }

  private static void string(StringBuilder sb, String s) {
    sb.append('"');
    for (char c : s.toCharArray()) {
      if (c == '"' || c == '\\') sb.append('\\').append(c);
      else if (c < 32) sb.append(String.format("\\u%04x", (int) c));
      else sb.append(c);
    }
    sb.append('"');
  }

  public static Object parse(String s) {
    Json j = new Json(s);
    Object o = j.value();
    j.ws();
    if (j.p != s.length()) throw j.error();
    return o;
  }

  private final String s;
  private int p;
  private Json(String s) { this.s = s; }

  private IllegalArgumentException error() { return new IllegalArgumentException("Invalid JSON at position " + p); }
  private void ws() { while (p < s.length() && (Character.isWhitespace(s.charAt(p)) || s.charAt(p) == '\uFEFF')) p++; }
  private char peek() { ws(); if (p >= s.length()) throw error(); return s.charAt(p); }
  private void expect(char c) { if (peek() != c) throw error(); p++; }

  private Object value() {
    char c = peek();
    if (c == '{') {
      p++;
      LinkedHashMap<String, Object> m = new LinkedHashMap<>();
      if (peek() == '}') { p++; return m; }
      while (true) {
        peek();
        String k = str();
        expect(':');
        m.put(k, value());
        if (peek() == ',') { p++; continue; }
        expect('}');
        return m;
      }
    }
    if (c == '[') {
      p++;
      ArrayList<Object> l = new ArrayList<>();
      if (peek() == ']') { p++; return l; }
      while (true) {
        l.add(value());
        if (peek() == ',') { p++; continue; }
        expect(']');
        return l;
      }
    }
    if (c == '"') return str();
    int a = p;
    while (p < s.length() && "+-.eE0123456789truefalsn".indexOf(s.charAt(p)) >= 0) p++;
    String t = s.substring(a, p);
    if (t.equals("true")) return true;
    if (t.equals("false")) return false;
    if (t.equals("null")) return null;
    try { return Double.valueOf(t); } catch (NumberFormatException e) { throw error(); }
  }

  private String str() {
    expect('"');
    StringBuilder sb = new StringBuilder();
    while (true) {
      if (p >= s.length()) throw error();
      char c = s.charAt(p++);
      if (c == '"') return sb.toString();
      if (c != '\\') { sb.append(c); continue; }
      if (p >= s.length()) throw error();
      c = s.charAt(p++);
      if (c == 'u') {
        if (p + 4 > s.length()) throw error();
        sb.append((char) Integer.parseInt(s.substring(p, p + 4), 16));
        p += 4;
      } else sb.append(c == 'n' ? '\n' : c == 't' ? '\t' : c == 'r' ? '\r' : c);
    }
  }
}
