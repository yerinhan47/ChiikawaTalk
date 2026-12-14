package chiikawatalk.client;
import javax.swing.*;
import java.awt.*;

/** 채팅 메시지를 개별 둥근 카드로 표시하는 스크롤 가능한 화면. */
final class ChatTimeline extends JPanel implements Scrollable {
    ChatTimeline() { setLayout(new BoxLayout(this,BoxLayout.Y_AXIS)); setBorder(BorderFactory.createEmptyBorder(12,12,12,12)); }
    void clear(){removeAll(); revalidate(); repaint();}
    private void addRow(JPanel row){ row.setOpaque(false); row.setAlignmentX(LEFT_ALIGNMENT); row.setMaximumSize(new Dimension(Integer.MAX_VALUE,row.getPreferredSize().height)); add(row); add(Box.createVerticalStrut(4)); revalidate(); repaint(); SwingUtilities.invokeLater(()->scrollRectToVisible(new Rectangle(0,Math.max(0,getHeight()-1),1,1))); }
    void notice(String text){ JPanel row=new JPanel(new FlowLayout(FlowLayout.CENTER)); JLabel label=new JLabel(text); label.setForeground(UITheme.MUTED); row.add(label); addRow(row); }
    void message(String sender,String text,Icon emoji,boolean mine,String character){
        JPanel row=new JPanel(new FlowLayout(mine?FlowLayout.RIGHT:FlowLayout.LEFT,6,0));
        JPanel stack=new JPanel(); stack.setOpaque(false); stack.setLayout(new BoxLayout(stack,BoxLayout.Y_AXIS));
        JLabel name=new JLabel(sender); name.setForeground(UITheme.MUTED); name.setAlignmentX(mine?RIGHT_ALIGNMENT:LEFT_ALIGNMENT); stack.add(name);
        Color color="USAGI".equals(character)?UITheme.YELLOW:"HACHIWARE".equals(character)?UITheme.BLUE:UITheme.PINK;
        UITheme.Card bubble=new UITheme.Card(color,new BorderLayout()); bubble.setBorder(BorderFactory.createEmptyBorder(9,12,9,12));
        if(emoji!=null) { JLabel sticker=new JLabel(emoji); sticker.setAlignmentX(mine?RIGHT_ALIGNMENT:LEFT_ALIGNMENT); stack.add(sticker); } else {
            JTextArea body=new JTextArea(text); body.setFont(UITheme.FONT); body.setForeground(UITheme.INK); body.setOpaque(false); body.setEditable(false); body.setLineWrap(true); body.setWrapStyleWord(false);
            int available=getParent()==null?240:Math.max(90,getParent().getWidth()-110); int width=Math.min(Math.min(280,available),Math.max(24,body.getFontMetrics(body.getFont()).stringWidth(text)+4));
            body.setSize(width,Short.MAX_VALUE); body.setPreferredSize(new Dimension(width,body.getPreferredSize().height)); bubble.add(body);
        }
        if(emoji==null) { bubble.setAlignmentX(mine?RIGHT_ALIGNMENT:LEFT_ALIGNMENT); stack.add(bubble); }
        JLabel avatar=new JLabel(UITheme.avatar(character,34)); if(!mine)row.add(avatar); row.add(stack); if(mine)row.add(avatar); addRow(row);
    }
    public Dimension getPreferredScrollableViewportSize(){return new Dimension(420,350);}
    public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 18;}
    public int getScrollableBlockIncrement(Rectangle r,int o,int d){return Math.max(18,r.height-18);}
    public boolean getScrollableTracksViewportWidth(){return true;}
    public boolean getScrollableTracksViewportHeight(){return false;}
}
