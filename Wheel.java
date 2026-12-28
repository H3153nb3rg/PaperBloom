/**
 * Large disc: two ribbed rails with a ring of color panels between them and a
 * swirl inside. The swirl is a warped logarithmic spiral. Its band coordinate F
 * and rib coordinate G are conjugate, so ribs always cross the bands at a right angle.
 */
class Wheel extends Scene.Element {
  private static final float TAU = Scene.TAU;
  private final Scene s;
  private final int id, arms, bandCount;
  private final float radius, rail, panel, inner, ribSpacing, ox, oy, sx, sy, tight, warp, marble, ribFreq, gradient, freq;
  private final float[] panelEnd, bandEnd, bandLift;
  private final int[] panelRole, panelStyle, bandRole, bandStyle;

  /** ax, ay, size: automatic placement; x, y, zoom: final placement. Zoom scales all details. */
  Wheel(Scene s, Params p, int id, float ax, float ay, float size, float x, float y, float zoom) {
    this.s = s; this.id = id; this.x = x; this.y = y;
    radius = size * zoom;
    ribSpacing = s.ribSpacing * zoom;
    bound = radius;
    rail = Math.min(radius * 0.15f, zoom * 0.034f * p.f("railWidth"));
    panel = Math.min(radius * 0.3f, zoom * 0.085f * p.f("panelWidth"));
    inner = radius - (panel > 0.002f * zoom ? 2 * rail + panel : rail);
    float a = s.rnd(50, id, 0) * TAU, off = inner * (0.15f + 0.3f * s.rnd(50, id, 1));
    // Pull the swirl centre towards the page so that it stays visible
    float tx = s.width / 2 - ax, ty = s.height / 2 - ay, tl = Math.max(1e-4f, Scene.dist(tx, ty));
    sx = x + tx / tl * off + (float) Math.cos(a) * inner * 0.12f;
    sy = y + ty / tl * off + (float) Math.sin(a) * inner * 0.12f;
    arms = p.i("swirlArms");
    tight = p.f("swirlTightness") * (s.rnd(50, id, 2) < 0.5f ? -1 : 1);
    warp = p.f("swirlWarp");
    marble = p.f("marble");
    freq = 1 / (zoom * Math.max(0.2f, inner / zoom));
    ox = ax * freq * zoom;                          // the pattern travels with the wheel
    oy = ay * freq * zoom;
    float accents = Scene.clamp01(0.35f + p.f("accentShare") * 0.8f);

    int n = p.i("panels");
    panelEnd = widths(n, 51);
    panelRole = new int[n]; panelStyle = new int[n];
    for (int i = 0; i < n; i++) {
      panelRole[i] = s.role(s.crnd(52 + id * 7, i, 0), accents);
      if (i > 0 && panelRole[i] == panelRole[i - 1]) panelRole[i] = (panelRole[i] + 1 + (i & 1)) % 3;
      panelStyle[i] = (int) (s.rnd(53 + id * 7, i, 1) * 3.999f);
    }
    bandCount = p.i("swirlBands");
    bandEnd = widths(bandCount, 54);
    bandRole = new int[bandCount]; bandStyle = new int[bandCount]; bandLift = new float[bandCount];
    for (int i = 0; i < bandCount; i++) {
      float h = s.crnd(55 + id * 7, i, 0);
      bandRole[i] = h > 0.8f ? Scene.LIGHT : s.role(h / 0.8f, accents * 1.1f);
      if (i > 0 && bandRole[i] == bandRole[i - 1]) bandRole[i] = (bandRole[i] + 1) % 4;
      float k = s.rnd(56 + id * 7, i, 1);
      bandStyle[i] = k < marble ? 3 : k < marble + (1 - marble) * 0.5f ? 1 : bandRole[i] == Scene.LIGHT ? 0 : 2;
      bandLift[i] = s.rnd(57 + id * 7, i, 2);
    }
    // Rib count per turn must be an integer, otherwise a seam would show
    float at = Math.abs(tight);
    ribFreq = Math.max(1, Math.round(16 * at * TAU * TAU / Math.max(0.3f, s.ribSpacing / 0.0065f))) / (at * TAU);
    gradient = (float) Math.sqrt(arms * arms / (TAU * TAU) + tight * tight);
  }

  private float[] widths(int n, int slot) {
    float[] e = new float[n];
    float sum = 0;
    for (int i = 0; i < n; i++) { float h = s.rnd(slot + id * 7, i, 5); sum += 0.25f + 1.5f * h * h; e[i] = sum; }
    for (int i = 0; i < n; i++) e[i] /= sum;
    e[n - 1] = 1;
    return e;
  }

  private static int find(float[] end, float f) {
    int i = 0;
    while (i < end.length - 1 && f >= end[i]) i++;
    return i;
  }

  boolean shade(float px, float py, Scene.Ctx c) {
    float dx = px - x, dy = py - y, r = Scene.dist(dx, dy);
    if (r >= radius) return false;
    if (r < inner) {
      swirl(px, py, c);
      castInward(c, inner - r);
      return true;
    }
    float th = (float) Math.atan2(dy, dx) / TAU;
    th -= (float) Math.floor(th);
    boolean outerRail = r > radius - rail, innerRail = r < inner + rail;
    if (outerRail || innerRail) {
      float base = outerRail ? radius - rail : inner, v = r - base;
      float n = Math.max(12, Math.round(TAU * base / (ribSpacing * 1.5f)));
      railColor(s, c, th * n, v / rail, Math.min(v, rail - v), rail);
      return true;
    }
    // Panels
    int i = find(panelEnd, th);
    float a0 = i == 0 ? 0 : panelEnd[i - 1], a1 = panelEnd[i];
    float v = r - inner - rail, du = Math.min(th - a0, a1 - th) * TAU * r, dv = Math.min(v, panel - v);
    float d = Math.min(du, dv), u = (th - a0) / (a1 - a0);
    int role = panelRole[i];
    float tone = 0.45f + 0.2f * (s.crnd(58 + id, i, 0) - 0.5f);
    switch (panelStyle[i]) {
      case 0:                                         // nested frames
        int k = Math.min(3, (int) (d / (panel * 0.13f)));
        float in = d - k * panel * 0.13f;
        s.ramp(c, role, tone + 0.2f - 0.11f * k);
        Scene.mul(c, s.edge(in, panel * 0.05f));
        break;
      case 1:                                         // ribbed
        s.ramp(c, role, tone + 0.12f);
        float n = Math.max(2, Math.round((a1 - a0) * TAU * radius / (ribSpacing * 1.6f)));
        Scene.mul(c, s.ribs(u * n));
        break;
      case 2:                                         // soft strips along the ring
        int strip = (int) (v / panel * 9);
        s.ramp(c, role, tone + 0.35f * (s.crnd(59 + id, i, strip) - 0.5f) + 0.15f * (u - 0.5f));
        break;
      default:                                        // color blocks
        int blk = (int) (u * 3);
        s.ramp(c, blk == 1 ? Scene.NEUTRAL : role, tone + 0.13f * (blk - 1));
        Scene.mul(c, s.edge(Math.min(u * 3 - blk, 1 - u * 3 + blk) * (a1 - a0) / 3 * TAU * r, 0.003f));
    }
    Scene.mul(c, s.edge(d, 0.005f));
    castInward(c, dv * 1.4f);
    return true;
  }

  /** The rails lie above panels and swirl. */
  private void castInward(Scene.Ctx c, float d) {
    if (d >= s.soft) return;
    float t = 1 - d / s.soft;
    Scene.mul(c, 1 - s.shadow * 0.8f * t * t);
  }

  static void railColor(Scene s, Scene.Ctx c, float u, float v, float d, float w) {
    s.ramp(c, Scene.LIGHT, 0.62f - 0.22f * v);
    float border = w * 0.13f;
    if (d < border) { s.ramp(c, Scene.LIGHT, 0.2f); Scene.mul(c, s.edge(d, border)); }
    else Scene.mul(c, s.ribs(u) * s.edge(d - border, border * 0.6f));
  }

  private void swirl(float px, float py, Scene.Ctx c) {
    float ux = (px - x) * freq + ox, uy = (py - y) * freq + oy, amp = warp * 0.09f / freq;
    float wx = px + amp * (s.noise.at(ux * 1.9f, uy * 1.9f) + 0.35f * s.noise.at(ux * 4.6f + 9, uy * 4.6f));
    float wy = py + amp * (s.noise.at(ux * 1.9f + 31, uy * 1.9f) + 0.35f * s.noise.at(ux * 4.6f + 57, uy * 4.6f));
    float dx = wx - sx, dy = wy - sy, r = Scene.dist(dx, dy), hub = inner * 0.045f;
    if (r < hub) {
      s.ramp(c, Scene.LIGHT, 0.5f);
      Scene.mul(c, s.edge(hub - r, hub * 0.25f));
      return;
    }
    float th = (float) Math.atan2(dy, dx), lr = (float) Math.log(r / inner);
    float F = arms * th / TAU + tight * lr, G = arms / TAU * lr - tight * th;
    float f = F - (float) Math.floor(F);
    int i = find(bandEnd, f);
    float a0 = i == 0 ? 0 : bandEnd[i - 1], a1 = bandEnd[i], scale = r / gradient;
    float dl = (f - a0) * scale, dr = (a1 - f) * scale, d = Math.min(dl, dr), w = (a1 - a0) * scale;
    float v = (f - a0) / (a1 - a0);
    int role = bandRole[i];
    float tone = 0.5f + 0.3f * (s.crnd(60 + id, i, 0) - 0.5f);
    switch (bandStyle[i]) {
      case 0:                                         // plain with a soft roll-off
        s.ramp(c, role, tone + 0.25f * (v - 0.5f));
        break;
      case 1:                                         // ribbed between two thin borders
        s.ramp(c, role, tone + 0.1f);
        if (v > 0.1f && v < 0.9f) Scene.mul(c, s.ribs(G * ribFreq));
        else Scene.mul(c, 1.06f);
        break;
      case 2: {                                       // stacked contour sheets
        int n = 3 + (int) (s.rnd(61 + id, i, 0) * 4);
        float q = v * n;
        int k = Math.min(n - 1, (int) q);
        s.ramp(c, role, Scene.mix(0.75f, 0.25f, k / (n - 1f)));
        Scene.mul(c, s.edge((q - k) * w / n, w / n * 0.5f));
        break;
      }
      default:
        marble(px, py, i, c);
    }
    Scene.mul(c, s.edge(d, Math.min(0.006f, w * 0.12f)));
    // Neighbours that lie higher drop a shadow onto this band
    int nb = bandCount, side = dl < dr ? (i + nb - 1) % nb : (i + 1) % nb;
    float lift = bandLift[side] - bandLift[i], reach = Math.min(s.soft * 0.8f, w * 0.5f);
    if (lift > 0 && d < reach) {
      float t = 1 - d / reach;
      Scene.mul(c, 1 - s.shadow * Math.min(1, 0.35f + lift) * 0.8f * t * t);
    }
    if (r < hub + s.soft * 0.6f) {
      float t = 1 - (r - hub) / (s.soft * 0.6f);
      Scene.mul(c, 1 - s.shadow * 0.7f * t * t);
    }
  }

  /** Domain-warped noise drawn as terraced contour lines. */
  private void marble(float px, float py, int band, Scene.Ctx c) {
    float x = ((px - this.x) * freq + ox) * 5 + band * 3.1f, y = ((py - this.y) * freq + oy) * 5;
    float qx = s.noise.at(x, y), qy = s.noise.at(x + 5.2f, y + 1.3f);
    float n = s.noise.at(x + 1.7f * qx, y + 1.7f * qy) + 0.3f * s.noise.at(x * 2.3f + qy, y * 2.3f);
    float q = (n + 1.2f) * 6, k = (float) Math.floor(q), f = q - k;
    int level = (int) k, m = Math.floorMod(level + band, 7);
    int role = m < 3 ? Scene.ACC_A : m < 5 ? Scene.ACC_B : m == 5 ? Scene.LIGHT : bandRole[band];
    s.ramp(c, role, 0.68f - 0.12f * (m % 3));
    float t = Scene.clamp01(1 - f / 0.45f);
    Scene.mul(c, 1 - s.edgeDark * 0.7f * t * t);
  }

  float distance(float px, float py) { return Scene.dist(px - x, py - y) - radius; }
}
