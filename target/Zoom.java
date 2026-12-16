import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
public class Zoom {
  public static void main(String[] a) throws Exception {
    BufferedImage im = ImageIO.read(new File(a[0]));
    int x=Integer.parseInt(a[1]), y=Integer.parseInt(a[2]), w=Integer.parseInt(a[3]), h=Integer.parseInt(a[4]), f=Integer.parseInt(a[5]);
    BufferedImage out = new BufferedImage(w*f,h*f,BufferedImage.TYPE_INT_RGB);
    for (int j=0;j<h*f;j++) for (int i=0;i<w*f;i++) out.setRGB(i,j,im.getRGB(x+i/f,y+j/f));
    ImageIO.write(out,"png",new File(a[6]));
  }
}
