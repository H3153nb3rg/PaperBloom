import g4p_controls.*;
import processing.core.PApplet;
import processing.event.MouseEvent;

/** Drop-down list that opens with a click anywhere on its closed row, not only on the button. */
public class ClickList extends GDropList {
  private boolean armed;                              // pressed on the closed row
  private boolean justOpened;                         // the click after opening must not close it

  public ClickList(PApplet app, float x, float y, float w, float h, int rows, float buttonWidth) {
    super(app, x, y, w, h, rows, buttonWidth);
  }

  @Override
  public void mouseEvent(MouseEvent event) {
    int action = event.getAction();
    if (action == MouseEvent.PRESS) {
      // Another open list may cover this one; then the press belongs to that list
      armed = visible && enabled && available && !expanded
        && !(focusIsWith instanceof GDropList) && overClosedRow();
      justOpened = false;
    }
    if (action == MouseEvent.CLICK && justOpened) {
      justOpened = false;
      return;
    }
    super.mouseEvent(event);
    if (action == MouseEvent.RELEASE && armed) {
      armed = false;
      if (!expanded && overClosedRow()) {
        buttonShowListHandler(null, null);
        justOpened = true;
      }
    }
  }

  private boolean overClosedRow() {
    calcTransformedOrigin(winApp.mouseX, winApp.mouseY);
    return whichHotSpot(ox, oy) == CLOSED_SURFACE;
  }
}
