import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;
import java.util.zip.*;

/** Multi-threaded rasterizer plus streaming PNG and TIFF writers. */
public class Renderer {
  public interface Progress { void update(double fraction); }

  private final Scene scene;
  private final int w, h, ss;
  private final float margin;                         // white border in page units
  private final View view;

  /** Any pixel size works; the picture itself only depends on the parameters. */
  public Renderer(Params p, int w, int h, int ss) { this(p, w, h, ss, 1); }

  /** An overview above 1 also shows the dimmed surroundings of the page. */
  public Renderer(Params p, int w, int h, int ss, float overview) {
    this.w = w; this.h = h; this.ss = Math.max(1, ss);
    double[] mm = p.sizeMm();
    float shortMm = (float) Math.min(mm[0], mm[1]);
    margin = (float) (Math.min(p.get("margin"), shortMm * 0.4) / shortMm);
    view = new View(p, overview);
    scene = new Scene(p, (float) mm[0] / shortMm, (float) mm[1] / shortMm);
  }

  /** Renders one row to sRGB floats 0..1. Samples are averaged in linear light. */
  private void row(int y, float[] out, int pos, Scene.Ctx c) {
    float inv = 1f / ss, norm = 1f / (ss * ss);
    for (int x = 0; x < w; x++, pos += 3) {
      float cx = view.frameToPageX((x + 0.5f) / w), cy = view.frameToPageY((y + 0.5f) / h);
      boolean outside = cx < 0 || cy < 0 || cx > view.width || cy > view.height;
      if (!outside && margin > 0 && (cx < margin || cy < margin || cx > view.width - margin || cy > view.height - margin)) {
        out[pos] = out[pos + 1] = out[pos + 2] = 1;
        continue;
      }
      float r = 0, g = 0, b = 0;
      for (int j = 0; j < ss; j++) for (int i = 0; i < ss; i++) {
        // Rotated sub-pixel grid for smoother near-horizontal and near-vertical edges
        float sx = (i + 0.5f) * inv + (ss > 1 ? (j + 0.5f - ss * 0.5f) * inv * inv : 0);
        float sy = (j + 0.5f) * inv - (ss > 1 ? (i + 0.5f - ss * 0.5f) * inv * inv : 0);
        float px = view.frameToPageX((x + sx) / w), py = view.frameToPageY((y + sy) / h);
        scene.sample(view.pageToSceneX(px), view.pageToSceneY(py), px, py, c);
        float cr = Scene.clamp01(c.r), cg = Scene.clamp01(c.g), cb = Scene.clamp01(c.b);
        r += cr * cr; g += cg * cg; b += cb * cb;     // gamma 2.0 is close enough here
      }
      out[pos] = (float) Math.sqrt(r * norm);
      out[pos + 1] = (float) Math.sqrt(g * norm);
      out[pos + 2] = (float) Math.sqrt(b * norm);
      if (outside) for (int k = 0; k < 3; k++) out[pos + k] = 0.10f + out[pos + k] * 0.38f;
    }
  }

  public View view() { return view; }
  public Scene.Handle[] handles() { return scene.handles.toArray(new Scene.Handle[0]); }

  /** Renders into ARGB pixels; returns null when cancelled. */
  public int[] preview(AtomicBoolean cancel) {
    int[] px = new int[w * h];
    IntStream.range(0, h).parallel().forEach(y -> {
      if (cancel.get()) return;
      float[] buf = new float[w * 3];
      row(y, buf, 0, new Scene.Ctx());
      for (int x = 0; x < w; x++)
        px[y * w + x] = 0xFF000000 | (int) (buf[x * 3] * 255 + 0.5f) << 16
          | (int) (buf[x * 3 + 1] * 255 + 0.5f) << 8 | (int) (buf[x * 3 + 2] * 255 + 0.5f);
    });
    return cancel.get() ? null : px;
  }

  /**
   * Streams the picture to PNG and/or TIFF in one pass. Only a few rows are in
   * memory at any time, so A2 at 360 dpi works with the default Processing heap.
   * Returns false when cancelled; incomplete files are removed.
   */
  public boolean export(File png, File tiff, int dpi, int tiffBits, AtomicBoolean cancel, Progress progress) throws IOException {
    File pt = png == null ? null : new File(png.getPath() + ".part");
    File tt = tiff == null ? null : new File(tiff.getPath() + ".part");
    if (pt != null) pt.deleteOnExit();                // in case the sketch is closed meanwhile
    if (tt != null) tt.deleteOnExit();
    boolean ok = false;
    try {
      try (Png pw = pt == null ? null : new Png(pt, w, h, dpi);
           Tiff tw = tt == null ? null : new Tiff(tt, w, h, dpi, tiffBits)) {
        int block = 32;
        float[] buf = new float[w * 3 * block];
        for (int y0 = 0; y0 < h; y0 += block) {
          if (cancel.get()) return false;
          int rows = Math.min(block, h - y0), base = y0;
          IntStream.range(0, rows).parallel().forEach(k -> row(base + k, buf, k * w * 3, new Scene.Ctx()));
          for (int k = 0; k < rows; k++) {
            if (pw != null) pw.row(buf, k * w * 3, y0 + k);
            if (tw != null) tw.row(buf, k * w * 3, y0 + k);
          }
          progress.update((y0 + rows) / (double) h);
        }
        if (pw != null) pw.finish();
      }
      if (pt != null) Files.move(pt.toPath(), png.toPath(), StandardCopyOption.REPLACE_EXISTING);
      if (tt != null) Files.move(tt.toPath(), tiff.toPath(), StandardCopyOption.REPLACE_EXISTING);
      ok = true;
      return true;
    } finally {
      if (!ok) {
        if (pt != null) pt.delete();
        if (tt != null) tt.delete();
      }
    }
  }

  private static byte[] srgbProfile() { return ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData(); }

  /** 8 bit quantization with a little noise, which hides banding in soft gradients. */
  private static int to8(float v, int x, int y) {
    int q = (int) (v * 255 + Scene.hash(x, y, 77, 3));
    return q > 255 ? 255 : q;
  }

  /** Streaming 8 bit RGB PNG with embedded sRGB profile and print resolution. */
  private static final class Png implements Closeable {
    private final DataOutputStream out;
    private final Deflater def = new Deflater(4);
    private final byte[] line, raw, chunk = new byte[1 << 16];
    private final int w;

    Png(File f, int w, int h, int dpi) throws IOException {
      this.w = w;
      line = new byte[w * 3 + 1];
      raw = new byte[w * 3];
      out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f), 1 << 18));
      out.writeLong(0x89504E470D0A1A0AL);
      ByteArrayOutputStream b = new ByteArrayOutputStream();
      DataOutputStream d = new DataOutputStream(b);
      d.writeInt(w); d.writeInt(h); d.write(new byte[] {8, 2, 0, 0, 0});
      chunk("IHDR", b.toByteArray(), b.size());
      b.reset();
      d.writeBytes("sRGB"); d.write(0); d.write(0);
      DeflaterOutputStream z = new DeflaterOutputStream(d);
      z.write(srgbProfile());
      z.finish();
      chunk("iCCP", b.toByteArray(), b.size());
      b.reset();
      int ppm = (int) Math.round(dpi / 0.0254);
      d.writeInt(ppm); d.writeInt(ppm); d.write(1);
      chunk("pHYs", b.toByteArray(), b.size());
    }

    private void chunk(String type, byte[] data, int n) throws IOException {
      byte[] t = type.getBytes("US-ASCII");
      CRC32 crc = new CRC32();
      crc.update(t); crc.update(data, 0, n);
      out.writeInt(n); out.write(t); out.write(data, 0, n); out.writeInt((int) crc.getValue());
    }

    void row(float[] v, int pos, int y) throws IOException {
      line[0] = 1;                                    // "Sub" filter
      for (int i = 0; i < raw.length; i++) {
        raw[i] = (byte) to8(v[pos + i], i, y);
        line[i + 1] = (byte) (raw[i] - (i < 3 ? 0 : raw[i - 3]));
      }
      def.setInput(line);
      while (!def.needsInput()) drain();
    }

    private void drain() throws IOException {
      int n = def.deflate(chunk);
      if (n > 0) chunk("IDAT", chunk, n);
    }

    void finish() throws IOException {
      def.finish();
      while (!def.finished()) drain();
      chunk("IEND", new byte[0], 0);
    }

    public void close() throws IOException { def.end(); out.close(); }
  }

  /** Streaming uncompressed RGB TIFF, 8 or 16 bit, with sRGB profile and print resolution. */
  private static final class Tiff implements Closeable {
    private final DataOutputStream out;
    private final int bits;
    private final byte[] line;

    Tiff(File f, int w, int h, int dpi, int bits) throws IOException {
      this.bits = bits;
      int bytes = bits / 8, rowBytes = w * 3 * bytes;
      line = new byte[rowBytes];
      byte[] icc = srgbProfile(), soft = "PaperBloom v1.2\0".getBytes("US-ASCII");
      int tags = 15, rps = 32, strips = (h + rps - 1) / rps;
      int ext = 8 + 2 + tags * 12 + 4;                // extra data follows the directory
      int pBits = ext, pRes = pBits + 6, pSoft = pRes + 8, pIcc = pSoft + soft.length;
      int pOff = pIcc + icc.length + (icc.length & 1), pCnt = pOff + strips * 4, data = pCnt + strips * 4;
      if (data + (long) rowBytes * h > 0xFFFFFFFFL) throw new IOException("TIFF would exceed 4 GB; lower the dpi or use 8 bit");
      out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f), 1 << 18));
      out.writeInt(0x4D4D002A); out.writeInt(8);
      out.writeShort(tags);
      tag(256, 4, 1, w); tag(257, 4, 1, h); tag(258, 3, 3, pBits); tag(259, 3, 1, 1 << 16);
      tag(262, 3, 1, 2 << 16); tag(273, 4, strips, strips == 1 ? data : pOff); tag(277, 3, 1, 3 << 16);
      tag(278, 4, 1, rps); tag(279, 4, strips, strips == 1 ? rowBytes * h : pCnt);
      tag(282, 5, 1, pRes); tag(283, 5, 1, pRes); tag(284, 3, 1, 1 << 16); tag(296, 3, 1, 2 << 16);
      tag(305, 2, soft.length, pSoft); tag(34675, 7, icc.length, pIcc);
      out.writeInt(0);
      for (int i = 0; i < 3; i++) out.writeShort(bits);
      out.writeInt(dpi); out.writeInt(1);
      out.write(soft);
      out.write(icc);
      if ((icc.length & 1) == 1) out.write(0);
      for (int i = 0; i < strips; i++) out.writeInt((int) (data + (long) i * rps * rowBytes));
      for (int i = 0; i < strips; i++) out.writeInt(Math.min(rps, h - i * rps) * rowBytes);
    }

    private void tag(int id, int type, int count, int value) throws IOException {
      out.writeShort(id); out.writeShort(type); out.writeInt(count); out.writeInt(value);
    }

    void row(float[] v, int pos, int y) throws IOException {
      if (bits == 8) for (int i = 0; i < line.length; i++) line[i] = (byte) to8(v[pos + i], i, y);
      else for (int i = 0, k = 0; k < line.length; i++) {
        int q = (int) (v[pos + i] * 65535 + 0.5f);
        line[k++] = (byte) (q >> 8);
        line[k++] = (byte) q;
      }
      out.write(line);
    }

    public void close() throws IOException { out.close(); }
  }
}
