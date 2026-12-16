import java.awt.*;
public class HeadCheck {
  public static void main(String[] a) throws Exception {
    System.out.println("headless=" + GraphicsEnvironment.isHeadless());
    GraphicsConfiguration gc = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
    Rectangle b = gc.getBounds();
    Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
    System.out.println("screen=" + b + " insets=" + in + " dpi=" + Toolkit.getDefaultToolkit().getScreenResolution());
  }
}
