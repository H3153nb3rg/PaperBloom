/** Huge ribbed ring sweeping across the page in front of everything else. */
class Arc extends Scene.Element {
  private final Scene s;
  private final int id, role;
  private final float mid, half, rail;

  Arc(Scene s, Params p, int id) {
    this.s = s; this.id = id;
    // Pass through a point near the page centre, with the ring centre far off the page
    float a = s.rnd(90, id, 0) * Scene.TAU;
    float qx = s.width * (0.3f + 0.4f * s.rnd(90, id, 1)), qy = s.height * (0.3f + 0.4f * s.rnd(90, id, 2));
    mid = (0.8f + 0.9f * s.rnd(90, id, 3)) / (0.4f + 0.6f * p.f("ribbonCurve"));
    x = qx + (float) Math.cos(a) * mid;
    y = qy + (float) Math.sin(a) * mid;
    rail = 0.026f * p.f("ribbonWidth");
    boolean wide = s.rnd(90, id, 4) < 0.6f;
    half = wide ? rail * 1.55f : rail * 0.6f;
    role = s.role(s.crnd(91, id, 0), 0.6f);
    bound = mid + half;
  }

  boolean shade(float px, float py, Scene.Ctx c) {
    float dx = px - x, dy = py - y, v = Scene.dist(dx, dy) - mid + half;
    if (v < 0 || v > half * 2) return false;
    float turns = (float) Math.atan2(dy, dx) / Scene.TAU + 0.5f, u = turns * Scene.TAU * mid;
    if (v < rail || half < rail) {
      float w = Math.min(rail, half * 2);
      Wheel.railColor(s, c, u / (s.ribSpacing * 1.4f), v / w, Math.min(v, w - v), w);
    } else {
      float w = half * 2 - rail, q = v - rail;
      Ribbon.strip(s, c, role, 1, u, q / w, Math.min(q, w - q), w, 900 + id);
      float t = Scene.clamp01(1 - q / (s.soft * 0.5f));
      Scene.mul(c, 1 - s.shadow * 0.7f * t * t);
    }
    return true;
  }

  float distance(float px, float py) { return Math.abs(Scene.dist(px - x, py - y) - mid) - half; }
}
