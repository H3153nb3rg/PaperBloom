/**
 * PaperBloom - generative paper relief for fine art printing
 *
 * Requires Processing 4 (Java mode) and the ControlP5 library
 * (Sketch > Import Library > Manage Libraries > "ControlP5").
 * The controls live in a separate window; this window shows the live preview.
 *
 * Keys:  n  new composition     r  randomize style     c  new color seed
 *        e  export / cancel     g  show control window
 *        o  overview on/off     0  reset placement
 *
 * Mouse: drag a rosette or wheel to move it, drag the background (or use the
 *        right button anywhere) to shift the picture, wheel to zoom,
 *        Shift + wheel to zoom the element below the pointer.
 */
import controlP5.*;

Studio studio;
SettingsWindow settingsWindow;
Studio.Frame shown;
PImage preview;

void settings() {
  int s = min(1100, displayHeight - 140);
  size(s, s);
  pixelDensity(displayDensity());
}

void setup() {
  surface.setTitle("PaperBloom");
  surface.setResizable(true);
  frameRate(30);
  studio = new Studio(new File(sketchPath("output")));
  settingsWindow = new SettingsWindow();
  PApplet.runSketch(new String[] {"PaperBloom controls"}, settingsWindow);
}

void draw() {
  int pad = 20;
  studio.setViewport((width - 2 * pad) * pixelWidth / width, (height - 2 * pad) * pixelHeight / height);

  Studio.Frame f = studio.frame;
  if (f != null && f != shown) {
    if (preview == null || preview.width != f.w || preview.height != f.h) preview = createImage(f.w, f.h, RGB);
    preview.loadPixels();
    arrayCopy(f.pixels, preview.pixels);
    preview.updatePixels();
    shown = f;
  }

  background(70);
  if (preview != null) {
    float k = min((width - 2 * pad) / (float) preview.width, (height - 2 * pad) / (float) preview.height);
    viewW = preview.width * k;
    viewH = preview.height * k;
    viewX = (width - viewW) / 2;
    viewY = (height - viewH) / 2;
    imageMode(CORNER);
    image(preview, viewX, viewY, viewW, viewH);
    drawOverlay();
  }
  if (studio.rendering) {                 // small activity marker
    noStroke();
    fill(240, 180, 80);
    ellipse(10, 10, 8, 8);
  }
}

// ---- overlay and mouse control ------------------------------------------------

float viewX, viewY, viewW = 1, viewH = 1;           // preview rectangle in the window
Scene.Handle dragged;                               // element being moved, or null
boolean dragging;
float grabX, grabY, startX, startY;                 // pointer (page units) and values at mouse down

float pageX() { return shown.view.frameToPageX((mouseX - viewX) / viewW); }
float pageY() { return shown.view.frameToPageY((mouseY - viewY) / viewH); }
float windowX(float sceneX) { return viewX + viewW * shown.view.pageToFrameX(shown.view.sceneToPageX(sceneX)); }
float windowY(float sceneY) { return viewY + viewH * shown.view.pageToFrameY(shown.view.sceneToPageY(sceneY)); }

void drawOverlay() {
  View v = shown.view;
  if (v.overview > 1) {                             // page border inside the overview
    noFill();
    stroke(255);
    strokeWeight(1.5);
    float x0 = viewX + viewW * v.pageToFrameX(0), y0 = viewY + viewH * v.pageToFrameY(0);
    rect(x0, y0, viewW / v.overview, viewH / v.overview);
  }
  if (System.currentTimeMillis() - studio.placementTouched > 2500) return;
  Scene.Handle hover = dragging ? dragged : pick();
  clip(viewX, viewY, viewW, viewH);
  for (Scene.Handle h : shown.handles) {
    float x = windowX(h.x), y = windowY(h.y);
    boolean selected = h.index == (h.wheel ? studio.selectedWheel : studio.selectedRosette);
    boolean active = hover != null && hover.wheel == h.wheel && hover.index == h.index;
    int c = active ? color(255, 200, 60) : selected ? color(255) : color(255, 150);
    if (active || selected) {
      float d = 2 * h.radius * v.zoom / v.overview / v.width * viewW;
      noFill();
      stroke(0, 140);
      strokeWeight(3.5);
      ellipse(x, y, d, d);
      stroke(c);
      strokeWeight(1.5);
      ellipse(x, y, d, d);
    }
    stroke(0);
    strokeWeight(1);
    fill(c);
    ellipse(x, y, 13, 13);
    String t = h.label();
    textSize(13);
    textAlign(LEFT, CENTER);
    noStroke();
    fill(0, 170);
    rect(x + 11, y - 10, textWidth(t) + 10, 20);
    fill(c);
    text(t, x + 16, y - 1);
  }
  noClip();
}

/** Element below the pointer: center dots first, then the topmost disc. */
Scene.Handle pick() {
  if (shown == null) return null;
  Scene.Handle best = null;
  float bd = 14;
  for (Scene.Handle h : shown.handles) {
    float d = dist(mouseX, mouseY, windowX(h.x), windowY(h.y));
    if (d < bd) { bd = d; best = h; }
  }
  if (best != null) return best;
  float sx = shown.view.pageToSceneX(pageX()), sy = shown.view.pageToSceneY(pageY());
  for (Scene.Handle h : shown.handles) if (dist(sx, sy, h.x, h.y) < h.radius) return h;
  return null;
}

/** Applies placement changes and updates the sliders. */
void placementChanged() {
  studio.placementTouched = System.currentTimeMillis();
  studio.changed();
  settingsWindow.requestRefresh();
}

void mouseMoved() { studio.placementTouched = System.currentTimeMillis(); }

void mousePressed() {
  if (shown == null) return;
  dragged = mouseButton == LEFT ? pick() : null;
  dragging = true;
  grabX = pageX();
  grabY = pageY();
  synchronized (studio) {
    startX = studio.params.f(dragged == null ? "panX" : dragged.key() + "X");
    startY = studio.params.f(dragged == null ? "panY" : dragged.key() + "Y");
  }
  if (dragged != null) {
    if (dragged.wheel) studio.selectedWheel = dragged.index;
    else studio.selectedRosette = dragged.index;
    settingsWindow.requestRefresh();
  }
}

void mouseDragged() {
  if (!dragging) return;
  float k = 100 / shown.view.zoom;
  String key = dragged == null ? "pan" : dragged.key();
  synchronized (studio) {
    studio.params.set(key + "X", Math.rint((startX + (pageX() - grabX) * k) * 10) / 10d);
    studio.params.set(key + "Y", Math.rint((startY + (pageY() - grabY) * k) * 10) / 10d);
  }
  placementChanged();
}

void mouseReleased() { dragging = false; }

void mouseWheel(processing.event.MouseEvent e) {
  if (shown == null || dragging || e.getCount() == 0) return;
  double f = Math.pow(1.08, -e.getCount());
  Scene.Handle h = e.isShiftDown() ? pick() : null;
  if (e.isShiftDown() && h == null) return;
  synchronized (studio) {
    Params p = studio.params;
    if (h != null) {
      p.set(h.key() + "Zoom", Math.rint(p.get(h.key() + "Zoom") * f * 1000) / 1000);
      if (h.wheel) studio.selectedWheel = h.index; else studio.selectedRosette = h.index;
    } else {
      // Keep the spot below the pointer in place
      View a = new View(p, 1);
      float x = pageX(), y = pageY(), sx = a.pageToSceneX(x), sy = a.pageToSceneY(y);
      p.set("zoom", Math.rint(p.get("zoom") * f * 1000) / 1000);
      float z = p.f("zoom");
      p.set("panX", Math.rint((a.width / 2 + (x - a.width / 2) / z - sx) * 1000) / 10d);
      p.set("panY", Math.rint((a.height / 2 + (y - a.height / 2) / z - sy) * 1000) / 10d);
    }
  }
  placementChanged();
}

void keyPressed() {
  java.util.Random rnd = new java.util.Random();
  if (key == 'e') { settingsWindow.requestExport(); return; }
  if (key == 'g') { settingsWindow.reveal(); return; }
  if (key == 'o') studio.overview = studio.overview > 1 ? 1 : 2;
  else synchronized (studio) {
    if (key == 'n') studio.params.newComposition(rnd.nextInt(Params.MAX_SEED + 1));
    else if (key == 'c') studio.params.set("colorSeed", rnd.nextInt(Params.MAX_SEED + 1));
    else if (key == 'r') studio.params.randomizeStyle(rnd);
    else if (key == '0') studio.params.resetPlacement();
    else return;
  }
  studio.changed();
  settingsWindow.requestRefresh();
}
