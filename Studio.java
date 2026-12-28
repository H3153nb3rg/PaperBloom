import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Application logic: owns the parameters, the background preview and the export. */
public class Studio {
  public static final String VERSION = "1.2";

  /** Finished preview; immutable and safe to hand over between threads. */
  public static final class Frame {
    public final int w, h;
    public final int[] pixels;
    public final View view;
    public final Scene.Handle[] handles;
    Frame(int w, int h, int[] pixels, Renderer r) {
      this.w = w; this.h = h; this.pixels = pixels;
      view = r.view();
      handles = r.handles();
    }
  }

  public interface Listener {
    void exportProgress(double fraction, String message);
    void exportDone(String message, boolean error);
  }

  public final Params params = new Params();        // guarded by "this"
  public volatile Frame frame;
  public volatile boolean rendering;
  public volatile File folder;
  /** Preview only: how many page widths are visible. Never affects the export. */
  public volatile float overview = 1;
  /** Elements that the placement sliders act on. */
  public volatile int selectedRosette, selectedWheel;
  /** Time of the last placement change, used to show the overlay for a moment. */
  public volatile long placementTouched;
  private volatile Listener listener;
  private int viewW, viewH;
  private boolean dirty;
  private AtomicBoolean previewCancel = new AtomicBoolean();
  private AtomicBoolean exportCancel;               // null while idle

  public Studio(File folder) {
    this.folder = folder;
    Thread t = new Thread(this::previewLoop, "preview");
    t.setDaemon(true);
    t.start();
  }

  public void setListener(Listener l) { listener = l; }

  /** Tells the preview how many pixels are available. */
  public synchronized void setViewport(int w, int h) {
    if (w == viewW && h == viewH) return;
    viewW = w; viewH = h;
    changed();
  }

  /** Call after any parameter change; restarts the preview. */
  public synchronized void changed() {
    dirty = true;
    previewCancel.set(true);
    notifyAll();
  }

  private void previewLoop() {
    while (true) {
      Params p;
      int vw, vh;
      AtomicBoolean cancel;
      float ov;
      synchronized (this) {
        while (!dirty || viewW < 10 || viewH < 10) {
          try { wait(); } catch (InterruptedException e) { return; }
        }
        dirty = false;
        ov = overview;
        p = new Params(params);
        vw = viewW; vh = viewH;
        cancel = previewCancel = new AtomicBoolean();
      }
      rendering = true;
      double[] mm = p.sizeMm();
      double k = Math.min(vw / mm[0], vh / mm[1]);
      int w = Math.max(8, (int) (mm[0] * k)), h = Math.max(8, (int) (mm[1] * k));
      try {
        // The coarse pass always completes, so dragging a slider gives live feedback
        int cw = Math.max(8, w / 3), ch = Math.max(8, h / 3);
        Renderer coarse = new Renderer(p, cw, ch, 1, ov);
        frame = new Frame(cw, ch, coarse.preview(new AtomicBoolean()), coarse);
        for (int ss = 1; ss <= 3 && !cancel.get(); ss += 2) {
          Renderer r = new Renderer(p, w, h, ss, ov);
          int[] px = r.preview(cancel);
          if (px != null) frame = new Frame(w, h, px, r);
        }
      } catch (RuntimeException e) {
        e.printStackTrace();
      }
      rendering = false;
    }
  }

  // ---- export ------------------------------------------------------------------

  public synchronized boolean isExporting() { return exportCancel != null; }
  public synchronized void cancelExport() { if (exportCancel != null) exportCancel.set(true); }

  /** Exports in the background using a snapshot of the current parameters. */
  public synchronized void startExport(boolean png, boolean tiff) {
    if (exportCancel != null || !(png || tiff)) return;
    AtomicBoolean cancel = exportCancel = new AtomicBoolean();
    Params p = new Params(params);
    Thread t = new Thread(() -> {
      String msg;
      boolean error = false;
      try {
        File f = export(p, png, tiff, cancel);
        msg = f == null ? "Export cancelled" : "Saved " + f.getName();
      } catch (Exception | OutOfMemoryError e) {
        e.printStackTrace();
        msg = "Export failed: " + e.getMessage();
        error = true;
      }
      synchronized (this) { exportCancel = null; }
      if (listener != null) listener.exportDone(msg, error);
    }, "export");
    t.start();
  }

  /** Writes image files plus JSON sidecar. Returns the sidecar or null when cancelled. */
  public File export(Params p, boolean png, boolean tiff, AtomicBoolean cancel) throws IOException {
    Date now = new Date();
    int[] px = p.sizePx();
    int dpi = p.i("dpi"), ss = p.i("supersampling"), bits = p.i("tiffDepth") == 0 ? 8 : 16;
    String format = p.choice("format").replaceAll("[^A-Za-z0-9]+", "");
    String base = String.format("PaperBloom_%06d_%s_%ddpi_%s", p.i("seed"), format, dpi,
      new SimpleDateFormat("yyyyMMdd-HHmmss").format(now));
    File dir = folder;
    Files.createDirectories(dir.toPath());
    File pf = png ? new File(dir, base + ".png") : null, tf = tiff ? new File(dir, base + ".tif") : null;

    long t0 = System.nanoTime();
    boolean ok = new Renderer(p, px[0], px[1], ss).export(pf, tf, dpi, bits, cancel, f -> {
      Listener l = listener;
      double s = (System.nanoTime() - t0) / 1e9;
      if (l != null) l.exportProgress(f, String.format("%d x %d px, about %d s left", px[0], px[1], Math.round(s / f * (1 - f))));
    });
    if (!ok) return null;

    LinkedHashMap<String, Object> doc = new LinkedHashMap<>(), out = new LinkedHashMap<>();
    doc.put("software", "PaperBloom");
    doc.put("version", VERSION);
    doc.put("created", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX").format(now));
    ArrayList<Object> files = new ArrayList<>();
    if (png) files.add(pf.getName());
    if (tiff) files.add(tf.getName());
    out.put("files", files);
    out.put("widthPx", px[0]); out.put("heightPx", px[1]);
    out.put("widthMm", p.sizeMm()[0]); out.put("heightMm", p.sizeMm()[1]);
    out.put("dpi", dpi);
    out.put("colorSpace", "sRGB");
    if (png) out.put("pngBitDepth", 8);
    if (tiff) out.put("tiffBitDepth", bits);
    out.put("renderSeconds", Math.round((System.nanoTime() - t0) / 1e8) / 10.0);
    doc.put("output", out);
    doc.put("params", p.toMap());
    doc.put("resolvedPalette", new Palette(p).toMap());
    File jf = new File(dir, base + ".json");
    Files.write(jf.toPath(), Json.write(doc).getBytes(StandardCharsets.UTF_8));
    return jf;
  }

  /** Restores all parameters from a sidecar file. */
  public void load(File f) throws IOException {
    Object o = Json.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
    Object m = o instanceof Map ? ((Map<?, ?>) o).get("params") : null;
    if (!(m instanceof Map)) throw new IOException("No \"params\" section found in " + f.getName());
    synchronized (this) { params.fromMap((Map<?, ?>) m); }
    changed();
  }
}
