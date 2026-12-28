import java.util.*;

/**
 * Color roles plus smooth tonal ramps. All generation happens in OKLCH, so
 * lightness and chroma stay perceptually even across different hues.
 */
public class Palette {
  // Color roles
  public static final int MAIN = 0, ACCENT_A = 1, ACCENT_B = 2, LIGHT = 3, NEUTRAL = 4, INK = 5;
  public static final String[] ROLES = {"main", "accentA", "accentB", "light", "neutral", "ink"};
  public static final int STEPS = 256;

  public static final String[] HARMONIES = {
    "Monochrome", "Analogous", "Complementary", "Split complementary", "Triadic", "Tetradic"};
  public static final String GENERATED = "Generated from base color";

  private static final Object[][] PRESETS = {
    // name, main, accentA, accentB, light, neutral, ink
    {"Coral & Slate",   0x456A92, 0xDF5F50, 0xDFA052, 0xF0DDB8, 0x8E9A98, 0x0D0D0F},
    {"Badlands",        0x8A4B38, 0xD9824A, 0xE3B667, 0xF3E3C6, 0x8C8579, 0x17100E},
    {"Vienna 1900",     0x2F6B5E, 0xC79A3A, 0x9C3B34, 0xF2E6C9, 0x86907F, 0x10120F},
    {"Glacier",         0x3E7FA3, 0x7FC1C4, 0xD98C6B, 0xEEF1EA, 0x8FA0AB, 0x0B1218},
    {"Desert Dusk",     0x5B4B8A, 0xE0705A, 0xF0AE6A, 0xF7E2CC, 0x9A8C9B, 0x120E1C},
    {"Moss & Rust",     0x5E7345, 0xB9502F, 0xD6A548, 0xEFE6CB, 0x8D8E7C, 0x10120C},
    {"Porcelain",       0x2B4C9B, 0x6F93CF, 0xB9A077, 0xF4F1E8, 0x9AA5B5, 0x0C1022},
    {"Copper Patina",   0x3F8C83, 0xC26E45, 0xE2B184, 0xF1E7D6, 0x7F9490, 0x0D1413},
    {"Plum & Saffron",  0x7A3B63, 0xE8A62E, 0xD9594C, 0xF6E6C8, 0x978B94, 0x150C13},
    {"Graphite & Red",  0x5F666E, 0xC93A34, 0xA8ADB2, 0xEEEBE4, 0x858A8E, 0x0E0E0F},
  };

  public static String[] names() {
    String[] n = new String[PRESETS.length + 1];
    for (int i = 0; i < PRESETS.length; i++) n[i] = (String) PRESETS[i][0];
    n[PRESETS.length] = GENERATED;
    return n;
  }

  /** Role colors after saturation and brightness, 0xRRGGBB. */
  public final int[] colors = new int[6];
  /** ramps[role][step * 3 + channel], sRGB 0..1, dark to light. */
  public final float[][] ramps = new float[6][STEPS * 3];

  public Palette(Params p) {
    int idx = p.i("palette");
    double[][] lch = new double[6][];
    if (idx < PRESETS.length)
      for (int i = 0; i < 6; i++) lch[i] = toLch((Integer) PRESETS[idx][i + 1]);
    else lch = generate(p.baseColor, p.i("harmony"), p.i("colorSeed"));

    double sat = p.get("saturation"), bri = p.get("brightness");
    for (int i = 0; i < 6; i++) {
      double l = Math.min(0.985, lch[i][0] * (i == INK ? 1 : bri)), c = lch[i][1] * sat, h = lch[i][2];
      colors[i] = toRgb(l, c, h);
      buildRamp(i, l, c, h);
    }
  }

  /** Derives all six roles from one base color. The seed adds small hue and tone shifts. */
  private static double[][] generate(int base, int harmony, int seed) {
    double[] b = toLch(base);
    Random r = new Random(seed * 7919L + 13);
    double l = b[0], c = b[1], h = b[2];
    double[][] offsets = {{0, 0}, {32, -32}, {180, 205}, {150, 210}, {120, 240}, {180, 90}};
    double oa = offsets[harmony][0], ob = offsets[harmony][1];
    boolean swap = harmony != 2 && r.nextBoolean();
    double ja = harmony == 0 ? 0 : r.nextGaussian() * 6, jb = harmony == 0 ? 0 : r.nextGaussian() * 6;
    double ha = h + (swap ? ob : oa) + ja, hb = h + (swap ? oa : ob) + jb;
    double mainL = clamp(l, 0.38, 0.66);
    // A gray base stays gray: accents never get chroma the base does not have.
    double ca = Math.min(0.17, c * 1.35), cb = Math.min(0.14, c * 1.1);
    double hl = harmony == 0 ? h : hb;
    return new double[][] {
      {mainL, c, h},
      {clamp(mainL + 0.10 + r.nextDouble() * 0.06, 0.5, 0.74), ca, ha},
      {clamp(mainL + 0.22 + r.nextDouble() * 0.06, 0.62, 0.84), cb, hb},
      {0.93, Math.min(0.045, c * 0.4), hl},
      {0.66, Math.min(0.02, c * 0.2), h},
      {0.15, Math.min(0.015, c * 0.15), h}};
  }

  private void buildRamp(int role, double l, double c, double h) {
    double lo = role == LIGHT ? l * 0.72 : role == INK ? l * 0.6 : l * 0.42;
    double hi = role == LIGHT ? Math.min(0.985, l + 0.04) : role == INK ? l + 0.32 : Math.min(0.95, l + 0.27);
    for (int i = 0; i < STEPS; i++) {
      double t = i / (STEPS - 1.0);
      double ll = t < 0.5 ? lo + (l - lo) * t * 2 : l + (hi - l) * (t * 2 - 1);
      double cc = t < 0.5 ? c * (0.65 + 0.7 * t) : c * (1 - 0.45 * (t * 2 - 1));
      if (role == LIGHT && t < 0.5) cc = c * (1 + 0.9 * (1 - 2 * t));
      double[] rgb = toRgbF(ll, cc, h);
      for (int k = 0; k < 3; k++) ramps[role][i * 3 + k] = (float) rgb[k];
    }
  }

  public Map<String, Object> toMap() {
    LinkedHashMap<String, Object> m = new LinkedHashMap<>();
    for (int i = 0; i < 6; i++) m.put(ROLES[i], hex(colors[i]));
    return m;
  }

  // ---- color math --------------------------------------------------------------

  public static String hex(int rgb) { return String.format("#%06X", rgb & 0xFFFFFF); }

  private static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }
  private static double toLinear(double v) { return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }
  private static double toGamma(double v) { return v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - 0.055; }

  /** sRGB to OKLCH {L, C, h in degrees}. */
  static double[] toLch(int rgb) {
    double r = toLinear((rgb >> 16 & 255) / 255.0), g = toLinear((rgb >> 8 & 255) / 255.0), b = toLinear((rgb & 255) / 255.0);
    double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
    double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
    double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
    double L = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s;
    double A = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s;
    double B = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s;
    return new double[] {L, Math.hypot(A, B), Math.toDegrees(Math.atan2(B, A))};
  }

  private static double[] lchToLinear(double L, double C, double h) {
    double a = C * Math.cos(Math.toRadians(h)), b = C * Math.sin(Math.toRadians(h));
    double l = Math.pow(L + 0.3963377774 * a + 0.2158037573 * b, 3);
    double m = Math.pow(L - 0.1055613458 * a - 0.0638541728 * b, 3);
    double s = Math.pow(L - 0.0894841775 * a - 1.2914855480 * b, 3);
    return new double[] {
      4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
      -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
      -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s};
  }

  /** OKLCH to sRGB 0..1. Out-of-gamut colors lose chroma, never hue or lightness. */
  static double[] toRgbF(double L, double C, double h) {
    double lo = 0, hi = C;
    if (!inGamut(lchToLinear(L, C, h))) {
      for (int i = 0; i < 18; i++) {
        double mid = (lo + hi) / 2;
        if (inGamut(lchToLinear(L, mid, h))) lo = mid; else hi = mid;
      }
      C = lo;
    }
    double[] rgb = lchToLinear(L, C, h);
    for (int i = 0; i < 3; i++) rgb[i] = toGamma(clamp(rgb[i], 0, 1));
    return rgb;
  }

  private static boolean inGamut(double[] v) {
    for (double x : v) if (x < -1e-4 || x > 1.0001) return false;
    return true;
  }

  static int toRgb(double L, double C, double h) {
    double[] v = toRgbF(L, C, h);
    return (int) Math.round(v[0] * 255) << 16 | (int) Math.round(v[1] * 255) << 8 | (int) Math.round(v[2] * 255);
  }
}
