/**
 * Bundle of parallel strips that follows a chain of tangentially joined circular
 * arcs. Distance and arc length are exact, so ribs stay evenly spaced in print.
 */
class Ribbon extends Scene.Element {
  private final Scene s;
  private final int id, lanes, arcs;
  private final float half;
  private final float[] cx, cy, rad, start, sweep, len, offset;
  private final float[] laneEnd;
  private final int[] laneRole, laneStyle;

  Ribbon(Scene s, Params p, int id, float px, float py, float ang) {
    this.s = s; this.id = id;
    x = px; y = py;
    // Two long extra arcs carry the ribbon out of sight when the view is zoomed out
    arcs = p.i("layoutVersion") == 1 ? 5 : 7;
    cx = new float[arcs]; cy = new float[arcs]; rad = new float[arcs]; start = new float[arcs];
    sweep = new float[arcs]; len = new float[arcs]; offset = new float[arcs];
    lanes = 1 + (int) (s.rnd(70, id, 0) * 3.5f);
    float[] w = new float[lanes];
    float sum = 0;
    for (int i = 0; i < lanes; i++) sum += w[i] = (0.018f + 0.032f * s.rnd(71, id, i)) * p.f("ribbonWidth");
    half = sum / 2;
    laneEnd = new float[lanes]; laneRole = new int[lanes]; laneStyle = new int[lanes];
    float acc = 0;
    for (int i = 0; i < lanes; i++) {
      laneEnd[i] = acc += w[i];
      float h = s.crnd(72, id, i);
      laneRole[i] = h < 0.3f ? Scene.LIGHT : s.role((h - 0.3f) / 0.7f, 0.5f);
      if (i > 0 && laneRole[i] == laneRole[i - 1]) laneRole[i] = (laneRole[i] + 1) % 4;
      laneStyle[i] = laneRole[i] == Scene.LIGHT ? 0 : 1 + (int) (s.rnd(73, id, i) * 1.999f);
    }
    // Build the arc chain; tight bends are limited so that strips never fold over
    float curve = p.f("ribbonCurve"), total = 0, reach = 0;
    float turn = s.rnd(74, id, 0) < 0.5f ? -1 : 1;
    for (int i = 0; i < arcs; i++) {
      float l = 0.2f + 0.3f * s.rnd(75, id, i);
      float k = turn * curve * (0.3f + 1.9f * s.rnd(76, id, i));
      if (i >= 5) { l = 2.5f; k *= 0.15f; }
      if (s.rnd(77, id, i) < 0.4f) turn = -turn;
      float lim = 1 / (half * 2.5f);
      k = Math.max(-lim, Math.min(lim, k));
      if (Math.abs(k) < 0.02f) k = 0.02f;
      float R = 1 / k;
      cx[i] = px - (float) Math.sin(ang) * R;
      cy[i] = py + (float) Math.cos(ang) * R;
      rad[i] = Math.abs(R);
      start[i] = ang - Math.signum(k) * Scene.TAU / 4;
      sweep[i] = l * k;
      len[i] = l;
      offset[i] = total;
      total += l;
      ang += sweep[i];
      px = cx[i] + (float) Math.sin(ang) * R;
      py = cy[i] - (float) Math.cos(ang) * R;
    }
    bound = total + half;
  }

  /** Index of the nearest arc within the given lateral distance, or -1. */
  private int nearest(float px, float py, float limit) {
    int best = -1;
    float bd = limit;
    for (int i = 0; i < arcs; i++) {
      float dx = px - cx[i], dy = py - cy[i], d = Math.abs(Scene.dist(dx, dy) - rad[i]);
      if (d < bd && inSweep(i, dx, dy) >= 0) { bd = d; best = i; }
    }
    return best;
  }

  /** Relative position 0..1 on arc i, or -1 when outside. */
  private float inSweep(int i, float dx, float dy) {
    float a = (float) Math.atan2(dy, dx) - start[i], sw = sweep[i];
    if (sw < 0) { a = -a; sw = -sw; }
    a -= Scene.TAU * (float) Math.floor(a / Scene.TAU);
    if (a > Scene.TAU - 1e-4f) a = 0;               // rounding at the joints
    return a <= sw + 1e-4f ? Math.min(1, a / sw) : -1;
  }

  boolean shade(float px, float py, Scene.Ctx c) {
    int i = nearest(px, py, half);
    if (i < 0) return false;
    float dx = px - cx[i], dy = py - cy[i];
    float u = offset[i] + inSweep(i, dx, dy) * len[i];
    float v = (Scene.dist(dx, dy) - rad[i]) * (sweep[i] < 0 ? 1 : -1) + half;
    int k = 0;
    while (k < lanes - 1 && v >= laneEnd[k]) k++;
    float a0 = k == 0 ? 0 : laneEnd[k - 1], w = laneEnd[k] - a0, d = Math.min(v - a0, laneEnd[k] - v);
    strip(s, c, laneRole[k], laneStyle[k], u, (v - a0) / w, d, w, id * 17 + k);
    return true;
  }

  static void strip(Scene s, Scene.Ctx c, int role, int style, float u, float v, float d, float w, int key) {
    if (style == 0) { Wheel.railColor(s, c, u / (s.ribSpacing * 1.4f), v, d, w); return; }
    // Colors drift along the strip in overlapping, stepped washes
    float seg = u * (4 + 5 * s.rnd(80, key, 0)) + s.rnd(80, key, 1);
    int n = (int) Math.floor(seg);
    float t0 = s.crnd(81, key, n), t1 = s.crnd(81, key, n + 1), f = seg - n;
    float tone = 0.25f + 0.55f * Scene.mix(t0, t1, (float) Math.floor(f * 6) / 6);
    s.ramp(c, role, tone);
    if (style == 1) Scene.mul(c, s.ribs(u / (s.ribSpacing * 1.15f)));
    else {
      int line = (int) (v * 8);
      Scene.mul(c, 0.93f + 0.14f * s.crnd(82, key, line));
    }
    Scene.mul(c, s.edge(d, Math.min(0.006f, w * 0.2f)));
  }

  float distance(float px, float py) {
    int i = nearest(px, py, half + s.soft);
    return i < 0 ? 1e9f : Math.abs(Scene.dist(px - cx[i], py - cy[i]) - rad[i]) - half;
  }
}
