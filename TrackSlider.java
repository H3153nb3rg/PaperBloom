import g4p_controls.*;
import processing.core.PApplet;
import processing.event.MouseEvent;

/**
 * Slider that jumps to the pointer when its track is pressed and can be dragged
 * on from there. The original GSlider gives up the focus on release, before the
 * click arrives, so clicks on the track have no effect.
 */
public class TrackSlider extends GSlider {

  public TrackSlider(PApplet app, float x, float y, float w, float h, float trackWidth) {
    super(app, x, y, w, h, trackWidth);
  }

  @Override
  public void mouseEvent(MouseEvent event) {
    if (event.getAction() == MouseEvent.PRESS && visible && enabled && available
      && focusIsWith != this && z >= focusObjectZ()) {
      calcTransformedOrigin(winApp.mouseX, winApp.mouseY);
      boolean inside = ox >= 0 && ox <= width && oy >= 0 && oy <= height;
      if (inside && whichHotSpot(ox, oy) != THUMB_SPOT) {
        takeFocus();
        downHotSpot = THUMB_SPOT;                     // following drag events move the thumb
        status = PRESS_CONTROL;
        offset = 0;
        float t = (ox - width / 2) / trackLength + 0.5f;
        parametricTarget = calcParametricTarget(Math.max(0, Math.min(1, t)));
        bufferInvalid = true;
        return;
      }
    }
    super.mouseEvent(event);
  }
}
