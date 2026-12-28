/**
 * Maps between frame (0..1 across the rendered image), page and scene coordinates.
 * Zoom and pan are part of the artwork; the overview factor only widens the preview.
 */
public class View {
  /** Page size in scene units; the shorter side is 1. */
  public final float width, height;
  public final float zoom, panX, panY, overview;
  private final boolean identity;

  public View(Params p, float overview) {
    double[] mm = p.sizeMm();
    double s = Math.min(mm[0], mm[1]);
    width = (float) (mm[0] / s);
    height = (float) (mm[1] / s);
    zoom = p.f("zoom");
    panX = p.f("panX") / 100;
    panY = p.f("panY") / 100;
    this.overview = overview;
    identity = zoom == 1 && panX == 0 && panY == 0;
  }

  public float frameToPageX(float fx) { return overview == 1 ? fx * width : width * (0.5f + (fx - 0.5f) * overview); }
  public float frameToPageY(float fy) { return overview == 1 ? fy * height : height * (0.5f + (fy - 0.5f) * overview); }
  public float pageToFrameX(float x) { return (x / width - 0.5f) / overview + 0.5f; }
  public float pageToFrameY(float y) { return (y / height - 0.5f) / overview + 0.5f; }

  public float pageToSceneX(float x) { return identity ? x : width / 2 + (x - width / 2) / zoom - panX; }
  public float pageToSceneY(float y) { return identity ? y : height / 2 + (y - height / 2) / zoom - panY; }
  public float sceneToPageX(float x) { return width / 2 + (x + panX - width / 2) * zoom; }
  public float sceneToPageY(float y) { return height / 2 + (y + panY - height / 2) * zoom; }
}
