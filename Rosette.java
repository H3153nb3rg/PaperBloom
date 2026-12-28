/**
 * Flower of overlapping scales around a dark eye.
 *
 * Scales live in log-polar space (rho = ln r, theta). That mapping is conformal,
 * so scales keep their proportions while growing with the radius. They are placed
 * either by the golden angle (phyllotaxis) or on a staggered ring lattice; inner
 * scales always lie on top of outer ones.
 */
class Rosette extends Scene.Element {
  private static final float TAU = Scene.TAU, GOLDEN = (float) (Math.PI * (3 - Math.sqrt(5)));
  private final Scene s;
  private final int id, count, bands, first, last, spokes;
  private final boolean phyllo;
  final float ring;
  private final float radius, eye, halfWidth, length, back, step, twist, accents, softness, arcR, spin;

  Rosette(Scene s, Params p, int id, float x, float y, float radius) {
    this.s = s; this.id = id; this.x = x; this.y = y; this.radius = radius;
    phyllo = p.i("layout") == 0;
    count = Math.max(6, Math.round(p.i("scales") * (id == 0 ? 1 : 0.7f + 0.4f * s.rnd(10, id, 0))));
    bands = p.i("scaleBands");
    twist = p.f("twist") * (id % 2 == 0 ? 1 : -1);
    accents = Scene.clamp01(p.f("accentShare") * (id == 0 ? 1 : 1.5f));
    eye = radius * p.f("eyeSize") * (id == 0 ? 1 : 0.8f + 0.5f * s.rnd(10, id, 1));
    ring = Math.min(radius * 0.8f, eye * 1.24f + radius * 0.02f);
    float cell = TAU / count;
    halfWidth = cell * 0.5f * p.f("scaleWidth") * (phyllo ? 1.25f : 1);
    length = halfWidth * p.f("pointedness");
    arcR = (length * length + halfWidth * halfWidth) / (2 * halfWidth);
    back = length * 1.3f;
    float row = cell * 0.5f * p.f("scaleSpacing");
    step = phyllo ? row / count : row;              // rho increment per seed or per row
    first = (int) Math.floor(-length / step);
    last = Math.max(first + 1, (int) Math.floor((Math.log(radius / ring) - length) / step));
    softness = halfWidth * 0.65f * p.f("shadowSoft");
    spin = s.rnd(10, id, 2) * TAU;
    spokes = 2 * (12 + (int) (s.rnd(10, id, 3) * 14));
    bound = radius * 1.02f;
  }

  /** Signed distance to a pointed arch, in log-polar units. */
  private float ogive(float a, float b, float hw) {
    a = Math.abs(a);
    if (b <= 0) return a - hw;
    float k = a + arcR - hw;
    return (float) Math.sqrt(k * k + b * b) - arcR;
  }

  private static float wrap(float a) { return a - TAU * Math.round(a / TAU); }

  boolean shade(float px, float py, Scene.Ctx c) {
    float dx = px - x, dy = py - y, r = Scene.dist(dx, dy);
    if (r > bound) return false;
    float th = (float) Math.atan2(dy, dx) + spin;
    if (r < ring) { center(r, th, c); return true; }
    float rho = (float) Math.log(r / ring);

    // The light offset, expressed in the local polar frame
    float ca = dx / r, sa = dy / r, k = 0.35f * halfWidth / (s.soft * 0.35f);
    float lb = (s.offX * ca + s.offY * sa) * k, la = (-s.offX * sa + s.offY * ca) * k;

    float occ = (r - ring) / r;                     // the central ring drops a shadow, too
    int from = Math.max(first, (int) Math.floor((rho - length - softness - halfWidth) / step));
    int to = Math.min(last, (int) Math.ceil((rho + back) / step));
    for (int n = from; n <= to; n++) {
      float b = rho - n * step;
      float a, best = 1e9f, bestA = 0;
      int bestJ = 0;
      if (phyllo) {
        a = wrap(th - n * GOLDEN - twist * b);
        if (Math.abs(a) > halfWidth + softness + halfWidth) continue;
        best = b < -back ? 1e9f : ogive(a, b, halfWidth);
        bestA = a;
        occ = Math.min(occ, best < 0 ? 1e9f : ogive(a - la, b - lb, halfWidth));
      } else {
        float cell = TAU / count, t = (th - twist * rho) / cell - (n & 1) * 0.5f;
        int j = Math.round(t);
        for (int q = -1; q <= 1; q++) {
          a = (t - j - q) * cell;
          float d = b < -back ? 1e9f : ogive(a, b, halfWidth);
          if (d < best) { best = d; bestA = a; bestJ = Math.floorMod(j + q, count); }
        }
        if (best >= 0) for (int q = -1; q <= 1; q++)
          occ = Math.min(occ, ogive((t - j - q) * cell - la, b - lb, halfWidth));
      }
      if (best < 0) {
        petal(bestA, b, best, n * 1031 + bestJ, r, c);
        float t = Scene.clamp01(1 - Math.max(0, occ) / softness);
        Scene.mul(c, 1 - s.shadow * 0.8f * t * t);
        return true;
      }
    }
    // Small gaps between scales reveal dark paper below, but only well inside the flower.
    if (rho < last * step) { s.ramp(c, Scene.INK, 0.4f); return true; }
    return false;
  }

  /** Nested contour bands: a light rim, then tones getting darker towards the base. */
  private void petal(float a, float b, float d, int key, float r, Scene.Ctx c) {
    float h1 = s.crnd(20 + id, key, 0), h2 = s.crnd(20 + id, key, 1), h3 = s.crnd(20 + id, key, 2);
    int body = s.role(h1, accents);
    int rim = h2 < 0.42f ? Scene.LIGHT : h2 < 0.42f + 0.3f * accents + 0.12f ? Scene.ACC_B
      : h2 < 0.6f + 0.35f * accents ? Scene.ACC_A : body;
    int band = 0;
    float inner = -d, db = length * 0.62f / bands, da = halfWidth * 0.2f / bands;
    for (int i = 1; i < bands; i++) {
      float w = halfWidth - da * i, di = ogive(a, b + db * i * (0.75f + 0.5f * h3), w);
      if (di >= 0) break;
      band = i;
      inner = -di;
    }
    float t = bands < 3 ? 1 : (band - 1f) / (bands - 2f);
    if (band == 0) s.ramp(c, rim, rim == Scene.LIGHT ? 0.55f : 0.78f);
    else s.ramp(c, band == 1 && h3 > 0.6f ? Scene.NEUTRAL : body, Scene.mix(0.72f, 0.2f, t) + (h3 - 0.5f) * 0.12f);
    // Each band is a recessed sheet: a thin shadow under the edge of the band above
    Scene.mul(c, s.edge(inner, band == 0 ? halfWidth * 0.05f : db * 0.75f));
    if (band == bands - 1 && band > 0) {            // fine hatching deep inside
      float f = a / halfWidth * 13;
      Scene.mul(c, 1 - 0.28f * s.ribDepth * Scene.tri(f - (float) Math.floor(f), 0.3f));
    }
  }

  private void center(float r, float th, Scene.Ctx c) {
    float dot = eye * 0.13f;
    if (r < dot) { s.ramp(c, Scene.LIGHT, 0.35f); Scene.mul(c, s.edge(dot - r, dot * 0.2f)); return; }
    if (r < eye) {
      // Thin spokes that end in a lace of small arches
      s.ramp(c, Scene.INK, 0.28f);
      float q = th / TAU * spokes, f = q - (float) Math.floor(q), arc = r * TAU / spokes;
      float line = Scene.clamp01(1 - Math.min(f, 1 - f) * arc / (eye * 0.006f));
      float v = (r / eye - 0.86f) / 0.1f, u = (f - 0.5f) * 2;
      float lace = r > eye * 0.8f ? Scene.clamp01(1 - Math.abs(v - (float) Math.sqrt(Math.max(0, 1 - u * u)) * 0.9f + 0.4f) / 0.09f) : 0;
      if (r > eye * 0.86f) line = 0;
      float circ = Scene.clamp01(1 - Math.abs(r / eye - 0.965f) / 0.005f);
      float k = 0.45f * Math.max(line, Math.max(lace, circ));
      float cr = c.r, cg = c.g, cb = c.b;
      s.ramp(c, Scene.LIGHT, 0.4f);
      c.r = Scene.mix(cr, c.r, k); c.g = Scene.mix(cg, c.g, k); c.b = Scene.mix(cb, c.b, k);
      float t = Scene.clamp01(1 - (eye - r) / (eye * 0.14f));
      Scene.mul(c, 1 - s.shadow * t * t);
      return;
    }
    // Woven ring: concentric rows of short dashes
    int rows = 7;
    float v = (r - eye) / (ring - eye) * rows;
    int row = Math.min(rows - 1, (int) v);
    float fv = v - row, n = count * 2 + row * 3, q = th / TAU * n + s.rnd(30, id, row);
    int cell = Math.floorMod((int) Math.floor(q), (int) n);
    float fu = q - (float) Math.floor(q), h = s.crnd(31 + id, row, cell);
    boolean outer = row >= rows - 2;
    if (outer && h < 0.62f) s.ramp(c, h < 0.42f ? Scene.MAIN : Scene.NEUTRAL, 0.7f + 0.3f * h);
    else s.ramp(c, Scene.LIGHT, 0.3f + 0.35f * h);
    float rowH = (ring - eye) / rows, along = Math.min(fu, 1 - fu) * r * TAU / n;
    Scene.mul(c, s.edge(Math.min(Math.min(fv, 1 - fv) * rowH, along), rowH * 0.3f));
  }

  float distance(float px, float py) {
    float dx = px - x, dy = py - y, r = Scene.dist(dx, dy);
    if (r > bound + s.soft) return 1e9f;
    if (r <= ring) return r - ring;
    float th = (float) Math.atan2(dy, dx) + spin, rho = (float) Math.log(r / ring), d = 1e9f;
    if (rho < last * step - softness) return -1;
    // Only the outermost scales form the silhouette
    int from = phyllo ? Math.max(first, last - 2 * count) : Math.max(first, last - 2);
    for (int n = from; n <= last; n++) {
      float b = rho - n * step;
      if (phyllo) d = Math.min(d, ogive(wrap(th - n * GOLDEN - twist * b), b, halfWidth));
      else {
        float cell = TAU / count, t = (th - twist * rho) / cell - (n & 1) * 0.5f;
        d = Math.min(d, ogive((t - Math.round(t)) * cell, b, halfWidth));
      }
    }
    return d * r;
  }
}
