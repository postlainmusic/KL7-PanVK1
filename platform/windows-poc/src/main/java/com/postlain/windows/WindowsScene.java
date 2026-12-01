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
        // Broad translucent ribbons, not parallel wire lines. The geometry and palette are POSTLAIN's own.
        for(int i=0;i<5;i++){
            double drift=Math.sin(time*.19+i*.7)*.016;
            double y=.74+i*.065+drift;
            Path2D ribbon=new Path2D.Double();
            ribbon.moveTo(-w*.15,h*(y+.20));
            ribbon.curveTo(w*.20,h*(y+.42),w*.58,h*(y-.59),w*1.15,h*(y-.38));
            ribbon.lineTo(w*1.15,h*(y-.28));
            ribbon.curveTo(w*.59,h*(y-.43),w*.25,h*(y+.48),-w*.15,h*(y+.32));
            ribbon.closePath();
            Color glow=cinema?new Color(160,104,204,38-i*5):new Color(96,181,225,43-i*6);
            g.setPaint(new GradientPaint(w*.10f,h*.92f,new Color(0,0,0,0),w*.87f,h*.35f,glow));
            g.fill(ribbon);
        }
        Path2D edge=new Path2D.Double();
        edge.moveTo(-w*.15,h*.94);edge.curveTo(w*.20,h*1.06,w*.58,h*.15,w*1.15,h*.36);
        g.setPaint(new GradientPaint(w*.20f,h*.92f,new Color(0,0,0,0),w*.93f,h*.31f,cinema?new Color(204,159,231,85):new Color(129,211,244,90)));
        g.setStroke(new BasicStroke(Math.max(1f,w/1900f)));g.draw(edge);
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
                    String welcome = "POSTLAIN";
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
        timer.addActionListener(e->{if(!frame.isDisplayable() || !frame.isShowing()){timer.stop();return;}if((System.nanoTime()-began)/1e9>(WindowsExperience.motion()?2.1:.35))finish.run();else overlay.repaint();});
        overlay.addMouseListener(new java.awt.event.MouseAdapter(){public void mousePressed(java.awt.event.MouseEvent e){finish.run();}});
        overlay.addKeyListener(new java.awt.event.KeyAdapter(){public void keyPressed(java.awt.event.KeyEvent e){finish.run();e.consume();}});
        frame.setGlassPane(overlay);overlay.setVisible(true);overlay.requestFocusInWindow();timer.start();WindowsExperience.cue("confirm");
    }
}
