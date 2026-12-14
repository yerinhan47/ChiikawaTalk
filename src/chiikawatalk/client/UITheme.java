package chiikawatalk.client;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.AbstractBorder;

/** 공통 색상과 둥근 버튼, 입력창을 관리한다. 외부 라이브러리는 필요 없다. */
public final class UITheme {
    static final Color CREAM = new Color(0xFFF6E3), WHITE = new Color(0xFFFCF8),
        PINK = new Color(0xF8C8D5), BLUE = new Color(0xD7EDFC), YELLOW = new Color(0xFFE29A),
        INK = new Color(0x604A40), MUTED = new Color(0x947D70), LINE = new Color(0xE4D4C6);
    static final Color SAND = new Color(0xF3E6D3), GREEN = new Color(0x43835B);
    static final Font FONT = new Font("Malgun Gothic", Font.PLAIN, 13);
    private UITheme() {}
    static void install() {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); }
        catch (Exception ignored) {}
        for (Object key : UIManager.getDefaults().keySet().toArray()) {
            if (UIManager.get(key) instanceof javax.swing.plaf.FontUIResource)
                UIManager.put(key, new javax.swing.plaf.FontUIResource(FONT));
        }
        UIManager.put("Panel.background", CREAM);
        UIManager.put("OptionPane.background", CREAM);
        UIManager.put("TabbedPane.selected", PINK);
        UIManager.put("TabbedPane.background", CREAM);
        UIManager.put("List.selectionBackground", PINK);
        UIManager.put("List.selectionForeground", INK);
    }
    static void primary(JButton b) { b.setBackground(PINK); }
    static void apply(Component c) {
        c.setForeground(INK);
        if (c instanceof JPanel) c.setBackground(CREAM);
        if (c instanceof JTextField) {
            JTextField f=(JTextField)c;
            f.setBackground(WHITE); f.setFont(FONT); f.setBorder(new RoundBorder());
        }
        if (c instanceof JList) {
            JList<?> l=(JList<?>)c; l.setBackground(WHITE); l.setSelectionBackground(PINK); l.setSelectionForeground(INK);
        }
        if (c instanceof JTextPane) c.setBackground(WHITE);
        if (c instanceof JScrollPane) { JScrollPane sp=(JScrollPane)c; sp.setBorder(BorderFactory.createEmptyBorder()); sp.setViewportBorder(null); sp.getViewport().setBackground(WHITE); styleScroll(sp.getVerticalScrollBar()); styleScroll(sp.getHorizontalScrollBar()); }
        if (c instanceof JCheckBox) c.setBackground(CREAM);
        if (c instanceof Container) for (Component child: ((Container)c).getComponents()) apply(child);
    }
    static void styleScroll(JScrollBar bar) {
        bar.setPreferredSize(new Dimension(9,9));
        bar.setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
            private JButton empty() { JButton b=new JButton(); b.setPreferredSize(new Dimension(0,0)); return b; }
            protected JButton createDecreaseButton(int o){return empty();}
            protected JButton createIncreaseButton(int o){return empty();}
            protected void paintTrack(Graphics g,JComponent c,Rectangle r){g.setColor(WHITE);g.fillRect(r.x,r.y,r.width,r.height);}
            protected void paintThumb(Graphics g,JComponent c,Rectangle r){if(r.isEmpty()||!c.isEnabled())return; Graphics2D a=(Graphics2D)g.create();a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);a.setColor(new Color(0xD5BFB0));a.fillRoundRect(r.x+1,r.y+1,Math.max(1,r.width-2),Math.max(1,r.height-2),8,8);a.dispose();}
        });
    }
    static Icon avatar(String id, int size) {
        String file = "HACHIWARE".equals(id) ? "hachiware" : "USAGI".equals(id) ? "usagi" : "chiikawa";
        return CharacterSelectDialog.loadIcon("characters/"+file+".png",size);
    }
    static void windowIcon(JFrame frame) {
        ImageIcon icon = CharacterSelectDialog.loadIcon("characters/chiikawa.png",32);
        if (icon != null) frame.setIconImage(icon.getImage());
    }
    static class Card extends JPanel {
        private final Color fill;
        Card(Color fill, LayoutManager layout) { super(layout); this.fill=fill; setOpaque(false); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D a=(Graphics2D)g.create(); a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            a.setColor(fill); a.fillRoundRect(0,0,getWidth(),getHeight(),20,20); a.dispose(); super.paintComponent(g);
        }
    }
    static final class Switch extends JCheckBox {
        Switch(String text, boolean selected) { super(text,selected); setOpaque(false); setIcon(new Icon(){
            public int getIconWidth(){return 38;} public int getIconHeight(){return 22;}
            public void paintIcon(Component c, Graphics g,int x,int y){
                Graphics2D a=(Graphics2D)g.create(); a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                a.setColor(isSelected()?GREEN:LINE); a.fillRoundRect(x,y,38,22,22,22); a.setColor(Color.WHITE); a.fillOval(x+(isSelected()?18:3),y+3,16,16); a.dispose();
            }
        }); setIconTextGap(9); }
    }
    static final class RoundBorder extends AbstractBorder {
        @Override public Insets getBorderInsets(Component c) { return new Insets(8,10,8,10); }
        @Override public Insets getBorderInsets(Component c, Insets i) { i.set(8,10,8,10); return i; }
        @Override public void paintBorder(Component c,Graphics g,int x,int y,int w,int h) {
            Graphics2D a=(Graphics2D)g.create(); a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            a.setColor(LINE); a.drawRoundRect(x,y,w-1,h-1,14,14); a.dispose();
        }
    }
    static final class Button extends JButton {
        Button(String text) { this(text,null); }
        Button(String text,Icon icon) {
            super(text,icon); setFont(FONT.deriveFont(Font.BOLD)); setForeground(INK); setBackground(YELLOW);
            setFocusPainted(false); setContentAreaFilled(false); setOpaque(false); setBorder(BorderFactory.createEmptyBorder(9,14,9,14));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); setRolloverEnabled(true);
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D a=(Graphics2D)g.create(); a.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            Color color=!isEnabled()?LINE:getModel().isPressed()?getBackground().darker():getModel().isRollover()?getBackground().brighter():getBackground();
            a.setColor(color); a.fillRoundRect(0,0,getWidth()-1,getHeight()-1,16,16);
            a.setColor(isFocusOwner()?MUTED:LINE); a.drawRoundRect(0,0,getWidth()-1,getHeight()-1,16,16); a.dispose();
            super.paintComponent(g);
        }
    }
}
