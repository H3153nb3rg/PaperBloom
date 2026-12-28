import java.util.*;

/**
 * Central parameter registry. The definitions below drive the GUI, the JSON
 * sidecar and the renderer, so adding a parameter here is enough to expose it.
 */
public class Params {

  /** Definition of a single numeric or choice parameter. */
  public static class Def {
    public final String key, label, group;
    public final double min, max, def;
    public final boolean integer;
    public final String[] choices;     // null for numeric parameters
    public final boolean random;       // affected by "Randomize style"

    Def(String group, String key, String label, double min, double max, double def,
        boolean integer, String[] choices, boolean random) {
      this.group = group; this.key = key; this.label = label;
      this.min = min; this.max = max; this.def = def;
      this.integer = integer; this.choices = choices; this.random = random;
    }
  }

  public static final int MAX_SEED = 999999, MAX_ROSETTES = 6, MAX_WHEELS = 3;
  /** Parameters of this group have no widget of their own. */
  public static final String HIDDEN = "Placement";
  public static String rosetteKey(int i) { return "rosette" + (i + 1); }
  public static String wheelKey(int i) { return "wheel" + (i + 1); }
  public static final String[] FORMATS = {"A2", "A3+", "A3", "A4", "17 x 22 in", "Square 420 mm", "Custom"};
  private static final double[][] FORMAT_MM = {
    {420, 594}, {329, 483}, {297, 420}, {210, 297}, {431.8, 558.8}, {420, 420}, null};

  public static final LinkedHashMap<String, Def> DEFS = new LinkedHashMap<>();

  private static void num(String g, String k, String l, double lo, double hi, double d) {
    DEFS.put(k, new Def(g, k, l, lo, hi, d, false, null, true));
  }
  private static void fix(String g, String k, String l, double lo, double hi, double d, boolean integer) {
    DEFS.put(k, new Def(g, k, l, lo, hi, d, integer, null, false));
  }
  private static void cnt(String g, String k, String l, int lo, int hi, int d) {
    DEFS.put(k, new Def(g, k, l, lo, hi, d, true, null, true));
  }
  private static void pick(String g, String k, String l, String[] c, int d, boolean random) {
    DEFS.put(k, new Def(g, k, l, 0, c.length - 1, d, true, c, random));
  }

  static {
    String g = "Print";
    pick(g, "format", "Format", FORMATS, 0, false);
    pick(g, "orientation", "Orientation", new String[] {"Portrait", "Landscape"}, 0, false);
    fix(g, "customWidth", "Custom width (mm)", 50, 1200, 400, false);
    fix(g, "customHeight", "Custom height (mm)", 50, 1200, 500, false);
    fix(g, "dpi", "Resolution (dpi)", 72, 720, 360, true);
    fix(g, "margin", "White margin (mm)", 0, 60, 0, false);
    fix(g, "supersampling", "Export supersampling (n x n)", 1, 4, 2, true);
    pick(g, "tiffDepth", "TIFF bit depth", new String[] {"8 bit", "16 bit"}, 1, false);

    g = "Composition";
    fix(g, "seed", "Composition seed", 0, MAX_SEED, 4535, true);
    cnt(g, "rosettes", "Rosettes", 0, MAX_ROSETTES, 2);
    num(g, "rosetteSize", "Rosette size", 0.3, 1.8, 1.0);
    cnt(g, "wheels", "Wheels", 0, MAX_WHEELS, 1);
    num(g, "wheelSize", "Wheel size", 0.3, 1.8, 1.0);
    cnt(g, "ribbons", "Ribbon bundles (behind)", 0, 14, 7);
    cnt(g, "frontRibbons", "Crossing arcs (front)", 0, 4, 1);

    fix(g, "zoom", "Zoom", 0.25, 4, 1, false);
    fix(g, "panX", "Shift X (%)", -200, 200, 0, false);
    fix(g, "panY", "Shift Y (%)", -200, 200, 0, false);

    g = "Rosette";
    pick(g, "layout", "Scale layout", new String[] {"Golden angle", "Ring lattice"}, 1, true);
    cnt(g, "scales", "Scales around", 8, 48, 22);
    num(g, "scaleWidth", "Scale width", 0.7, 1.8, 1.25);
    num(g, "scaleSpacing", "Row spacing", 0.4, 1.4, 0.8);
    num(g, "pointedness", "Pointedness", 1.0, 2.2, 1.15);
    cnt(g, "scaleBands", "Contour bands", 2, 8, 5);
    num(g, "twist", "Spiral twist", -1.5, 1.5, 0.25);
    num(g, "eyeSize", "Eye size", 0.08, 0.6, 0.27);
    num(g, "accentShare", "Accent share", 0, 1, 0.24);

    g = "Wheel";
    num(g, "railWidth", "Rail width", 0.3, 2.5, 1.0);
    num(g, "panelWidth", "Panel band width", 0, 2.5, 1.0);
    cnt(g, "panels", "Panels around", 4, 40, 17);
    cnt(g, "swirlBands", "Swirl bands", 4, 28, 15);
    cnt(g, "swirlArms", "Swirl arms", 1, 4, 1);
    num(g, "swirlTightness", "Swirl tightness", 0.05, 1.5, 0.4);
    num(g, "swirlWarp", "Swirl warp", 0, 2, 0.8);
    num(g, "marble", "Marbled share", 0, 1, 0.3);

    g = "Ribbons";
    num(g, "ribbonWidth", "Ribbon width", 0.3, 2.5, 1.0);
    num(g, "ribbonCurve", "Ribbon curvature", 0, 2.5, 1.0);
    num(g, "ribSpacing", "Rib spacing", 0.4, 3, 1.0);
    num(g, "ribDepth", "Rib depth", 0, 1, 0.45);

    g = "Surface";
    num(g, "grooveSpacing", "Background groove spacing", 0.4, 3, 1.0);
    num(g, "grooveContrast", "Background groove contrast", 0, 1, 0.6);
    num(g, "grooveWarp", "Background groove warp", 0, 2, 0.8);
    num(g, "shadow", "Shadow strength", 0, 1, 0.65);
    num(g, "shadowSoft", "Shadow softness", 0.2, 3, 1.0);
    fix(g, "lightAngle", "Light from (degrees)", 0, 360, 125, false);
    num(g, "edge", "Edge darkness", 0, 1, 0.45);
    fix(g, "pigment", "Pigment variation", 0, 1, 0.4, false);
    fix(g, "grain", "Paper grain", 0, 1, 0.35, false);

    g = "Color";
    pick(g, "palette", "Palette", Palette.names(), 0, false);
    pick(g, "harmony", "Harmony (generated)", Palette.HARMONIES, 2, false);
    fix(g, "colorSeed", "Color seed", 0, MAX_SEED, 7, true);
    fix(g, "saturation", "Saturation", 0, 2, 1, false);
    fix(g, "brightness", "Brightness", 0.6, 1.5, 1, false);

    // Individual placement, edited through one shared set of sliders per element type.
    // Offsets are relative to the automatic position, in percent of the short page side.
    g = HIDDEN;
    for (int i = 0; i < MAX_ROSETTES + MAX_WHEELS; i++) {
      String k = i < MAX_ROSETTES ? rosetteKey(i) : wheelKey(i - MAX_ROSETTES);
      fix(g, k + "X", k + " X", -200, 200, 0, false);
      fix(g, k + "Y", k + " Y", -200, 200, 0, false);
      fix(g, k + "Zoom", k + " zoom", 0.2, 4, 1, false);
    }
    // 1 = automatic layout of PaperBloom 1.0, kept so that old sidecars still match
    fix(g, "layoutVersion", "Layout version", 1, 2, 2, true);
  }

  private final HashMap<String, Double> values = new HashMap<>();
  /** Base color for generated palettes, 0xRRGGBB. */
  public int baseColor = 0x2F5D8C;

  public Params() { reset(); }

  public Params(Params o) { values.putAll(o.values); baseColor = o.baseColor; }

  public final void reset() {
    for (Def d : DEFS.values()) values.put(d.key, d.def);
    baseColor = 0x2F5D8C;
  }

  public double get(String key) { return values.get(key); }
  public float f(String key) { return values.get(key).floatValue(); }
  public int i(String key) { return (int) Math.round(values.get(key)); }
  public String choice(String key) { return DEFS.get(key).choices[i(key)]; }

  /** Sets a value; it is clamped to the legal range and rounded for integers. */
  public void set(String key, double v) {
    Def d = DEFS.get(key);
    if (d == null || Double.isNaN(v)) return;
    v = Math.max(d.min, Math.min(d.max, v));
    values.put(key, d.integer ? (double) Math.round(v) : v);
  }

  /** GUI step size: whole numbers for integers and wide ranges, otherwise 0.01. */
  public static double step(Def d) { return d.integer || d.max - d.min > 20 ? 1 : 0.01; }

  /** Like set(), but rounded to the GUI step, which keeps sidecar values readable. */
  public void setStepped(String key, double v) {
    Def d = DEFS.get(key);
    if (d == null) return;
    set(key, step(d) == 1 ? Math.rint(v) : Math.rint(v * 100) / 100);
  }

  /** Randomizes style parameters around their defaults. Print and color settings are kept. */
  public void randomizeStyle(Random rnd) {
    for (Def d : DEFS.values()) {
      if (!d.random) continue;
      if (d.choices != null) { set(d.key, rnd.nextInt(d.choices.length)); continue; }
      double g = Math.max(-1, Math.min(1, rnd.nextGaussian() * 0.42));
      set(d.key, d.def + g * (g > 0 ? d.max - d.def : d.def - d.min));
    }
    if (i("rosettes") + i("wheels") == 0) set("rosettes", 1);
    newComposition(rnd.nextInt(MAX_SEED + 1));
  }

  /** Changes the seed. Manual placement belongs to the old picture, so it is cleared. */
  public void newComposition(int seed) {
    set("seed", seed);
    resetPlacement();
    set("layoutVersion", 2);
  }

  /** Back to the automatic positions and the uncropped page. */
  public void resetPlacement() {
    for (Def d : DEFS.values())
      if (d.group.equals(HIDDEN) && !d.key.equals("layoutVersion")) set(d.key, d.def);
    set("zoom", 1); set("panX", 0); set("panY", 0);
  }

  // ---- derived print geometry ------------------------------------------------

  /** Page size in millimetres: {width, height}. */
  public double[] sizeMm() {
    double[] mm = FORMAT_MM[i("format")];
    if (mm == null) return new double[] {get("customWidth"), get("customHeight")};
    return i("orientation") == 0 ? mm.clone() : new double[] {mm[1], mm[0]};
  }

  /** Page size in pixels at the selected resolution: {width, height}. */
  public int[] sizePx() {
    double[] mm = sizeMm();
    double k = get("dpi") / 25.4;
    return new int[] {(int) Math.round(mm[0] * k), (int) Math.round(mm[1] * k)};
  }

  // ---- JSON ------------------------------------------------------------------

  public Map<String, Object> toMap() {
    LinkedHashMap<String, Object> m = new LinkedHashMap<>();
    for (Def d : DEFS.values()) {
      if (d.choices != null) m.put(d.key, d.choices[i(d.key)]);
      else if (d.integer) m.put(d.key, (long) i(d.key));
      else m.put(d.key, get(d.key));
    }
    m.put("baseColor", Palette.hex(baseColor));
    return m;
  }

  /** Restores values from a map; unknown keys are ignored, missing keys use defaults. */
  public void fromMap(Map<?, ?> m) {
    reset();
    if (!m.containsKey("layoutVersion")) set("layoutVersion", 1);
    for (Def d : DEFS.values()) {
      Object o = m.get(d.key);
      if (o instanceof Number) set(d.key, ((Number) o).doubleValue());
      else if (o instanceof String && d.choices != null) {
        int idx = Arrays.asList(d.choices).indexOf(o);
        if (idx >= 0) set(d.key, idx);
      }
    }
    Object c = m.get("baseColor");
    if (c instanceof String && ((String) c).matches("#[0-9a-fA-F]{6}"))
      baseColor = Integer.parseInt(((String) c).substring(1), 16);
  }
}
