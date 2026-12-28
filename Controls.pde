/**
 * Control window built with ControlP5. All widgets are generated from the
 * registry in Params.java. ControlP5 is not thread safe, so widgets are only
 * touched from this window's own draw loop; other threads set request flags.
 */
 
 import java.util.LinkedHashMap;
 
public class SettingsWindow extends PApplet implements Studio.Listener {
  static final int LABEL_X = 14, FIELD_X = 210, FIELD_W = 290, ROW_H = 30, BOX_H = 20, TOP = 46;

  ControlP5 cp5;
  final java.util.Random rnd = new java.util.Random();
  final HashMap<String, Slider> sliders = new HashMap<String, Slider>();
  final HashMap<String, ScrollableList> lists = new HashMap<String, ScrollableList>();
  final HashMap<String, Textfield> fields = new HashMap<String, Textfield>();
  final HashMap<String, String> committed = new HashMap<String, String>();   // last applied field text
  final Slider[] hsb = new Slider[3];
  final Slider[][] place = new Slider[2][3];  // [rosette, wheel][x, y, zoom] of the selected element
  final ScrollableList[] select = new ScrollableList[2];
  Slider overview;
  Toggle png, tiff;
  Button exportButton;

  boolean updating = true;                    // true while widgets are set from code
  volatile boolean refreshRequested, exportRequested, exportFinished;
  volatile String status = "Ready";
  volatile float progress;

  public void settings() {
    size(520, 640);
  }

  public void setup() {
    surface.setTitle("PaperBloom controls");
    frameRate(30);
    textFont(createFont("SansSerif", 12));
    cp5 = new ControlP5(this);
    cp5.setFont(createFont("SansSerif", 12));
    buildTabs();
    buildFooter();
    refresh();
    studio.setListener(this);
    cp5.getTab("Composition").bringToFront();
  }

  // ---- building the window ---------------------------------------------------

  void buildTabs() {
    LinkedHashMap<String, Integer> rows = new LinkedHashMap<String, Integer>();
    ArrayList<Object[]> dropdowns = new ArrayList<Object[]>();
    for (Params.Def d : Params.DEFS.values()) {
      if (d.group.equals(Params.HIDDEN)) continue;
      if (!rows.containsKey(d.group)) {
        // ControlP5 always has a "default" tab, it becomes the first page
        Tab t = rows.isEmpty() ? cp5.getTab("default") : cp5.addTab(d.group);
        t.setLabel(d.group);
        t.setWidth(d.group.length() > 8 ? 92 : 64);
        t.setHeight(24);
        rows.put(d.group, 0);
      }
      String tab = d.group.equals("Print") ? "default" : d.group;
      int row = rows.get(d.group), y = TOP + row * ROW_H;
      addLabel(d.key, d.label, tab, y);
      if (d.choices != null) dropdowns.add(new Object[] {d, tab, y});
      else if (usesField(d)) addField(d, tab, y);
      else addSlider(d, tab, y);
      row++;
      if (d.key.equals("harmony")) row = addBaseColor(tab, row);
      rows.put(d.group, row);
    }
    addViewControls("Composition", rows.get("Composition"));
    addPlacement(0, "Rosette", rows.get("Rosette"));
    addPlacement(1, "Wheel", rows.get("Wheel"));
    // Dropdowns come last and bottom up, so an open list covers everything below it
    for (int i = dropdowns.size() - 1; i >= 0; i--) {
      Object[] o = dropdowns.get(i);
      addDropdown((Params.Def) o[0], (String) o[1], (Integer) o[2]);
    }
  }

  void addViewControls(String tab, int row) {
    int y = TOP + row * ROW_H;
    addLabel("overview", "Overview (preview only)", tab, y);
    overview = newSlider("overview", tab, y, 1, 4, 1, 2);
    overview.addListener(new ControlListener() {
      public void controlEvent(ControlEvent e) {
        if (updating) return;
        studio.overview = overview.getValue();
        studio.changed();
      }
    });
    addButton("placement", "Reset zoom and placement", FIELD_X, y + ROW_H, FIELD_W, tab, new Runnable() {
      public void run() {
        synchronized (studio) { studio.params.resetPlacement(); }
        changedAll();
      }
    });
  }

  /** Position and zoom sliders for one selectable rosette (type 0) or wheel (type 1). */
  void addPlacement(final int type, String tab, int row) {
    String[] names = {"Center X (%)", "Center Y (%)", "Zoom"};
    final String[] suffix = {"X", "Y", "Zoom"};
    for (int i = 0; i < 3; i++) {
      final int k = i;
      int y = TOP + (row + 1 + i) * ROW_H;
      addLabel("place_" + type + i, names[i], tab, y);
      place[type][i] = newSlider("place_" + type + i, tab, y, i < 2 ? -200 : 0.2, i < 2 ? 200 : 4, i < 2 ? 0 : 1, i < 2 ? 0 : 2);
      place[type][i].addListener(new ControlListener() {
        public void controlEvent(ControlEvent e) {
          if (updating) return;
          studio.placementTouched = System.currentTimeMillis();
          apply(selectedKey(type) + suffix[k], place[type][k].getValue());
        }
      });
    }
    int y = TOP + row * ROW_H, n = type == 0 ? Params.MAX_ROSETTES : Params.MAX_WHEELS;
    addLabel("select_" + type, "Move and zoom", tab, y);
    String[] items = new String[n];
    for (int i = 0; i < n; i++) items[i] = tab + " " + (i + 1);
    final ScrollableList l = newDropdown("select_" + type, items, y);
    l.addListener(new ControlListener() {
      public void controlEvent(ControlEvent e) {
        if (updating) return;
        int i = (int) l.getValue();
        if (type == 0) studio.selectedRosette = i; else studio.selectedWheel = i;
        studio.placementTouched = System.currentTimeMillis();
        refresh();
      }
    });
    l.moveTo(tab);
    select[type] = l;
  }

  String selectedKey(int type) {
    return type == 0 ? Params.rosetteKey(studio.selectedRosette) : Params.wheelKey(studio.selectedWheel);
  }

  /** Values that are usually typed get a text field instead of a slider. */
  boolean usesField(Params.Def d) {
    return d.max == Params.MAX_SEED || d.key.equals("dpi") || d.key.startsWith("custom");
  }

  void addLabel(String id, String text, String tab, int y) {
    Textlabel l = cp5.addTextlabel("label_" + id);
    l.setText(text);
    l.setPosition(LABEL_X, y + 2);
    l.moveTo(tab);
  }

  Slider newSlider(String id, String tab, int y, float lo, float hi, float v, int decimals) {
    // The prefix prevents ControlP5 from binding widgets to PApplet members by name
    Slider s = cp5.addSlider("p_" + id);
    s.setPosition(FIELD_X, y);
    s.setSize(FIELD_W, BOX_H);
    s.setRange(lo, hi);
    s.setValue(v);
    s.setDecimalPrecision(decimals);
    s.setCaptionLabel("");
    s.moveTo(tab);
    return s;
  }

  void addSlider(final Params.Def d, String tab, int y) {
    final Slider s = newSlider(d.key, tab, y, (float) d.min, (float) d.max, (float) d.def, Params.step(d) == 1 ? 0 : 2);
    s.addListener(new ControlListener() {
      public void controlEvent(ControlEvent e) {
        if (!updating) apply(d.key, s.getValue());
      }
    });
    sliders.put(d.key, s);
  }

  void addField(final Params.Def d, String tab, int y) {
    boolean seed = d.max == Params.MAX_SEED;
    Textfield f = cp5.addTextfield("p_" + d.key);
    f.setPosition(FIELD_X, y);
    f.setSize(seed ? FIELD_W - 80 : FIELD_W, BOX_H);
    f.setAutoClear(false);
    f.setCaptionLabel("");
    f.moveTo(tab);
    fields.put(d.key, f);
    if (seed) addButton("new_" + d.key, "New", FIELD_X + FIELD_W - 72, y, 72, tab, new Runnable() {
      public void run() {
        applySeed(d.key, rnd.nextInt(Params.MAX_SEED + 1));
        refresh();
      }
    });
  }

  ScrollableList newDropdown(String id, String[] items, int y) {
    ScrollableList l = cp5.addScrollableList("p_" + id);
    l.setPosition(FIELD_X, y);
    l.setBarHeight(BOX_H);
    l.setItemHeight(BOX_H);
    l.setSize(FIELD_W, BOX_H * (items.length + 1));
    l.setType(ScrollableList.DROPDOWN);
    l.setItems(items);
    l.close();
    return l;
  }

  void addDropdown(final Params.Def d, String tab, int y) {
    final ScrollableList l = newDropdown(d.key, d.choices, y);
    l.addListener(new ControlListener() {
      public void controlEvent(ControlEvent e) {
        if (updating) return;
        apply(d.key, l.getValue());
        // Choosing a harmony only makes sense for generated palettes
        if (d.key.equals("harmony")) useGeneratedPalette();
      }
    });
    l.moveTo(tab);
    lists.put(d.key, l);
  }

  /** Hex field plus HSB sliders for the base color; returns the next free row. */
  int addBaseColor(String tab, int row) {
    int y = TOP + row * ROW_H;
    addLabel("base_hex", "Base color (hex)", tab, y);
    Textfield f = cp5.addTextfield("p_baseColor");
    f.setPosition(FIELD_X, y);
    f.setSize(FIELD_W, BOX_H);
    f.setAutoClear(false);
    f.setCaptionLabel("");
    f.moveTo(tab);
    fields.put("baseColor", f);
    String[] names = {"Base hue", "Base saturation", "Base brightness"};
    for (int i = 0; i < 3; i++) {
      y = TOP + (row + 1 + i) * ROW_H;
      addLabel("base_" + i, names[i], tab, y);
      hsb[i] = newSlider("base_" + i, tab, y, 0, i == 0 ? 360 : 100, 50, 0);
      hsb[i].addListener(new ControlListener() {
        public void controlEvent(ControlEvent e) {
          if (updating) return;
          int c = java.awt.Color.HSBtoRGB(hsb[0].getValue() / 360, hsb[1].getValue() / 100, hsb[2].getValue() / 100);
          setBaseColor(c & 0xFFFFFF, false);
        }
      });
    }
    return row + 4;
  }

  Button addButton(String id, String text, int x, int y, int w, String tab, final Runnable action) {
    Button b = cp5.addButton("b_" + id);
    b.setPosition(x, y);
    b.setSize(w, BOX_H);
    b.setCaptionLabel(text);
    b.addListener(new ControlListener() {
      public void controlEvent(ControlEvent e) {
        if (!updating) action.run();
      }
    });
    b.moveTo(tab);
    return b;
  }

  Toggle addCheck(String text, int x, int y) {
    Toggle t = cp5.addToggle("t_" + text);
    t.setPosition(x, y);
    t.setSize(BOX_H, BOX_H);
    t.setCaptionLabel("");
    t.setState(true);
    t.moveTo("global");
    return t;
  }

  /** The "global" tab stays visible on every page. */
  void buildFooter() {
    int y = height - 88;
    addButton("randomize", "Randomize style", 14, y, 156, "global", new Runnable() {
      public void run() {
        synchronized (studio) { studio.params.randomizeStyle(rnd); }
        changedAll();
      }
    });
    addButton("reset", "Reset", 180, y, 156, "global", new Runnable() {
      public void run() {
        synchronized (studio) { studio.params.reset(); }
        changedAll();
      }
    });
    addButton("load", "Load JSON", 346, y, 156, "global", new Runnable() {
      public void run() { selectInput("Load a JSON sidecar", "jsonSelected"); }
    });
    y += 28;
    png = addCheck("PNG", 14, y);
    tiff = addCheck("TIFF", 80, y);
    addButton("folder", "Folder", 180, y, 156, "global", new Runnable() {
      public void run() { selectFolder("Export folder", "folderSelected"); }
    });
    exportButton = addButton("export", "Export", 346, y, 156, "global", new Runnable() {
      public void run() { toggleExport(); }
    });
  }

  // ---- drawing ---------------------------------------------------------------

  public void draw() {
    if (refreshRequested) { refreshRequested = false; refresh(); }
    if (exportRequested) { exportRequested = false; toggleExport(); }
    if (exportFinished) { exportFinished = false; exportButton.setCaptionLabel("Export"); }
    commitFields();

    background(38);
    int y = height - 148;
    stroke(80);
    line(0, y, width, y);
    double[] mm;
    int[] px;
    int[] swatches;
    synchronized (studio) {
      mm = studio.params.sizeMm();
      px = studio.params.sizePx();
      swatches = new Palette(studio.params).colors;
    }
    noStroke();
    fill(225);
    textAlign(LEFT, BASELINE);
    text(nf(mm[0]) + " x " + nf(mm[1]) + " mm  =  " + px[0] + " x " + px[1] + " px, sRGB", 14, y + 22);
    for (int i = 0; i < 6; i++) {
      fill(0xFF000000 | swatches[i]);
      rect(14 + i * 82, y + 32, 78, 18);
    }
    fill(225);
    text("PNG", 40, height - 46);
    text("TIFF", 106, height - 46);

    // Progress bar with status text
    fill(60);
    rect(14, height - 28, width - 28, 18);
    fill(0, 116, 217);
    rect(14, height - 28, (width - 28) * progress, 18);
    fill(255);
    text(status, 20, height - 15);
  }

  String nf(double v) {
    return String.format("%.0f", v);
  }

  // ---- behaviour ---------------------------------------------------------------

  void apply(String key, double v) {
    synchronized (studio) { studio.params.setStepped(key, v); }
    studio.changed();
  }

  /** A new composition seed starts without manual placement. */
  void applySeed(String key, int v) {
    if (!key.equals("seed")) { apply(key, v); return; }
    synchronized (studio) { studio.params.newComposition(v); }
    studio.changed();
  }

  void changedAll() {
    studio.changed();
    refresh();
  }

  void useGeneratedPalette() {
    synchronized (studio) { studio.params.set("palette", Palette.names().length - 1); }
    changedAll();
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

  /** Applies edited text fields once they lose focus; Enter commits right away. */
  void commitFields() {
    for (String key : fields.keySet()) {
      Textfield f = fields.get(key);
      String t = f.getText().trim();
      if (!f.isFocus() && !t.equals(committed.get(key))) { commit(key, t); return; }
    }
  }

  void commit(String key, String t) {
    if (key.equals("baseColor")) {
      String h = t.startsWith("#") ? t.substring(1) : t;
      if (h.matches("[0-9a-fA-F]{6}")) setBaseColor(Integer.parseInt(h, 16), true);
      else refresh();                         // invalid input: restore the old text
      return;
    }
    try {
      double v = Double.parseDouble(t.replace(',', '.'));
      if (key.equals("seed")) {
        applySeed(key, (int) Math.rint(v));
        refresh();
        return;
      }
      apply(key, v);
    }
    catch (NumberFormatException e) { status = "Not a number: " + t; }
    synchronized (studio) { showField(key, studio.params); }
  }

  public void keyPressed() {
    if (key != ENTER && key != RETURN) return;
    for (Textfield f : fields.values()) if (f.isFocus()) f.setFocus(false);
  }

  void refresh() { refresh(true); }

  /** Shows the current, validated value in a text field. */
  void showField(String key, Params p) {
    String t = key.equals("baseColor") ? Palette.hex(p.baseColor)
      : Params.DEFS.get(key).integer ? "" + p.i(key) : nf(p.get(key));
    fields.get(key).setText(t);
    committed.put(key, t);
  }

  /** Copies all parameter values into the widgets. */
  void refresh(boolean updateHsb) {
    Params p;
    synchronized (studio) { p = new Params(studio.params); }
    updating = true;
    for (String k : sliders.keySet()) sliders.get(k).setValue(p.f(k));
    for (String k : lists.keySet()) {
      ScrollableList l = lists.get(k);
      l.setValue(p.i(k));
      l.setCaptionLabel(p.choice(k));
    }
    for (String k : fields.keySet()) showField(k, p);
    for (int t = 0; t < 2; t++) {
      int i = t == 0 ? studio.selectedRosette : studio.selectedWheel;
      select[t].setValue(i);
      select[t].setCaptionLabel((t == 0 ? "Rosette " : "Wheel ") + (i + 1));
      String k = selectedKey(t);
      place[t][0].setValue(p.f(k + "X"));
      place[t][1].setValue(p.f(k + "Y"));
      place[t][2].setValue(p.f(k + "Zoom"));
    }
    overview.setValue(studio.overview);
    if (updateHsb) {
      int c = p.baseColor;
      float[] v = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
      for (int i = 0; i < 3; i++) hsb[i].setValue(round(v[i] * (i == 0 ? 360 : 100)));
    }
    updating = false;
  }

  void toggleExport() {
    if (studio.isExporting()) { studio.cancelExport(); return; }
    if (!png.getState() && !tiff.getState()) { status = "Select PNG and/or TIFF first"; return; }
    exportButton.setCaptionLabel("Cancel");
    progress = 0;
    status = "Rendering...";
    studio.startExport(png.getState(), tiff.getState());
  }

  // ---- calls from other threads ---------------------------------------------------

  void requestRefresh() { refreshRequested = true; }
  void requestExport() { exportRequested = true; }
  void reveal() { surface.setVisible(true); }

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

  /** Closing this window (or pressing ESC here) hides it; the sketch keeps running. */
  public void exit() { surface.setVisible(false); }
}
