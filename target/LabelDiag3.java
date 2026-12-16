import javax.swing.*;
import java.awt.*;
public class LabelDiag3 {
  public static void main(String[] a) throws Exception {
    String desc = "选择预设主题，或分别调整背景与文字色。修改背景时，字色会按明暗自动适配为清晰深色或浅色。";
    for (float size : new float[]{11f, 12.5f, 14f, 18f}) {
      Font f = new Font("Microsoft YaHei UI", Font.PLAIN, Math.round(size));
      JLabel l = new JLabel("<html><div style='width:320px'>" + desc + "</div></html>");
      l.setFont(f);
      Dimension d = l.getPreferredSize();
      System.out.println("font=" + f.getSize() + " pref=" + d + " lines=" + (d.height / Math.max(1, d.height / 2)));
    }
  }
}
