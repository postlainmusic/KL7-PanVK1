package com.postlain.windows;
import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
final class WindowsAuraIcon implements Icon {
    private final String kind; private final int size;
    WindowsAuraIcon(String kind,int size){this.kind=kind;this.size=size;}
    public int getIconWidth(){return size;} public int getIconHeight(){return size;}
    public void paintIcon(Component c,Graphics raw,int x,int y){
        Graphics2D g=(Graphics2D)raw.create();try{g.translate(x,y);g.scale(size/64.0,size/64.0);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xbad9f6));g.setStroke(new BasicStroke(2.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        if("play".equals(kind)){g.draw(new RoundRectangle2D.Double(5,11,54,42,10,10));Path2D path=new Path2D.Double();path.moveTo(27,23);path.lineTo(42,32);path.lineTo(27,41);path.closePath();g.draw(path);}
        else for(int row=0;row<2;row++)for(int col=0;col<2;col++)g.draw(new RoundRectangle2D.Double(7+col*27,7+row*27,23,23,5,5));
        }finally{g.dispose();}
    }
}
