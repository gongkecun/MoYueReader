package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.core.BossKey;
import com.moyue.reader.core.GlobalHotkeyManager;
import com.moyue.reader.core.ThemeUtil;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.PageTurnMode;
import com.moyue.reader.model.SettingsTag;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JColorChooser;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Reusable settings surface. Instantiated as a full page from the bookshelf and as a live drawer
 * inside the reader; both instances share the same AppContext and stay synchronised.
 */
public final class SettingsPanel extends JPanel {
    private static final int FULL_CARD_WIDTH = 460;
    private static final int COMPACT_CARD_WIDTH = 344;

    private final AppContext ctx;
    private final Object origin;
    private final boolean compact;
    private final int cardW;
    private final int innerW;
    private final int descW;
    private final int windowChipW;
    private boolean refreshing;

    private final List<SettingsWidgets.ThemeSwatch> themeSwatches = new ArrayList<SettingsWidgets.ThemeSwatch>();
    private final List<SettingsWidgets.WindowChip> windowChips = new ArrayList<SettingsWidgets.WindowChip>();
    private final List<CardPanel> cards = new ArrayList<CardPanel>();
    private JPanel contentPanel;
    private SettingsWidgets.ColorWellButton bgWell;
    private SettingsWidgets.ColorWellButton textWell;
    private JLabel contrastLabel;
    private SettingsWidgets.SwitchToggle autoTextSwitch;
    private SettingsWidgets.SwitchToggle showTimeSwitch;
    private JComboBox<FontCatalog.Option> fontCombo;
    private JLabel fontDescLabel;
    private SettingsWidgets.MiniSlider sizeSlider;
    private SettingsWidgets.MiniSlider lineSlider;
    private JLabel sizeValue;
    private JLabel lineValue;
    private SettingsWidgets.OptionToggle pagedOption;
    private SettingsWidgets.OptionToggle smoothOption;
    private SettingsWidgets.KeyRecorder keyRecorder;
    private JLabel bossHint;
    private CardPanel bossCard;
    private String lastBossHint = "\u0000";
    private Timer sizeDebounce;
    private Timer lineDebounce;

    private final AppContext.SettingsListener listener = new AppContext.SettingsListener() {
        @Override
        public void onSettingsChanged(AppSettings settings, java.util.Set<SettingsTag> tags, Object source) {
            refreshFromSettings();
        }
    };

    public SettingsPanel(AppContext ctx, Object origin, boolean compact) {
        this.ctx = ctx;
        this.origin = origin;
        this.compact = compact;
        this.cardW = Ui.s(compact ? COMPACT_CARD_WIDTH : FULL_CARD_WIDTH);
        this.innerW = cardW - Ui.s(44);
        this.descW = innerW;
        this.windowChipW = (innerW - 3 * Ui.s(8)) / 2;

        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(Ui.BG);

        JPanel content = new ScrollableWrapPanel(cardW + Ui.s(24));
        contentPanel = content;
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(Ui.s(16), Ui.s(12), Ui.s(28), Ui.s(12)));
        buildCards(content);

        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scroll.getVerticalScrollBar().setUnitIncrement(Ui.s(44));
        add(scroll, BorderLayout.CENTER);

        sizeDebounce = new Timer(70, e -> applyFontSize(sizeSlider.getValue()));
        sizeDebounce.setRepeats(false);
        lineDebounce = new Timer(70, e -> applyLineHeight(lineSlider.getValue()));
        lineDebounce.setRepeats(false);
        refreshFromSettings();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        ctx.addSettingsListener(listener);
        refreshFromSettings();
    }

    @Override
    public void removeNotify() {
        if (sizeDebounce != null) {
            sizeDebounce.stop();
        }
        if (lineDebounce != null) {
            lineDebounce.stop();
        }
        ctx.removeSettingsListener(listener);
        super.removeNotify();
    }

    private void buildCards(JPanel content) {
        content.add(buildAppearanceCard());
        content.add(buildTypographyCard());
        content.add(buildPageModeCard());
        content.add(buildReadingInfoCard());
        content.add(buildWindowCard());
        content.add(buildBossKeyCard());
    }

    // ---------------------------------------------------------------------
    // Appearance
    // ---------------------------------------------------------------------

    private JComponent buildAppearanceCard() {
        CardPanel card = createCard("spark", "背景与字色",
                "选择预设主题，或分别调整背景与文字颜色。修改背景时，字色会按明暗自动适配为清晰深色或浅色。", null);
        JPanel swatchWrap = new JPanel(new WrapLayout(FlowLayout.CENTER, Ui.s(8), Ui.s(8)).withTargetWidth(innerW));
        swatchWrap.setOpaque(false);
        swatchWrap.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (final ThemeUtil.Preset preset : ThemeUtil.PRESETS) {
            final SettingsWidgets.ThemeSwatch swatch = new SettingsWidgets.ThemeSwatch(preset);
            swatch.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON1) {
                        applyPreset(preset);
                    }
                }
            });
            themeSwatches.add(swatch);
            swatchWrap.add(swatch);
        }
        card.add(fullWidth(swatchWrap));
        card.add(Box.createVerticalStrut(Ui.s(8)));

        bgWell = new SettingsWidgets.ColorWellButton();
        bgWell.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    chooseColor("选择背景颜色", ctx.settings().getBackgroundColor(), true);
                }
            }
        });
        PillButton bgPick = PillButton.secondary(null, "eyedropper").square(36).iconSize(17);
        bgPick.setToolTipText("从屏幕上拾取背景颜色");
        bgPick.getAccessibleContext().setAccessibleName("屏幕取色：背景颜色");
        bgPick.addActionListener(e -> pickFromScreen(true));
        JPanel bgRight = hbox(bgWell, Box.createHorizontalStrut(Ui.s(6)), bgPick);
        card.add(fullWidth(spread(label("背景颜色", 13f, Font.BOLD, Ui.INK_SOFT), bgRight)));
        card.add(Box.createVerticalStrut(Ui.s(8)));

        textWell = new SettingsWidgets.ColorWellButton();
        textWell.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    chooseColor("选择文字颜色", ctx.settings().getTextColor(), false);
                }
            }
        });
        PillButton textPick = PillButton.secondary(null, "eyedropper").square(36).iconSize(17);
        textPick.setToolTipText("从屏幕上拾取文字颜色");
        textPick.getAccessibleContext().setAccessibleName("屏幕取色：文字颜色");
        textPick.addActionListener(e -> pickFromScreen(false));
        JPanel textRight = hbox(textWell, Box.createHorizontalStrut(Ui.s(6)), textPick);
        card.add(fullWidth(spread(label("文字颜色", 13f, Font.BOLD, Ui.INK_SOFT), textRight)));
        card.add(Box.createVerticalStrut(Ui.s(12)));

        autoTextSwitch = new SettingsWidgets.SwitchToggle(true);
        autoTextSwitch.setOnChange(new Runnable() {
            @Override
            public void run() {
                if (refreshing) {
                    return;
                }
                final boolean on = autoTextSwitch.isSelected();
                ctx.updateSettings(origin, EnumSet.of(SettingsTag.APPEARANCE), new Consumer<AppSettings>() {
                    @Override
                    public void accept(AppSettings s) {
                        s.setAutoTextColor(on);
                        if (on) {
                            s.setTextColor(ThemeUtil.readableTextFor(s.getBackgroundColor()));
                        }
                    }
                });
            }
        });
        JPanel autoTexts = vbox(
                label("文字颜色随背景自动适配", 13f, Font.BOLD, Ui.INK),
                wrappedLabel("关闭后可保留完全自定义的字色", 11.5f, Font.PLAIN, Ui.MUTED, innerW - Ui.s(62)));
        card.add(fullWidth(spread(autoTexts, autoTextSwitch)));
        card.add(Box.createVerticalStrut(Ui.s(8)));

        contrastLabel = label("", 11.5f, Font.PLAIN, Ui.MUTED);
        card.add(fullWidthGrow(contrastLabel));
        return finishCard(card);
    }

    private void applyPreset(ThemeUtil.Preset preset) {
        if (refreshing) {
            return;
        }
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.APPEARANCE), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                s.setBackgroundColor(preset.background);
                s.setTextColor(preset.text);
                s.setAutoTextColor(true);
            }
        });
    }

    private void chooseColor(String title, String current, final boolean background) {
        if (refreshing) {
            return;
        }
        Color initial = ThemeUtil.parse(current, background ? Color.WHITE : Ui.INK);
        Color chosen = JColorChooser.showDialog(this, title, initial);
        if (chosen != null) {
            applyColor(ThemeUtil.toHex(chosen), background, true);
        }
    }

    private void pickFromScreen(final boolean background) {
        if (refreshing) {
            return;
        }
        Color picked = ScreenColorPicker.pick(this);
        if (picked != null) {
            applyColor(ThemeUtil.toHex(picked), background, true);
        }
    }

    private void applyColor(final String hex, final boolean background, boolean manual) {
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.APPEARANCE), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                if (background) {
                    s.setBackgroundColor(hex);
                    if (s.isAutoTextColor()) {
                        s.setTextColor(ThemeUtil.readableTextFor(hex));
                    }
                } else {
                    s.setTextColor(hex);
                    if (manual) {
                        s.setAutoTextColor(false);
                    }
                }
            }
        });
    }

    // ---------------------------------------------------------------------
    // Typography
    // ---------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private JComponent buildTypographyCard() {
        CardPanel card = createCard("book", "字体与排版",
                "阅读时可在右侧设置面板中实时调整，当前页的第一个字始终保持在原位。", null);

        card.add(fullWidth(label("字体样式", 12.5f, Font.BOLD, Ui.INK_SOFT)));
        card.add(Box.createVerticalStrut(Ui.s(6)));
        fontCombo = new JComboBox<FontCatalog.Option>(FontCatalog.options().toArray(new FontCatalog.Option[0]));
        fontCombo.setFont(Ui.font(13.5f, Font.PLAIN));
        fontCombo.setBackground(Color.WHITE);
        fontCombo.setForeground(Ui.INK);
        fontCombo.setFocusable(true);
        fontCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                                                          boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                label.setBorder(BorderFactory.createEmptyBorder(Ui.s(5), Ui.s(8), Ui.s(5), Ui.s(8)));
                if (value instanceof FontCatalog.Option) {
                    FontCatalog.Option o = (FontCatalog.Option) value;
                    label.setText(o.label + "   ·   " + o.description);
                }
                return label;
            }
        });
        fontCombo.addActionListener(e -> {
            if (refreshing) {
                return;
            }
            FontCatalog.Option selected = (FontCatalog.Option) fontCombo.getSelectedItem();
            if (selected != null) {
                updateFontFamily(selected);
            }
        });
        Dimension comboSize = fontCombo.getPreferredSize();
        fontCombo.setPreferredSize(new Dimension(innerW, Ui.s(36)));
        fontCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(36)));
        fontCombo.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(fontCombo);
        card.add(Box.createVerticalStrut(Ui.s(5)));
        fontDescLabel = label("", 11.5f, Font.PLAIN, Ui.MUTED);
        card.add(fullWidthGrow(fontDescLabel));
        card.add(Box.createVerticalStrut(Ui.s(14)));

        // Font size
        PillButton minus = PillButton.secondary(null, "minus").square(32).iconSize(15);
        minus.setToolTipText("减小字号");
        minus.getAccessibleContext().setAccessibleName("减小字号");
        minus.addActionListener(e -> stepFontSize(-1));
        PillButton plus = PillButton.secondary(null, "plus").square(32).iconSize(15);
        plus.setToolTipText("增大字号");
        plus.getAccessibleContext().setAccessibleName("增大字号");
        plus.addActionListener(e -> stepFontSize(1));
        sizeValue = label("20 px", 13.5f, Font.BOLD, Ui.INK);
        sizeValue.setHorizontalAlignment(SwingUtilities.CENTER);
        sizeValue.setPreferredSize(new Dimension(Ui.s(60), Ui.s(28)));
        JPanel sizeRight = hbox(minus, Box.createHorizontalStrut(Ui.s(6)), sizeValue, Box.createHorizontalStrut(Ui.s(6)), plus);
        card.add(fullWidth(spread(label("字号", 13f, Font.BOLD, Ui.INK_SOFT), sizeRight)));
        card.add(Box.createVerticalStrut(Ui.s(4)));
        sizeSlider = new SettingsWidgets.MiniSlider(AppSettings.MIN_FONT_SIZE, AppSettings.MAX_FONT_SIZE, 20);
        sizeSlider.setOnChange(new IntConsumer() {
            @Override
            public void accept(int value) {
                if (refreshing) {
                    return;
                }
                sizeValue.setText(value + " px");
                sizeDebounce.restart();
            }
        });
        card.add(fullWidth(withRange(sizeSlider, String.valueOf(AppSettings.MIN_FONT_SIZE),
                String.valueOf(AppSettings.MAX_FONT_SIZE))));
        card.add(Box.createVerticalStrut(Ui.s(8)));
        card.add(fullWidth(buildSizePresets()));
        card.add(Box.createVerticalStrut(Ui.s(12)));

        // Line height
        lineValue = label("1.8", 13f, Font.BOLD, Ui.INK);
        card.add(fullWidth(spread(label("行距", 13f, Font.BOLD, Ui.INK_SOFT), lineValue)));
        card.add(Box.createVerticalStrut(Ui.s(4)));
        lineSlider = new SettingsWidgets.MiniSlider(minLineTenths(), maxLineTenths(), 18);
        lineSlider.setOnChange(new IntConsumer() {
            @Override
            public void accept(int value) {
                if (refreshing) {
                    return;
                }
                lineValue.setText(String.format(Locale.ROOT, "%.1f", value / 10.0));
                lineDebounce.restart();
            }
        });
        card.add(fullWidth(withRange(lineSlider, formatTenths(minLineTenths()), formatTenths(maxLineTenths()))));
        return finishCard(card);
    }

    private JComponent withRange(JComponent slider, String minText, String maxText) {
        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        slider.setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(28)));
        slider.setAlignmentY(Component.CENTER_ALIGNMENT);
        JLabel minLabel = label(minText, 10.5f, Font.PLAIN, Ui.FAINT);
        JLabel maxLabel = label(maxText, 10.5f, Font.PLAIN, Ui.FAINT);
        minLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        maxLabel.setAlignmentY(Component.CENTER_ALIGNMENT);
        row.add(slider);
        row.add(Box.createHorizontalStrut(Ui.s(7)));
        row.add(minLabel);
        row.add(Box.createHorizontalStrut(Ui.s(7)));
        row.add(maxLabel);
        return row;
    }

    private void updateFontFamily(final FontCatalog.Option option) {
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.TYPOGRAPHY), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                s.setFontFamily(option.family);
            }
        });
    }

    private void stepFontSize(int delta) {
        int next = Math.max(AppSettings.MIN_FONT_SIZE, Math.min(AppSettings.MAX_FONT_SIZE, ctx.settings().getFontSize() + delta));
        sizeSlider.setValue(next);
        sizeValue.setText(next + " px");
        applyFontSize(next);
    }

    private void applyFontSize(final int value) {
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.TYPOGRAPHY), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                s.setFontSize(value);
            }
        });
    }

    private void applyLineHeight(final int tenths) {
        final int clamped = Math.max(minLineTenths(), Math.min(maxLineTenths(), tenths));
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.TYPOGRAPHY), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                s.setLineHeight(clamped / 10.0);
            }
        });
    }

    private static int minLineTenths() {
        return (int) Math.round(AppSettings.MIN_LINE_HEIGHT * 10);
    }

    private static int maxLineTenths() {
        return (int) Math.round(AppSettings.MAX_LINE_HEIGHT * 10);
    }

    private static String formatTenths(int tenths) {
        return String.format(Locale.ROOT, "%.1f", tenths / 10.0);
    }

    /** Quick font-size presets; the smallest ones exist for sneaking a chapter at work. */
    private JComponent buildSizePresets() {
        JPanel row = new JPanel(new WrapLayout(FlowLayout.LEFT, Ui.s(6), Ui.s(6)).withTargetWidth(innerW));
        row.setOpaque(false);
        int[] sizes = {9, 11, 13, 16, 20, 24, 30};
        String[] labels = {"摸鱼 9", "11", "13", "16", "标准 20", "24", "30"};
        for (int i = 0; i < sizes.length; i++) {
            final int size = sizes[i];
            PillButton chip = PillButton.secondary(labels[i], null).padding(10, 5).font(11.5f, false);
            chip.setToolTipText("字号 " + size + " px");
            chip.addActionListener(e -> {
                sizeSlider.setValue(size);
                sizeValue.setText(size + " px");
                applyFontSize(size);
            });
            row.add(chip);
        }
        return row;
    }

    // ---------------------------------------------------------------------
    // Page turn mode
    // ---------------------------------------------------------------------

    private JComponent buildPageModeCard() {
        CardPanel card = createCard("list", "翻页方式",
                "两种滚轮模式二选一。左右翻页按钮与键盘方向键始终可用。", null);
        pagedOption = new SettingsWidgets.OptionToggle("翻页", "滚轮整页翻动，带平滑动效");
        smoothOption = new SettingsWidgets.OptionToggle("平滑滚动", "滚轮连续滚动，适合长文阅读");
        pagedOption.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    applyPageMode(PageTurnMode.PAGED);
                }
            }
        });
        smoothOption.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    applyPageMode(PageTurnMode.SMOOTH);
                }
            }
        });
        card.add(fullWidth(pagedOption));
        card.add(Box.createVerticalStrut(Ui.s(8)));
        card.add(fullWidth(smoothOption));
        return finishCard(card);
    }

    private void applyPageMode(final PageTurnMode mode) {
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.PAGE_MODE), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                s.setPageTurnMode(mode);
            }
        });
    }

    // ---------------------------------------------------------------------
    // Reading info
    // ---------------------------------------------------------------------

    private JComponent buildReadingInfoCard() {
        CardPanel card = createCard("clock", "阅读界面", "页面底部会留出一行展示页码；阅读时间可选择是否显示。", null);
        showTimeSwitch = new SettingsWidgets.SwitchToggle(true);
        showTimeSwitch.setOnChange(new Runnable() {
            @Override
            public void run() {
                if (refreshing) {
                    return;
                }
                final boolean on = showTimeSwitch.isSelected();
                ctx.updateSettings(origin, EnumSet.of(SettingsTag.READING_INFO), new Consumer<AppSettings>() {
                    @Override
                    public void accept(AppSettings s) {
                        s.setShowReadingTime(on);
                    }
                });
            }
        });
        JPanel texts = vbox(
                label("展示已阅读时间", 13f, Font.BOLD, Ui.INK),
                wrappedLabel("在页码旁显示前台阅读时长，窗口不在前台时自动暂停。", 11.5f, Font.PLAIN, Ui.MUTED,
                        innerW - Ui.s(62)));
        card.add(fullWidth(spread(texts, showTimeSwitch)));
        card.add(Box.createVerticalStrut(Ui.s(12)));
        JLabel autoSave = wrappedLabel("●  阅读进度自动保存已开启  ·  退出或隐藏前会额外强制落盘",
                11.5f, Font.PLAIN, Ui.MUTED);
        card.add(fullWidthGrow(autoSave));
        return finishCard(card);
    }

    // ---------------------------------------------------------------------
    // Window size
    // ---------------------------------------------------------------------

    private JComponent buildWindowCard() {
        CardPanel card = createCard("monitor", "窗口尺寸",
                "选择一个窗口大小立即生效，也可以拖动窗口边缘自由调整；最小可以缩到只显示几个字。", null);
        JPanel chips = new JPanel(new WrapLayout(FlowLayout.CENTER, Ui.s(8), Ui.s(8)).withTargetWidth(innerW));
        chips.setOpaque(false);
        String[][] specs = new String[][]{
                {"摸鱼", "320 × 220"},
                {"迷你", "520 × 360"},
                {"紧凑", "1100 × 720"},
                {"舒适", "1360 × 860"},
                {"宽屏", "1680 × 960"},
                {"铺满屏幕", "最大化显示"}
        };
        final int last = specs.length - 1;
        for (int i = 0; i < specs.length; i++) {
            final int index = i;
            SettingsWidgets.WindowChip chip = new SettingsWidgets.WindowChip(specs[i][0], specs[i][1]);
            chip.setPreferredSize(new Dimension(windowChipW, Ui.s(54)));
            chip.setMinimumSize(new Dimension(windowChipW, Ui.s(54)));
            chip.setMaximumSize(new Dimension(windowChipW, Ui.s(54)));
            chip.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON1) {
                        applyWindowPreset(windowWidthOf(index), windowHeightOf(index), index == last);
                    }
                }
            });
            windowChips.add(chip);
            chips.add(chip);
        }
        card.add(fullWidth(chips));
        return finishCard(card);
    }

    private void applyWindowPreset(final int width, final int height, final boolean maximized) {
        if (refreshing) {
            return;
        }
        ctx.updateSettings(origin, EnumSet.of(SettingsTag.WINDOW), new Consumer<AppSettings>() {
            @Override
            public void accept(AppSettings s) {
                s.setWindowMaximized(maximized);
                if (!maximized) {
                    s.setWindowWidth(width);
                    s.setWindowHeight(height);
                }
            }
        });
    }

    // ---------------------------------------------------------------------
    // Boss key
    // ---------------------------------------------------------------------

    private JComponent buildBossKeyCard() {
        bossCard = createCard("keyboard", "老板键",
                "按一次立即隐藏窗口并保存进度与设置，再按一次恢复。推荐使用带修饰键的组合，避免与打字冲突。",
                "高优先级");
        CardPanel card = bossCard;
        GlobalHotkeyManager manager = ctx.getHotkeyManager();
        GlobalHotkeyManager.Hotkey initial = manager != null ? manager.currentHotkey()
                : GlobalHotkeyManager.Hotkey.fromSettings(ctx.settings());
        keyRecorder = new SettingsWidgets.KeyRecorder(ctx, origin, initial);
        card.add(fullWidth(keyRecorder));
        card.add(Box.createVerticalStrut(Ui.s(8)));
        bossHint = label("", 11.5f, Font.PLAIN, Ui.MUTED);
        bossHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        bossHint.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        card.add(bossHint);
        card.add(Box.createVerticalStrut(Ui.s(8)));
        JLabel tip = wrappedLabel("单键（如 F9、`）或组合键（如 Ctrl + Shift + H）均可；按 Esc 取消录制。",
                11.5f, Font.PLAIN, Ui.MUTED);
        card.add(fullWidthGrow(tip));
        return finishCard(card);
    }

    // ---------------------------------------------------------------------
    // Refresh
    // ---------------------------------------------------------------------

    private void refreshFromSettings() {
        refreshing = true;
        try {
            AppSettings s = ctx.settings();
            for (SettingsWidgets.ThemeSwatch swatch : themeSwatches) {
                swatch.setSelected(swatch.preset.background.equalsIgnoreCase(s.getBackgroundColor())
                        && swatch.preset.text.equalsIgnoreCase(s.getTextColor()));
            }
            bgWell.setHex(s.getBackgroundColor());
            textWell.setHex(s.getTextColor());
            Color bg = ThemeUtil.parse(s.getBackgroundColor(), Color.WHITE);
            Color fg = ThemeUtil.parse(s.getTextColor(), Ui.INK);
            double ratio = ThemeUtil.contrastRatio(bg, fg);
            String level = ratio >= 7.0 ? "清晰易读" : ratio >= 4.5 ? "可读性良好" : "对比度偏低，建议调整字色";
            contrastLabel.setText("●  当前配色对比度 " + String.format(Locale.ROOT, "%.1f", ratio) + " : 1  ·  " + level);
            contrastLabel.setForeground(ratio >= 4.5 ? Ui.ACCENT : Ui.DANGER);

            autoTextSwitch.setSelected(s.isAutoTextColor());
            showTimeSwitch.setSelected(s.isShowReadingTime());

            FontCatalog.Option fontOption = FontCatalog.optionForFamily(s.getFontFamily());
            if (fontCombo.getSelectedItem() != fontOption) {
                fontCombo.setSelectedItem(fontOption);
            }
            fontDescLabel.setText(fontOption.description + "  ·  " + Ui.resolveReadingFamily(s.getFontFamily()));

            if (!sizeDebounce.isRunning()) {
                sizeSlider.setValue(s.getFontSize());
            }
            sizeValue.setText(s.getFontSize() + " px");
            if (!lineDebounce.isRunning()) {
                lineSlider.setValue((int) Math.round(s.getLineHeight() * 10));
            }
            lineValue.setText(String.format(Locale.ROOT, "%.1f", s.getLineHeight()));

            pagedOption.setSelected(s.getPageTurnMode() == PageTurnMode.PAGED);
            smoothOption.setSelected(s.getPageTurnMode() == PageTurnMode.SMOOTH);

            for (int i = 0; i < windowChips.size(); i++) {
                boolean sel;
                if (i == windowChips.size() - 1) {
                    sel = s.isWindowMaximized();
                } else {
                    sel = !s.isWindowMaximized() && s.getWindowWidth() == windowWidthOf(i) && s.getWindowHeight() == windowHeightOf(i);
                }
                windowChips.get(i).setSelected(sel);
            }

            GlobalHotkeyManager manager = ctx.getHotkeyManager();
            if (manager != null) {
                keyRecorder.setHotkey(manager.currentHotkey());
                if (manager.isNativeHookActive()) {
                    setBossHint("●  系统级全局监听已启用：即使焦点在其他应用，老板键也能随时隐藏与唤回墨阅。", Ui.ACCENT);
                } else {
                    setBossHint("●  当前桌面未能启用系统级监听：窗口在前台时有效；隐藏后可通过系统托盘图标恢复窗口。",
                            new Color(0x9A, 0x6B, 0x2F));
                }
            } else {
                setBossHint("●  老板键服务尚未就绪。", Ui.MUTED);
            }
        } finally {
            refreshing = false;
        }
        relayoutCards();
    }

    private void setBossHint(String text, Color color) {
        bossHint.setForeground(color);
        if (text.equals(lastBossHint)) {
            return;
        }
        lastBossHint = text;
        bossHint.setText("<html>" + wrapHtml(text, bossHint.getFont(), safeWrapWidth(innerW)) + "</html>");
        relayoutCards();
    }

    private int windowWidthOf(int index) {
        int[] widths = {320, 520, 1100, 1360, 1680};
        return index >= 0 && index < widths.length ? widths[index] : 1360;
    }

    private int windowHeightOf(int index) {
        int[] heights = {220, 360, 720, 860, 960};
        return index >= 0 && index < heights.length ? heights[index] : 860;
    }

    // ---------------------------------------------------------------------
    // Layout helpers
    // ---------------------------------------------------------------------

    private CardPanel createCard(String icon, String title, String description, String badge) {
        CardPanel card = new CardPanel(null);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.padding(22).radius(16).fill(Ui.SURFACE).border(Ui.BORDER);
        JPanel titleRow = hbox(new IconTile(icon), Box.createHorizontalStrut(Ui.s(9)),
                label(title, 16f, Font.BOLD, Ui.INK));
        if (badge != null) {
            titleRow.add(Box.createHorizontalGlue());
            JLabel tag = new JLabel(badge);
            tag.setFont(Ui.font(10.5f, Font.BOLD));
            tag.setForeground(Ui.ACCENT);
            tag.setOpaque(true);
            tag.setBackground(Ui.ACCENT_SOFT);
            tag.setBorder(BorderFactory.createEmptyBorder(Ui.s(3), Ui.s(8), Ui.s(3), Ui.s(8)));
            titleRow.add(tag);
        }
        card.add(fullWidth(titleRow));
        card.add(Box.createVerticalStrut(Ui.s(8)));
        Font descFont = Ui.font(12.5f, Font.PLAIN);
        JLabel desc = new JLabel("<html>"
                + wrapHtml(description, descFont, safeWrapWidth(descW)) + "</html>");
        desc.setFont(descFont);
        desc.setForeground(Ui.MUTED);
        card.add(fullWidth(desc));
        card.add(Box.createVerticalStrut(Ui.s(16)));
        return card;
    }

    private JComponent finishCard(CardPanel card) {
        cards.add(card);
        resizeCard(card);
        return card;
    }

    /**
     * Re-measures every card. Dynamic labels (contrast, font description, boss-key state) receive
     * their text after the card was built, so a height fixed at construction time would clip them.
     */
    private void relayoutCards() {
        for (CardPanel card : cards) {
            resizeCard(card);
        }
        if (contentPanel != null) {
            contentPanel.revalidate();
            contentPanel.repaint();
        }
    }

    private void resizeCard(CardPanel card) {
        // An explicitly set preferred size shadows the computed one, so it has to be cleared
        // before measuring; otherwise a card can never grow when its dynamic labels get text.
        card.setPreferredSize(null);
        card.setMinimumSize(null);
        card.setMaximumSize(null);
        Dimension pref = card.getPreferredSize();
        Dimension size = new Dimension(cardW, pref.height);
        card.setPreferredSize(size);
        card.setMinimumSize(size);
        card.setMaximumSize(size);
    }

    /** Wraps plain text at a physical pixel width and emits HTML lines, avoiding CSS px scaling quirks. */
    private static String wrapHtml(String text, Font font, int maxWidth) {
        String safe = text == null ? "" : text;
        FontMetrics fm = new JLabel().getFontMetrics(font);
        List<String> lines = new ArrayList<String>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < safe.length(); i++) {
            char ch = safe.charAt(i);
            if (ch == '\n') {
                lines.add(line.toString());
                line.setLength(0);
                continue;
            }
            line.append(ch);
            if (line.length() > 1 && fm.stringWidth(line.toString()) > maxWidth) {
                int len = line.length();
                char last = line.charAt(len - 1);
                int breakAt;
                if ("，。、；：！？）》”』".indexOf(last) >= 0) {
                    breakAt = len;
                } else if (isAsciiWordChar(last)) {
                    int j = len - 1;
                    while (j > 0 && isAsciiWordChar(line.charAt(j - 1))) {
                        j--;
                    }
                    breakAt = j > 0 ? j : len - 1;
                } else {
                    breakAt = len - 1;
                }
                String carry = line.substring(breakAt);
                line.setLength(breakAt);
                lines.add(line.toString());
                line.setLength(0);
                line.append(carry);
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        StringBuilder html = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                html.append("<br>");
            }
            html.append(escapeHtml(lines.get(i)));
        }
        return html.toString();
    }

    private static boolean isAsciiWordChar(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                || ch == '-' || ch == '_' || ch == '/' || ch == '\'';
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static JLabel label(String text, float logicalSize, int style, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(Ui.font(logicalSize, style));
        l.setForeground(color);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static JPanel vbox(JComponent... components) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (int i = 0; i < components.length; i++) {
            components[i].setAlignmentX(Component.LEFT_ALIGNMENT);
            if (i > 0) {
                p.add(Box.createVerticalStrut(Ui.s(3)));
            }
            p.add(components[i]);
        }
        return p;
    }

    private static JPanel hbox(Component... components) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        for (Component c : components) {
            if (c instanceof javax.swing.JComponent) {
                ((javax.swing.JComponent) c).setAlignmentY(Component.CENTER_ALIGNMENT);
            }
            p.add(c);
        }
        return p;
    }

    private static JPanel spread(JComponent left, JComponent right) {
        left.setAlignmentY(Component.CENTER_ALIGNMENT);
        right.setAlignmentY(Component.CENTER_ALIGNMENT);
        JPanel row = hbox(left, Box.createHorizontalGlue(), right);
        return row;
    }

    /** Multi-line label whose height may grow after its text is set. */
    private JLabel wrappedLabel(String text, float logicalSize, int style, Color color) {
        return wrappedLabel(text, logicalSize, style, color, innerW);
    }

    private JLabel wrappedLabel(String text, float logicalSize, int style, Color color, int wrapWidth) {
        JLabel l = label("", logicalSize, style, color);
        l.setText("<html>" + wrapHtml(text, l.getFont(), safeWrapWidth(wrapWidth)) + "</html>");
        l.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        return l;
    }

    /**
     * The HTML view lays text out slightly wider than plain FontMetrics does, so a line broken at
     * the exact width would be wrapped again by the view and leave a single orphan character.
     */
    private static int safeWrapWidth(int width) {
        return Math.max(Ui.s(40), width - Ui.s(10));
    }

    /** Full-width component that is allowed to grow vertically when its content changes. */
    private static JComponent fullWidthGrow(JComponent component) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        return component;
    }

    private static JComponent fullWidth(JComponent component) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        Dimension pref = component.getPreferredSize();
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, pref.height));
        return component;
    }

    /** Content column that tracks the viewport when wide enough and scrolls sideways when not. */
    private static final class ScrollableWrapPanel extends JPanel implements javax.swing.Scrollable {
        private final int minWidth;

        ScrollableWrapPanel(int minWidth) {
            super(new WrapLayout(FlowLayout.CENTER, Ui.s(9), Ui.s(9)).withTargetWidth(minWidth));
            this.minWidth = minWidth;
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return Ui.s(44);
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle visibleRect, int orientation, int direction) {
            return Math.max(Ui.s(120), visibleRect.height - Ui.s(48));
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            java.awt.Container parent = getParent();
            int viewportWidth = parent == null ? 0 : parent.getWidth();
            return viewportWidth <= 0 || viewportWidth >= minWidth;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /** Small rounded icon tile used in section headers. */
    private static final class IconTile extends JComponent {
        private final String icon;

        IconTile(String icon) {
            this.icon = icon;
            Dimension d = new Dimension(Ui.s(28), Ui.s(28));
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                g.setColor(Ui.ACCENT_SOFT);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), Ui.s(8), Ui.s(8));
                Icons.paint(g, icon, Ui.s(6), Ui.s(6), Ui.s(16), Ui.ACCENT, 1.8f);
            } finally {
                g.dispose();
            }
        }
    }
}
