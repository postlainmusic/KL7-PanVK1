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
        for(int i=0;i<18;i++){
            double shift=Math.sin(time*.18+i*.17)*.012;
            Path2D ribbon=new Path2D.Double();
            double y=.79+i*.009+shift;
            ribbon.moveTo(-w*.14,h*(y+.13));
            ribbon.curveTo(w*.24,h*(y+.22),w*.57,h*(y-.62),w*1.12,h*(y-.39));
            Color edge=cinema?new Color(187,136,238,60-i*2):new Color(142,191,244,64-i*2);
            g.setPaint(new GradientPaint(w*.08f,h*.85f,new Color(80,130,195,0),w*.90f,h*.38f,edge));
            g.setStroke(new BasicStroke(Math.max(1f,w/1400f)));g.draw(ribbon);
        }
        float auraX=w*.82f,auraY=h*.35f;
        g.setPaint(new RadialGradientPaint(auraX,auraY,Math.max(w,h)*.36f,new float[]{0,.42f,1},new Color[]{new Color(cinema?0x325b387f:0x32557fa9,true),new Color(0x103b6891,true),new Color(0,true)}));
        g.fillRect(0,0,w,h);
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
                    int size=(int)(170*u);
                    double slide=Math.max(0,Math.min(1,(t-1.0)/.85));slide=slide*slide*(3-2*slide);
                    String welcome = "Welcome to POSTLAIN LAUNCHER";
                    Font titleFont = new Font("Segoe UI",Font.PLAIN,Math.max(18,(int)(34*u)));
                    int textWidth=g.getFontMetrics(titleFont).stringWidth(welcome);
                    int gap=(int)(24*u), groupWidth=size+gap+textWidth;
                    int finalCx=(w-groupWidth)/2+size/2;
                    int cx=(int)(w/2.0+(finalCx-w/2.0)*slide),cy=(int)(h*.43);
                    g.drawImage(logo,cx-size/2,cy-size/2,size,size,this);
                    if(slide>0){
                        g.setComposite(AlphaComposite.SrcOver.derive((float)slide));g.setColor(new Color(0xe9f2fc));
                        g.setFont(titleFont);
                        g.drawString(welcome,cx+size/2+gap,cy+g.getFontMetrics().getAscent()/3);
                    }
                    g.setComposite(AlphaComposite.SrcOver);g.setColor(new Color(0xa9d3f4));
                    int r=(int)(17*u);g.setStroke(new BasicStroke(Math.max(2f,(float)(2.4*u)),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    for(int i=0;i<12;i++){ int angle=(int)(-t*240)+i*30; g.setColor(new Color(169,211,244,35+i*18)); g.drawArc(w/2-r,(int)(h*.70)-r,r*2,r*2,angle,16); }
                }finally{g.dispose();}
            }
        };
        overlay.setOpaque(true);overlay.setFocusable(true);
        final Timer timer=new Timer(25,null);
        Runnable finish=()->{if(!timer.isRunning())return;timer.stop();overlay.setVisible(false);done.run();};
        timer.addActionListener(e->{if(!frame.isDisplayable() || !frame.isShowing()){timer.stop();return;}if((System.nanoTime()-began)/1e9>3.3)finish.run();else overlay.repaint();});
        overlay.addMouseListener(new java.awt.event.MouseAdapter(){public void mousePressed(java.awt.event.MouseEvent e){finish.run();}});
        overlay.addKeyListener(new java.awt.event.KeyAdapter(){public void keyPressed(java.awt.event.KeyEvent e){finish.run();e.consume();}});
        frame.setGlassPane(overlay);overlay.setVisible(true);overlay.requestFocusInWindow();timer.start();WindowsExperience.cue("confirm");
    }
}
