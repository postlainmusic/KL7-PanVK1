package com.postlain.windows;

import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;

/** Original POSTLAIN silk environment, using the canonical master mark. */
final class WindowsScene {
    private WindowsScene() {}
    static void silk(Graphics2D g, int w, int h, double time, boolean cinema) {
        if(w<1 || h<1) return;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0,0,new Color(0x050a15),w,h,new Color(cinema?0x261b38:0x142e45)));
        g.fillRect(0,0,w,h);
        float x=(float)(w*(.72+.045*Math.sin(time*.21)));
        g.setPaint(new RadialGradientPaint(x,h*.48f,Math.max(w,h)*.55f,new float[]{0,.48f,1},
                new Color[]{new Color(cinema?0x634768:0x315c80),new Color(cinema?0x30213f:0x17354e),new Color(0x060b16)}));
        g.fillRect(0,0,w,h);
        for(int i=0;i<7;i++){
            double shift=Math.sin(time*.28+i*.42)*.028;
            Path2D ribbon=new Path2D.Double();
            double y=.71+i*.019+shift;
            ribbon.moveTo(-w*.08,h*(y+.14));
            ribbon.curveTo(w*.25,h*(y-.38),w*.54,h*(y+.26),w*1.1,h*(y-.24));
            ribbon.lineTo(w*1.1,h*(y-.19));
            ribbon.curveTo(w*.57,h*(y+.34),w*.25,h*(y-.24),-w*.08,h*(y+.20));
            ribbon.closePath();
            g.setPaint(new GradientPaint(w*.16f,h*.56f,new Color(100,160,205,0),w*.86f,h*.82f,
                    new Color(cinema?172:104,cinema?117:177,225,22+i*3)));
            g.fill(ribbon);
            g.setColor(new Color(190,222,255,22+i*4));
            g.setStroke(new BasicStroke(Math.max(.8f,w/1800f)));
            g.draw(ribbon);
        }
        g.setPaint(new GradientPaint(0,h*.52f,new Color(0,0,0,0),0,h,new Color(0x99040912,true)));
        g.fillRect(0,0,w,h);
    }
    static void boot(JFrame frame, LinguaRuntime lingua, Runnable done) {
        final Image logo = new ImageIcon(WindowsScene.class.getResource("/postlain-brand.png")).getImage();
        final long began=System.nanoTime();
        final JPanel overlay=new JPanel(){
            @Override protected void paintComponent(Graphics raw){
                Graphics2D g=(Graphics2D)raw.create();
                try{
                    int w=getWidth(),h=getHeight(); double t=(System.nanoTime()-began)/1e9;
                    silk(g,w,h,t,false);
                    double u=Math.min(w/1536.0,h/864.0);
                    float a=(float)Math.min(1,t/.65);g.setComposite(AlphaComposite.SrcOver.derive(a));
                    int size=(int)(220*u);
                    double slide=Math.max(0,Math.min(1,(t-1.0)/.85));slide=slide*slide*(3-2*slide);
                    int cx=(int)(w/2.0-190*u*slide),cy=(int)(h*.43);
                    g.drawImage(logo,cx-size/2,cy-size/2,size,size,this);
                    if(slide>0){
                        g.setComposite(AlphaComposite.SrcOver.derive((float)slide));g.setColor(new Color(0xe9f2fc));
                        g.setFont(new Font("SansSerif",Font.PLAIN,Math.max(16,(int)(38*u))));
                        g.drawString("POSTLAIN",cx+(int)(120*u),cy-(int)(6*u));
                        g.setFont(new Font("SansSerif",Font.PLAIN,Math.max(11,(int)(19*u))));
                        g.setColor(new Color(0xb3c6dd));g.drawString(lingua.text("boot.welcome"),cx+(int)(120*u),cy+(int)(28*u));
                    }
                    g.setComposite(AlphaComposite.SrcOver);g.setColor(new Color(0xa9d3f4));
                    int r=(int)(17*u);g.setStroke(new BasicStroke(Math.max(2f,(float)(2.4*u)),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    g.drawArc(w/2-r,(int)(h*.70)-r,r*2,r*2,(int)(-t*240),265);
                }finally{g.dispose();}
            }
        };
        overlay.setOpaque(true);overlay.setFocusable(true);
        final Timer timer=new Timer(25,null);
        Runnable finish=()->{if(!timer.isRunning())return;timer.stop();overlay.setVisible(false);done.run();};
        timer.addActionListener(e->{if(!frame.isDisplayable() || !frame.isShowing()){timer.stop();return;}if((System.nanoTime()-began)/1e9>3.3)finish.run();else overlay.repaint();});
        overlay.addMouseListener(new java.awt.event.MouseAdapter(){public void mousePressed(java.awt.event.MouseEvent e){finish.run();}});
        overlay.addKeyListener(new java.awt.event.KeyAdapter(){public void keyPressed(java.awt.event.KeyEvent e){finish.run();e.consume();}});
        frame.setGlassPane(overlay);overlay.setVisible(true);overlay.requestFocusInWindow();timer.start();
    }
}
