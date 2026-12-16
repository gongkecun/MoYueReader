import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
public class Crop {
  public static void main(String[] a) throws Exception {
    BufferedImage im = ImageIO.read(new File(a[0]));
    int x=Integer.parseInt(a[1]), y=Integer.parseInt(a[2]);
    int w=(a.length>3?Integer.parseInt(a[3]):im.getWidth()-x);
    int h=(a.length>4?Integer.parseInt(a[4]):im.getHeight()-y);
    BufferedImage out = new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
    out.getGraphics().drawImage(im, 0,0,w,h, x,y,x+w,y+h, null);
    ImageIO.write(out,"png",new File(a[5]));
  }
}
