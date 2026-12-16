import com.moyue.reader.ui.Ui;
import javax.swing.*;
import java.awt.*;
public class LabelDiag2 {
  public static void main(String[] a) throws Exception {
    Ui.install();
    String desc = "选择预设主题，或分别调整背景与文字色。修改背景时，字色会按明暗自动适配为清晰深色或浅色。";
    Font f = Ui.font(12.5f, Font.PLAIN);
    for (int w : new int[]{416, 360, 330, 320, 312, 300, 280}) {
      JLabel l = new JLabel("<html><div style='width:" + w + "px;line-height:1.58'>" + desc + "</div></html>");
      l.setFont(f);
      Dimension d = l.getPreferredSize();
      System.out.println("cssWidth=" + w + " pref=" + d + " lines=" + (d.height / 18));
    }
    // no explicit width, constrained by size
    JLabel l = new JLabel("<html><div style='line-height:1.58'>" + desc + "</div></html>");
    l.setFont(f);
    System.out.println("nowidth pref=" + l.getPreferredSize());
    // test with width:100% inside a sized panel? skip
  }
}
