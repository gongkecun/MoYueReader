package com.moyue.reader.ui;

import com.moyue.reader.model.BookRecord;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** Small, consistent modal dialogs for rename/delete/errors. */
public final class AppDialogs {
    private AppDialogs() {
    }

    private static JDialog baseDialog(Component parent, String title, int width) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        final JDialog dialog = owner instanceof java.awt.Frame
                ? new JDialog((java.awt.Frame) owner, title, true)
                : owner instanceof java.awt.Dialog
                ? new JDialog((java.awt.Dialog) owner, title, true)
                : new JDialog((java.awt.Frame) null, title, true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        dialog.getRootPane().registerKeyboardAction(new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialog.dispose();
            }
        }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        return dialog;
    }

    private static void present(JDialog dialog, Component parent, int width) {
        dialog.pack();
        Dimension size = dialog.getSize();
        dialog.setSize(Math.max(Ui.s(width), size.width), size.height);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    public static String promptText(Component parent, String title, String message, String initial,
                                    String confirmLabel) {
        final JDialog dialog = baseDialog(parent, title, 430);
        final String[] result = {null};
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Ui.SURFACE);
        root.setBorder(BorderFactory.createEmptyBorder(Ui.s(24), Ui.s(26), Ui.s(20), Ui.s(26)));

        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
        JLabel heading = new JLabel(title);
        heading.setFont(Ui.font(19f, Font.BOLD));
        heading.setForeground(Ui.INK);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel desc = new JLabel(message);
        desc.setFont(Ui.font(13f, Font.PLAIN));
        desc.setForeground(Ui.MUTED);
        desc.setBorder(BorderFactory.createEmptyBorder(Ui.s(6), 0, Ui.s(14), 0));
        desc.setAlignmentX(Component.LEFT_ALIGNMENT);
        texts.add(heading);
        texts.add(desc);

        final JTextField field = new JTextField(initial == null ? "" : initial);
        field.setFont(Ui.font(15f, Font.PLAIN));
        field.setForeground(Ui.INK);
        field.setBackground(Color.WHITE);
        field.setCaretColor(Ui.ACCENT);
        field.setSelectionColor(Ui.ACCENT_LINE);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Ui.BORDER_STRONG, 1, true),
                BorderFactory.createEmptyBorder(Ui.s(9), Ui.s(12), Ui.s(9), Ui.s(12))));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(44)));
        field.setPreferredSize(new Dimension(Ui.s(360), Ui.s(42)));

        final JLabel error = new JLabel(" ");
        error.setFont(Ui.font(12f, Font.PLAIN));
        error.setForeground(Ui.DANGER);
        error.setBorder(BorderFactory.createEmptyBorder(Ui.s(6), 0, Ui.s(4), 0));
        error.setAlignmentX(Component.LEFT_ALIGNMENT);
        texts.add(field);
        texts.add(error);
        root.add(texts, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, Ui.s(8), 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(Ui.s(10), 0, 0, 0));
        PillButton cancel = PillButton.secondary("取消", null).padding(18, 9).font(13.5f, false);
        final PillButton confirm = PillButton.primary(confirmLabel, null).padding(20, 9).font(13.5f, true);
        buttons.add(cancel);
        buttons.add(confirm);
        root.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(root);
        dialog.getRootPane().setDefaultButton(confirm);

        final Runnable validateAndAccept = new Runnable() {
            @Override
            public void run() {
                String value = field.getText() == null ? "" : field.getText().trim();
                if (value.isEmpty()) {
                    error.setText("书名不能为空");
                    field.requestFocusInWindow();
                    return;
                }
                if (value.length() > 100) {
                    error.setText("书名不能超过 100 个字符");
                    return;
                }
                result[0] = value;
                dialog.dispose();
            }
        };
        confirm.addActionListener(e -> validateAndAccept.run());
        cancel.addActionListener(e -> dialog.dispose());
        field.addActionListener(e -> validateAndAccept.run());
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                error.setText(" ");
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                error.setText(" ");
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                error.setText(" ");
            }
        });
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                field.requestFocusInWindow();
                field.selectAll();
            }
        });
        present(dialog, parent, 430);
        return result[0];
    }

    public static boolean confirm(Component parent, String title, String message, String confirmLabel, boolean danger) {
        final JDialog dialog = baseDialog(parent, title, 430);
        final boolean[] result = {false};
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Ui.SURFACE);
        root.setBorder(BorderFactory.createEmptyBorder(Ui.s(24), Ui.s(26), Ui.s(20), Ui.s(26)));

        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
        JLabel heading = new JLabel(title);
        heading.setFont(Ui.font(19f, Font.BOLD));
        heading.setForeground(Ui.INK);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel desc = new JLabel("<html><div style='width:330px;line-height:1.5'>" + escape(message) + "</div></html>");
        desc.setFont(Ui.font(13.5f, Font.PLAIN));
        desc.setForeground(Ui.INK_SOFT);
        desc.setBorder(BorderFactory.createEmptyBorder(Ui.s(10), 0, Ui.s(8), 0));
        desc.setAlignmentX(Component.LEFT_ALIGNMENT);
        texts.add(heading);
        texts.add(desc);
        root.add(texts, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, Ui.s(8), 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(Ui.s(14), 0, 0, 0));
        PillButton cancel = PillButton.secondary("取消", null).padding(18, 9).font(13.5f, false);
        final PillButton confirm = (danger ? PillButton.danger(confirmLabel, null) : PillButton.primary(confirmLabel, null))
                .padding(20, 9).font(13.5f, true);
        buttons.add(cancel);
        buttons.add(confirm);
        root.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(root);
        dialog.getRootPane().setDefaultButton(confirm);
        cancel.addActionListener(e -> dialog.dispose());
        confirm.addActionListener(e -> {
            result[0] = true;
            dialog.dispose();
        });
        present(dialog, parent, 430);
        return result[0];
    }

    public static void message(Component parent, String title, String message) {
        confirm(parent, title, message, "知道了", false);
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
    }
}
