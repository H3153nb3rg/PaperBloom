import java.util.*;

/**
 * Resolution independent scene. Every sample is computed analytically, similar
 * to a fragment shader, so preview and print show exactly the same picture.
 *
 * Coordinates: the shorter page side has length 1, origin is the top left corner.
 * Elements are stored back to front; samples walk front to back and collect the
 * shadows of everything that lies above the visible surface.
 */
public class Scene {
  static final float TAU = (float) (Math.PI * 2);
  static final int MAIN = Palette.MAIN, ACC_A = Palette.ACCENT_A, ACC_B = Palette.ACCENT_B,
    LIGHT = Palette.LIGHT, NEUTRAL = Palette.NEUTRAL, INK = Palette.INK;

  /** Per-thread working color, sRGB 0..1. */
  static final class Ctx { float r, g, b; }

  final Palette pal;
  final float width, height;
  final int seed, colorSeed;
  final Noise noise;

  // Shared surface settings
  final float shadow, soft, offX, offY, edgeDark, pigment, grain, ribSpacing, ribDepth;
  final float grooveSpacing, grooveContrast, grooveWarp, grooveX, grooveY;
  float focusX, focusY;

  /** Center and size of a movable element, for picking in the preview. Topmost first. */
  public static final class Handle {
    public final boolean wheel;
    public final int index;
    public final float x, y, radius;
    Handle(boolean wheel, int index, float x, float y, float radius) {
      this.wheel = wheel; this.index = index; this.x = x; this.y = y; this.radius = radius;
    }
    public String key() { return wheel ? Params.wheelKey(index) : Params.rosetteKey(index); }
    public String label() { return (wheel ? "Wheel " : "Rosette ") + (index + 1); }
  }

  final ArrayList<Handle> handles = new ArrayList<>();
  final ArrayList<Element> elements = new ArrayList<>();
  private Element[] order;

  Scene(Params p, float width, float height) {
    this.width = width;
    this.height = height;
    pal = new Palette(p);
    seed = p.i("seed");
    colorSeed = p.i("colorSeed");
    noise = new Noise(seed);
    shadow = p.f("shadow");
    soft = 0.022f * p.f("shadowSoft");
    double la = Math.toRadians(p.get("lightAngle"));
    offX = (float) -Math.cos(la) * soft * 0.35f;     // shadows fall away from the light
    offY = (float) Math.sin(la) * soft * 0.35f;
    edgeDark = p.f("edge");
    pigment = p.f("pigment");
    grain = p.f("grain");
    ribSpacing = 0.0065f * p.f("ribSpacing");
    ribDepth = p.f("ribDepth");
    grooveSpacing = 0.0085f * p.f("grooveSpacing");
    grooveContrast = p.f("grooveContrast");
    grooveWarp = p.f("grooveWarp");
    float ga = 1.1f + rnd(1, 0, 0) * 0.9f;
    grooveX = (float) Math.cos(ga);
    grooveY = (float) Math.sin(ga);
    compose(p);
    order = elements.toArray(new Element[0]);
  }

  // ---- composition ---------------------------------------------------------------

  private void compose(Params p) {
    boolean flipX = rnd(2, 0, 0) < 0.5f, flipY = rnd(2, 0, 1) < 0.5f;
    boolean legacy = p.i("layoutVersion") == 1;
    int nr = p.i("rosettes"), nw = p.i("wheels");
    // Automatic positions {x, y, radius} and the final ones after manual placement.
    // The automatic layout never looks at manual changes, so moving one element
    // leaves all others where they are. Since layout 2 the size sliders do not matter either.
    ArrayList<float[]> auto = new ArrayList<>(), placed = new ArrayList<>();

    // Wheels sit near a page corner, the main rosette balances them on the other side.
    ArrayList<Element> wheels = new ArrayList<>();
    for (int i = 0; i < nw; i++) {
      float nominal = i == 0 ? 0.62f + 0.14f * rnd(3, i, 0) : 0.3f + 0.16f * rnd(3, i, 0);
      float R = p.f("wheelSize") * nominal, layoutR = legacy ? R : nominal;
      float x, y;
      if (i == 0) { x = width * (0.88f + 0.2f * rnd(3, i, 1)); y = height * (0.62f + 0.2f * rnd(3, i, 2)); }
      else {
        float[] c = farPoint(auto, 40 + i, layoutR);
        x = c[0]; y = c[1];
      }
      if (i == 0 && flipX) x = width - x;
      if (i == 0 && flipY) y = height - y;
      auto.add(new float[] {x, y, layoutR});
      String k = Params.wheelKey(i);
      float z = p.f(k + "Zoom"), px = x + p.f(k + "X") / 100, py = y + p.f(k + "Y") / 100;
      placed.add(new float[] {px, py, R * z});
      wheels.add(new Wheel(this, p, i, x, y, R, px, py, z));
      handles.add(new Handle(true, i, px, py, R * z));
    }
    ArrayList<Element> rosettes = new ArrayList<>();
    ArrayList<float[]> eyes = new ArrayList<>();       // areas that crossing arcs should avoid
    for (int i = 0; i < nr; i++) {
      float nominal = i == 0 ? 0.42f + 0.08f * rnd(4, i, 0) : 0.17f + 0.17f * rnd(4, i, 0);
      float R = p.f("rosetteSize") * nominal, layoutR = legacy ? R : nominal;
      float x, y;
      if (i == 0) {
        x = width * (0.2f + 0.16f * rnd(4, i, 1));
        y = height * (0.26f + 0.14f * rnd(4, i, 2));
        if (flipX) x = width - x;
        if (flipY) y = height - y;
      } else {
        float[] c = farPoint(auto, 60 + i, layoutR);
        x = c[0]; y = c[1];
      }
      auto.add(new float[] {x, y, layoutR});
      String k = Params.rosetteKey(i);
      float z = p.f(k + "Zoom"), px = x + p.f(k + "X") / 100, py = y + p.f(k + "Y") / 100;
      placed.add(new float[] {px, py, R * z});
      Rosette r = new Rosette(this, p, i, px, py, R * z);
      rosettes.add(r);
      eyes.add(new float[] {x, y, legacy ? r.ring : nominal * 0.36f});
      handles.add(new Handle(false, i, px, py, R * z));
    }
    int hub = nr > 0 ? nw : 0;                          // main rosette, else main wheel
    focusX = auto.isEmpty() ? width / 2 : auto.get(hub)[0];
    focusY = auto.isEmpty() ? height / 2 : auto.get(hub)[1];

    // Ribbons grow out from below rosettes and wheels and follow them.
    int nb = p.i("ribbons");
    float phase = rnd(5, 0, 9) * TAU;
    for (int i = 0; i < nb; i++) {
      float[] a = placed.isEmpty() ? new float[] {width / 2, height / 2, 0.1f}
        : placed.get(rnd(5, i, 0) < 0.6f ? hub : (int) (rnd(5, i, 1) * 0.999f * placed.size()));
      float ang = phase + (i + 0.7f * rnd(5, i, 2)) * TAU / nb;
      float side = (rnd(5, i, 3) - 0.5f) * a[2] * 0.7f;
      float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
      elements.add(new Ribbon(this, p, i, a[0] + ca * a[2] * 0.3f - sa * side, a[1] + sa * a[2] * 0.3f + ca * side, ang));
    }
    for (int i = rosettes.size() - 1; i >= 0; i--) elements.add(rosettes.get(i));
    for (int i = wheels.size() - 1; i >= 0; i--) elements.add(wheels.get(i));

    // Large arcs that sweep across everything.
    for (int i = 0; i < p.i("frontRibbons"); i++) {
      Arc best = null;
      float score = -1e9f;
      for (int k = 0; k < 16; k++) {                  // keep the rosette eyes visible
        Arc a = new Arc(this, p, i * 100 + k);
        float d = 1e9f;
        for (float[] e : eyes) d = Math.min(d, a.distance(e[0], e[1]) - e[2]);
        d = Math.min(d, 0.05f) + 0.0001f * k;
        if (d > score) { score = d; best = a; }
      }
      elements.add(best);
    }
  }

  /** Best-candidate sampling: picks the point with the most room around it. */
  private float[] farPoint(List<float[]> anchors, int slot, float R) {
    float[] best = {width / 2, height / 2};
    float score = -1e9f;
    for (int k = 0; k < 24; k++) {
      float x = width * (0.02f + 0.96f * rnd(slot, k, 0)), y = height * (0.02f + 0.96f * rnd(slot, k, 1));
      float d = 1e9f;
      for (float[] a : anchors) d = Math.min(d, dist(x - a[0], y - a[1]) - a[2] - R * 0.5f);
      if (d > score) { score = d; best[0] = x; best[1] = y; }
    }
    return best;
  }

  // ---- sampling --------------------------------------------------------------------

  /** Color at scene position x, y; paper grain sticks to the page position gx, gy. */
  void sample(float x, float y, float gx, float gy, Ctx c) {
    float light = 1;
    boolean hit = false;
    for (int i = order.length - 1; i >= 0; i--) {
      Element e = order[i];
      float dx = x - e.x, dy = y - e.y, lim = e.bound + soft * 1.5f;
      if (e.bound > 0 && dx * dx + dy * dy > lim * lim) continue;
      if (e.shade(x, y, c)) { hit = true; break; }
      if (shadow > 0) {
        float d = e.distance(x - offX, y - offY);
        if (d < soft) {
          float t = 1 - Math.max(0, d) / soft;
          light *= 1 - shadow * 0.85f * t * t;
        }
      }
    }
    if (!hit) background(x, y, c);

    // Uneven pigment and paper fibre
    float m = light;
    if (pigment > 0) m *= 1 + pigment * 0.16f * (noise.at(x * 9, y * 9) + 0.6f * noise.at(x * 34 + 7, y * 34));
    if (grain > 0) m *= 1 + grain * 0.16f * (noise.at(gx * 620, gy * 620) * 0.8f + noise.at(gx * 190, gy * 420) * 0.6f);
    c.r *= m; c.g *= m; c.b *= m;
  }

  private void background(float x, float y, Ctx c) {
    float n = noise.at(x * 1.7f + 3, y * 1.7f), n2 = noise.at(x * 5 + 11, y * 5);
    float g = x * grooveX + y * grooveY + grooveWarp * (0.16f * n + 0.012f * n2)
      + 0.45f * dist(x - focusX, y - focusY);
    float q = g / grooveSpacing, k = (float) Math.floor(q), f = q - k;
    float line = tri(f, 0.32f);
    // Broken, hand-drawn strokes
    float along = (-x * grooveY + y * grooveX) * 7;
    float stroke = clamp01(0.55f + 1.1f * noise.at(along + k * 3.7f, k * 0.73f));
    ramp(c, INK, 0.3f + 0.12f * n2 + grooveContrast * 0.7f * line * stroke);
  }

  // ---- shared shading helpers ----------------------------------------------------------

  void ramp(Ctx c, int role, float t) {
    int i = (int) (clamp01(t) * (Palette.STEPS - 1)) * 3;
    float[] a = pal.ramps[role];
    c.r = a[i]; c.g = a[i + 1]; c.b = a[i + 2];
  }

  static void mul(Ctx c, float f) { c.r *= f; c.g *= f; c.b *= f; }

  /** Dark, soft line at the border of a paper piece; d is the inner distance. */
  float edge(float d, float w) {
    if (d >= w) return 1;
    float t = 1 - Math.max(0, d) / w;
    return 1 - edgeDark * 0.75f * t * t;
  }

  /** Ladder-like ribs; u counts ribs, the result is a brightness factor. */
  float ribs(float u) {
    float f = u - (float) Math.floor(u);
    return 1 + ribDepth * (0.10f * (0.5f - f) - 0.8f * tri(f, 0.2f));
  }

  /** Triangle pulse of the given half width around integers. */
  static float tri(float f, float w) {
    float d = Math.min(f, 1 - f);
    return d >= w ? 0 : 1 - d / w;
  }

  static float clamp01(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
  static float dist(float x, float y) { return (float) Math.sqrt(x * x + y * y); }
  static float mix(float a, float b, float t) { return a + (b - a) * t; }

  /** Stateless random numbers: changing one parameter never reshuffles unrelated parts. */
  static float hash(int a, int b, int c, int d) {
    int h = a * 0x9E3779B1 ^ b * 0x85EBCA77 ^ c * 0xC2B2AE3D ^ d * 0x27D4EB2F;
    h ^= h >>> 15; h *= 0x2C1B3C6D; h ^= h >>> 12; h *= 0x297A2D39; h ^= h >>> 15;
    return (h >>> 8) * (1f / (1 << 24));
  }
  float rnd(int a, int b, int c) { return hash(seed, a, b, c); }
  float crnd(int a, int b, int c) { return hash(colorSeed ^ 0x5bd1, a, b, c); }

  /** Random color role; the share of accents is adjustable. */
  int role(float v, float accents) {
    if (v < accents * 0.55f) return ACC_A;
    if (v < accents) return ACC_B;
    return v > 1 - 0.12f * (1 - accents) ? NEUTRAL : MAIN;
  }

  /** Something that covers part of the page and drops a shadow. */
  static abstract class Element {
    float x, y, bound;                              // bounding circle; bound <= 0 means unbounded
    abstract boolean shade(float px, float py, Ctx c);
    abstract float distance(float px, float py);    // signed distance, negative inside
  }

  /** 2D gradient noise, roughly -1..1. */
  static final class Noise {
    private final int[] perm = new int[512];
    private final float[] gx = new float[256], gy = new float[256];

    Noise(int seed) {
      Random r = new Random(seed * 31L + 17);
      int[] a = new int[256];
      for (int i = 0; i < 256; i++) {
        a[i] = i;
        double t = i * Math.PI * 2 / 256;
        gx[i] = (float) Math.cos(t);
        gy[i] = (float) Math.sin(t);
      }
      for (int i = 255; i > 0; i--) { int j = r.nextInt(i + 1), t = a[i]; a[i] = a[j]; a[j] = t; }
      for (int i = 0; i < 512; i++) perm[i] = a[i & 255];
    }

    float at(float x, float y) {
      int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
      float fx = x - xi, fy = y - yi;
      xi &= 255; yi &= 255;
      float u = fx * fx * fx * (fx * (fx * 6 - 15) + 10), v = fy * fy * fy * (fy * (fy * 6 - 15) + 10);
      int a = perm[xi] + yi, b = perm[xi + 1] + yi;
      int g00 = perm[a], g01 = perm[a + 1], g10 = perm[b], g11 = perm[b + 1];
      float n00 = gx[g00] * fx + gy[g00] * fy, n10 = gx[g10] * (fx - 1) + gy[g10] * fy;
      float n01 = gx[g01] * fx + gy[g01] * (fy - 1), n11 = gx[g11] * (fx - 1) + gy[g11] * (fy - 1);
      float p = n00 + (n10 - n00) * u, q = n01 + (n11 - n01) * u;
      return (p + (q - p) * v) * 1.5f;
    }
  }
}
