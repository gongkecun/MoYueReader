import com.moyue.reader.ui.Ui;
import javax.swing.*;
import java.awt.*;
public class LabelDiag {
  public static void main(String[] a) throws Exception {
    Ui.install();
    String desc = "选择预设主题，或分别调整背景与文字色。修改背景时，字色会按明暗自动适配为清晰深色或浅色。";
    Font f = Ui.font(12.5f, Font.PLAIN);
    System.out.println("font=" + f + " fmHeight=" + new JLabel().getFontMetrics(f).getHeight());
    JLabel l = new JLabel("<html><div style='width:416px;line-height:1.58'>" + desc + "</div></html>");
    l.setFont(f);
    System.out.println("pref=" + l.getPreferredSize());
    JLabel plain = new JLabel(desc);
    plain.setFont(f);
    System.out.println("plainPref=" + plain.getPreferredSize());
    // layout at 416 width
    l.setSize(416, 100);
    System.out.println("after setSize pref=" + l.getPreferredSize());
    com.moyue.reader.ui.CardPanel cp = new com.moyue.reader.ui.CardPanel(null);
    cp.setLayout(new BoxLayout(cp, BoxLayout.Y_AXIS));
    cp.padding(22).radius(16);
    JLabel t = new JLabel("背景与字色");
    t.setFont(Ui.font(16f, Font.BOLD));
    cp.add(t);
    cp.add(l);
    cp.setSize(460, 300);
    cp.doLayout();
    System.out.println("card insets=" + cp.getInsets() + " cardSize=" + cp.getSize());
    System.out.println("title bounds=" + t.getBounds());
    System.out.println("desc bounds=" + l.getBounds());
  }
}
