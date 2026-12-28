/**
 * Control window built with G4P. All widgets are generated from the registry in
 * Params.java. Widgets are only touched from the control window's own thread;
 * other threads set request flags that are handled in drawWindow().
 *
 * The class and all handlers must stay public, because G4P calls them by name.
 */
import g4p_controls.*;
import java.util.LinkedHashMap;

public class SettingsWindow implements Studio.Listener {
  static final int WIN_W = 560, WIN_H = 660;
  static final int LABEL_X = 16, FIELD_X = 210, FIELD_W = 332, SLIDER_W = 270, ROW_H = 30, BOX_H = 22, TOP = 50;

  /** Slider plus the value it shows. */
  class SliderRow {
    TrackSlider widget;
    String key;                               // parameter, or null for special sliders
    String page;
    int y;
    double step;
    float shown;                              // last value set by code or by the user
  }

  /** Label drawn directly by the window; much cheaper than a widget. */
  class RowLabel {
    String page, text;
    int y;
  }

  GWindow window;
  final java.util.Random rnd = new java.util.Random();
  final LinkedHashMap<String, ArrayList<GAbstractControl>> pages = new LinkedHashMap<String, ArrayList<GAbstractControl>>();
  final ArrayList<GButton> tabs = new ArrayList<GButton>();
  final ArrayList<String> tabNames = new ArrayList<String>();
  final ArrayList<Float> tabX = new ArrayList<Float>(), tabW = new ArrayList<Float>();
  final ArrayList<SliderRow> sliders = new ArrayList<SliderRow>();
  final ArrayList<RowLabel> labels = new ArrayList<RowLabel>();
  final HashMap<String, ClickList> lists = new HashMap<String, ClickList>();
  final HashMap<String, GTextField> fields = new HashMap<String, GTextField>();
  final HashMap<String, String> committed = new HashMap<String, String>();   // last applied field text
  final HashMap<String, GButton> buttons = new HashMap<String, GButton>();
  final SliderRow[] hsb = new SliderRow[3];
  final SliderRow[][] place = new SliderRow[2][3];  // [rosette, wheel][x, y, zoom] of the selected element
  final ClickList[] select = new ClickList[2];
  SliderRow overview;
  GCheckbox png, tiff;
  String page = "Composition";

  boolean updating;                           // true while widgets are set from code
  boolean releaseFocus;
  volatile boolean refreshRequested = true, exportRequested, exportFinished;
  volatile String status = "Ready";
  volatile float progress;

  /** Creates the window; call once from setup(). */
  void open(PApplet sketch) {
    G4P.messagesEnabled(false);
    G4P.setGlobalColorScheme(GCScheme.BLUE_SCHEME);
    window = GWindow.getWindow(sketch, "PaperBloom controls", 40, 60, WIN_W, WIN_H, JAVA2D);
    window.noLoop();                          // no drawing while widgets are being created
    buildPages();
    buildFooter();
    showPage(page);
    window.setActionOnClose(G4P.KEEP_OPEN);
    window.addDrawHandler(this, "drawWindow");
    window.addKeyHandler(this, "windowKey");
    studio.setListener(this);
    window.loop();
  }

  // ---- building the window ---------------------------------------------------

  void buildPages() {
    LinkedHashMap<String, Integer> rows = new LinkedHashMap<String, Integer>();
    for (Params.Def d : Params.DEFS.values()) {
      if (d.group.equals(Params.HIDDEN)) continue;
      if (!rows.containsKey(d.group)) {
        rows.put(d.group, 0);
        pages.put(d.group, new ArrayList<GAbstractControl>());
      }
      int row = rows.get(d.group), y = TOP + row * ROW_H;
      addLabel(d.label, d.group, y);
      if (d.choices != null) lists.put(d.key, addDropList(d.choices, d.group, y));
      else if (usesField(d)) addField(d.key, d.max == Params.MAX_SEED, d.group, y);
      else addSlider(d.key, d.group, y, d.min, d.max, d.def, Params.step(d));
      row++;
      if (d.key.equals("harmony")) row = addBaseColor(d.group, row);
      rows.put(d.group, row);
    }
    addViewControls("Composition", rows.get("Composition"));
    addPlacement(0, "Rosette", rows.get("Rosette"));
    addPlacement(1, "Wheel", rows.get("Wheel"));

    // Tab widths follow the length of their labels
    int letters = 0;
    for (String name : pages.keySet()) letters += name.length() + 5;
    float x = 8;
    for (String name : pages.keySet()) {
      float w = (WIN_W - 16) * (name.length() + 5) / (float) letters;
      GButton b = new GButton(window, x, 8, w - 4, 24, name);
      b.addEventHandler(this, "tabEvent");
      tabs.add(b);
      tabNames.add(name);
      tabX.add(x);
      tabW.add(w - 4);
      x += w;
    }
  }

  /** Values that are usually typed get a text field instead of a slider. */
  boolean usesField(Params.Def d) {
    return d.max == Params.MAX_SEED || d.key.equals("dpi") || d.key.startsWith("custom");
  }

  void addLabel(String text, String pageName, int y) {
    RowLabel l = new RowLabel();
    l.text = text;
    l.page = pageName;
    l.y = y;
    labels.add(l);
  }

  SliderRow addSlider(String key, String pageName, int y, double lo, double hi, double v, double step) {
    SliderRow s = new SliderRow();
    s.key = key;
    s.page = pageName;
    s.y = y;
    s.step = step;
    s.shown = (float) v;
    s.widget = new TrackSlider(window, FIELD_X, y, SLIDER_W, BOX_H, 10);
    s.widget.setLimits((float) v, (float) lo, (float) hi);
    s.widget.setNumberFormat(G4P.DECIMAL, 2);
    s.widget.setShowValue(false);
    s.widget.setShowLimits(false);
    s.widget.setEasing(1);
    s.widget.addEventHandler(this, "sliderEvent");
    pages.get(pageName).add(s.widget);
    sliders.add(s);
    return s;
  }

  void addField(String key, boolean seed, String pageName, int y) {
    GTextField f = new GTextField(window, FIELD_X, y, seed ? FIELD_W - 82 : FIELD_W, BOX_H);
    f.addEventHandler(this, "fieldEvent");
    pages.get(pageName).add(f);
    fields.put(key, f);
    if (seed) pages.get(pageName).add(addButton("new_" + key, "New", FIELD_X + FIELD_W - 74, y, 74));
  }

  ClickList addDropList(String[] items, String pageName, int y) {
    // The height covers the closed row plus all entries, so no scroll bar is needed.
    // G4P always reserves room for at least three entries.
    int rows = Math.max(3, items.length);
    ClickList l = new ClickList(window, FIELD_X, y, FIELD_W, BOX_H * (rows + 1), rows, 20);
    l.setItems(items, 0);
    l.addEventHandler(this, "listEvent");
    pages.get(pageName).add(l);
    return l;
  }

  GButton addButton(String id, String text, float x, float y, float w) {
    GButton b = new GButton(window, x, y, w, BOX_H + 2, text);
    b.addEventHandler(this, "buttonEvent");
    buttons.put(id, b);
    return b;
  }

  /** Hex field plus HSB sliders for the base color; returns the next free row. */
  int addBaseColor(String pageName, int row) {
    int y = TOP + row * ROW_H;
    addLabel("Base color (hex)", pageName, y);
    addField("baseColor", false, pageName, y);
    String[] names = {"Base hue", "Base saturation", "Base brightness"};
    for (int i = 0; i < 3; i++) {
      y = TOP + (row + 1 + i) * ROW_H;
      addLabel(names[i], pageName, y);
      hsb[i] = addSlider(null, pageName, y, 0, i == 0 ? 360 : 100, 50, 1);
    }
    return row + 4;
  }

  void addViewControls(String pageName, int row) {
    int y = TOP + row * ROW_H;
    addLabel("Overview (preview only)", pageName, y);
    overview = addSlider(null, pageName, y, 1, 4, 1, 0.01);
    pages.get(pageName).add(addButton("placement", "Reset zoom and placement", FIELD_X, y + ROW_H, FIELD_W));
  }

  /** Position and zoom sliders for one selectable rosette (type 0) or wheel (type 1). */
  void addPlacement(int type, String pageName, int row) {
    int y = TOP + row * ROW_H;
    String[] items = new String[type == 0 ? Params.MAX_ROSETTES : Params.MAX_WHEELS];
    for (int i = 0; i < items.length; i++) items[i] = pageName + " " + (i + 1);
    addLabel("Move and zoom", pageName, y);
    select[type] = addDropList(items, pageName, y);
    String[] names = {"Center X (%)", "Center Y (%)", "Zoom"};
    for (int i = 0; i < 3; i++) {
      y = TOP + (row + 1 + i) * ROW_H;
      addLabel(names[i], pageName, y);
      place[type][i] = i < 2 ? addSlider(null, pageName, y, -200, 200, 0, 1) : addSlider(null, pageName, y, 0.2, 4, 1, 0.01);
    }
  }

  void buildFooter() {
    int y = WIN_H - 92, w = 170;
    addButton("randomize", "Randomize style", 16, y, w);
    addButton("reset", "Reset", 194, y, w);
    addButton("load", "Load JSON", 372, y, w);
    y += 30;
    png = new GCheckbox(window, 16, y, 76, BOX_H, "PNG");
    tiff = new GCheckbox(window, 96, y, 76, BOX_H, "TIFF");
    png.setSelected(true);
    tiff.setSelected(true);
    png.addEventHandler(this, "checkEvent");
    tiff.addEventHandler(this, "checkEvent");
    addButton("folder", "Folder", 194, y, w);
    addButton("export", "Export", 372, y, w);
  }

  void showPage(String name) {
    page = name;
    for (String p : pages.keySet())
      for (GAbstractControl c : pages.get(p)) c.setVisible(p.equals(name));
  }

  // ---- drawing ---------------------------------------------------------------

  /** Runs in the control window's thread, before G4P draws the widgets. */
  public void drawWindow(PApplet app, GWinData data) {
    if (refreshRequested) { refreshRequested = false; refresh(true); }
    if (exportRequested) { exportRequested = false; toggleExport(); }
    if (exportFinished) { exportFinished = false; buttons.get("export").setText("Export"); }
    if (releaseFocus) {
      releaseFocus = false;
      for (GTextField f : fields.values()) if (f.hasFocus()) f.setFocus(false);
    }
    commitFields();

    app.background(236, 239, 245);
    app.textSize(13);
    app.textAlign(LEFT, CENTER);
    app.noStroke();
    for (int i = 0; i < tabNames.size(); i++) {   // underline of the active tab
      app.fill(tabNames.get(i).equals(page) ? 0xFF1E4FA0 : 0xFFC9D2E4);
      app.rect(tabX.get(i), 34, tabW.get(i), 4);
    }
    app.fill(30);
    for (RowLabel l : labels) if (l.page.equals(page)) app.text(l.text, LABEL_X, l.y + BOX_H / 2 - 1);
    app.textAlign(RIGHT, CENTER);
    for (SliderRow s : sliders) {
      if (!s.page.equals(page)) continue;
      String t = s.step == 1 ? "" + Math.round(s.shown) : String.format("%.2f", s.shown);
      app.text(t, FIELD_X + FIELD_W, s.y + BOX_H / 2 - 1);
    }

    // Footer: size, current palette, progress
    double[] mm;
    int[] px;
    int[] swatches;
    synchronized (studio) {
      mm = studio.params.sizeMm();
      px = studio.params.sizePx();
      swatches = new Palette(studio.params).colors;
    }
    int y = WIN_H - 154;
    app.fill(190, 198, 214);
    app.rect(0, y, WIN_W, 1);
    app.fill(30);
    app.textAlign(LEFT, CENTER);
    app.text(whole(mm[0]) + " x " + whole(mm[1]) + " mm  =  " + px[0] + " x " + px[1] + " px, sRGB", 16, y + 15);
    float sw = (WIN_W - 32) / 6.0;
    for (int k = 0; k < 6; k++) {
      app.fill(0xFF000000 | swatches[k]);
      app.rect(16 + k * sw, y + 32, sw - 4, 20);
    }
    app.fill(205, 212, 226);
    app.rect(16, WIN_H - 28, WIN_W - 32, 20);
    app.fill(120, 165, 230);
    app.rect(16, WIN_H - 28, (WIN_W - 32) * progress, 20);
    app.fill(20);
    app.text(status, 22, WIN_H - 19);
  }

  String whole(double v) {
    return "" + Math.round(v);
  }

  // ---- G4P event handlers --------------------------------------------------------

  public void tabEvent(GButton b, GEvent e) {
    if (e == GEvent.CLICKED) showPage(tabNames.get(tabs.indexOf(b)));
  }

  public void sliderEvent(TrackSlider w, GEvent e) {
    SliderRow s = null;
    for (SliderRow r : sliders) if (r.widget == w) s = r;
    if (s == null) return;
    // G4P also reports values set from code, one frame later. Those match "shown";
    // writing them back would round values that were set with the mouse in the preview.
    float v = w.getValueF();
    if (Math.abs(v - s.shown) < s.step * 0.05 || Math.rint(v / s.step) == Math.rint(s.shown / s.step)) return;
    s.shown = v;
    if (s.key != null) { apply(s.key, v); return; }
    if (s == overview) {
      studio.overview = v;
      studio.changed();
      return;
    }
    for (int i = 0; i < 3; i++) {
      if (s == hsb[i]) {
        int c = java.awt.Color.HSBtoRGB(hsb[0].shown / 360, hsb[1].shown / 100, hsb[2].shown / 100);
        setBaseColor(c & 0xFFFFFF, false);
        return;
      }
      for (int type = 0; type < 2; type++) if (s == place[type][i]) {
        String[] suffix = {"X", "Y", "Zoom"};
        studio.placementTouched = System.currentTimeMillis();
        apply(selectedKey(type) + suffix[i], v);
        return;
      }
    }
  }

  public void listEvent(ClickList l, GEvent e) {
    if (updating) return;
    int index = l.getSelectedIndex();
    for (int type = 0; type < 2; type++) if (l == select[type]) {
      if (type == 0) studio.selectedRosette = index; else studio.selectedWheel = index;
      studio.placementTouched = System.currentTimeMillis();
      refreshRequested = true;
      return;
    }
    for (String key : lists.keySet()) if (lists.get(key) == l) {
      apply(key, index);
      // Choosing a harmony only makes sense for generated palettes
      if (key.equals("harmony")) {
        synchronized (studio) { studio.params.set("palette", Palette.names().length - 1); }
        changedAll();
      }
      return;
    }
  }

  public void fieldEvent(GTextField f, GEvent e) {
    // Enter commits: the field is released in the next frame, never while G4P handles the key
    if (e == GEvent.ENTERED) releaseFocus = true;
  }

  public void checkEvent(GCheckbox c, GEvent e) {
  }

  public void buttonEvent(GButton b, GEvent e) {
    if (e != GEvent.CLICKED) return;
    String id = "";
    for (String k : buttons.keySet()) if (buttons.get(k) == b) id = k;
    if (id.equals("export")) toggleExport();
    else if (id.equals("load")) selectInput("Load a JSON sidecar", "jsonSelected", null, this);
    else if (id.equals("folder")) selectFolder("Export folder", "folderSelected", null, this);
    else {
      synchronized (studio) {
        if (id.equals("randomize")) studio.params.randomizeStyle(rnd);
        else if (id.equals("reset")) studio.params.reset();
        else if (id.equals("placement")) studio.params.resetPlacement();
        else if (id.equals("new_seed")) studio.params.newComposition(rnd.nextInt(Params.MAX_SEED + 1));
        else if (id.equals("new_colorSeed")) studio.params.set("colorSeed", rnd.nextInt(Params.MAX_SEED + 1));
      }
      changedAll();
    }
  }

  /** ESC would close the window. */
  public void windowKey(PApplet app, GWinData data, processing.event.KeyEvent e) {
    if (app.key == ESC) app.key = 0;
  }

  // ---- behaviour ---------------------------------------------------------------

  String selectedKey(int type) {
    return type == 0 ? Params.rosetteKey(studio.selectedRosette) : Params.wheelKey(studio.selectedWheel);
  }

  void apply(String key, double v) {
    synchronized (studio) { studio.params.setStepped(key, v); }
    studio.changed();
  }

  /** Widgets follow in the next frame. */
  void changedAll() {
    studio.changed();
    refreshRequested = true;
  }

  /** Any change of the base color also switches to the generated palette. */
  void setBaseColor(int rgb, boolean updateSliders) {
    synchronized (studio) {
      studio.params.baseColor = rgb;
      studio.params.set("palette", Palette.names().length - 1);
    }
    studio.changed();
    refresh(updateSliders);
  }

  /** Applies edited text fields once they lose focus. */
  void commitFields() {
    for (String key : fields.keySet()) {
      GTextField f = fields.get(key);
      String t = f.getText().trim();
      if (!f.hasFocus() && committed.containsKey(key) && !t.equals(committed.get(key))) {
        commit(key, t);
        return;
      }
    }
  }

  void commit(String key, String t) {
    if (key.equals("baseColor")) {
      String h = t.startsWith("#") ? t.substring(1) : t;
      if (h.matches("[0-9a-fA-F]{6}")) { setBaseColor(Integer.parseInt(h, 16), true); return; }
      status = "Not a hex color: " + t;
    } else {
      try {
        double v = Double.parseDouble(t.replace(',', '.'));
        if (key.equals("seed")) {               // a new composition starts without manual placement
          synchronized (studio) { studio.params.newComposition((int) Math.rint(v)); }
          changedAll();
        } else apply(key, v);
      }
      catch (NumberFormatException e) { status = "Not a number: " + t; }
    }
    synchronized (studio) { showField(key, studio.params); }
  }

  /** Copies all parameter values into the widgets. */
  void refresh(boolean updateHsb) {
    Params p;
    synchronized (studio) { p = new Params(studio.params); }
    updating = true;
    for (SliderRow s : sliders) if (s.key != null) show(s, p.f(s.key));
    for (String k : lists.keySet()) lists.get(k).setSelected(p.i(k));
    for (String k : fields.keySet()) showField(k, p);
    for (int t = 0; t < 2; t++) {
      select[t].setSelected(t == 0 ? studio.selectedRosette : studio.selectedWheel);
      show(place[t][0], p.f(selectedKey(t) + "X"));
      show(place[t][1], p.f(selectedKey(t) + "Y"));
      show(place[t][2], p.f(selectedKey(t) + "Zoom"));
    }
    show(overview, studio.overview);
    if (updateHsb) {
      int c = p.baseColor;
      float[] v = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
      for (int i = 0; i < 3; i++) show(hsb[i], v[i] * (i == 0 ? 360 : 100));
    }
    updating = false;
  }

  void show(SliderRow s, float v) {
    if (s.shown == v) return;
    s.shown = v;
    s.widget.setValue(v);
  }

  /** Shows the current, validated value in a text field. */
  void showField(String key, Params p) {
    String t = key.equals("baseColor") ? Palette.hex(p.baseColor)
      : Params.DEFS.get(key).integer ? "" + p.i(key) : whole(p.get(key));
    GTextField f = fields.get(key);
    if (!t.equals(f.getText())) {
      if (f.hasFocus()) f.setFocus(false);    // G4P fails when the text of an active field changes
      f.setText(t);
    }
    committed.put(key, t);
  }

  void toggleExport() {
    if (studio.isExporting()) { studio.cancelExport(); return; }
    if (!png.isSelected() && !tiff.isSelected()) { status = "Select PNG and/or TIFF first"; return; }
    buttons.get("export").setText("Cancel");
    progress = 0;
    status = "Rendering...";
    studio.startExport(png.isSelected(), tiff.isSelected());
  }

  // ---- calls from other threads ---------------------------------------------------

  void requestRefresh() { refreshRequested = true; }
  void requestExport() { exportRequested = true; }
  void reveal() { window.setVisible(true); }

  public void exportProgress(double f, String msg) {
    progress = (float) f;
    status = msg;
  }

  public void exportDone(String msg, boolean error) {
    progress = 0;
    status = msg;
    exportFinished = true;
  }

  public void jsonSelected(File f) {
    if (f == null) return;
    try {
      studio.load(f);
      status = "Loaded " + f.getName();
      refreshRequested = true;
    }
    catch (Exception e) { status = "Could not load file: " + e.getMessage(); }
  }

  public void folderSelected(File f) {
    if (f == null) return;
    studio.folder = f;
    status = "Folder: " + f.getName();
  }
}
