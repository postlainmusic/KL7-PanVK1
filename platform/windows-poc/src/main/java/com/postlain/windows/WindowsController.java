package com.postlain.windows;

import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.nio.file.Path;
import javax.swing.*;

final class WindowsController {
    static {
        Path launcher = Path.of(System.getProperty("jpackage.app-path"));
        System.load(launcher.resolveSibling("app").resolve("postlain_input.dll").toString());
    }
    static native int buttons();

    static void attach(JFrame window, Runnable next, Runnable previous, Runnable back) {
        int[] last = {-1};
        Timer input = new Timer(65, event -> {
            if (!window.isActive()) { last[0] = -1; return; }
            int down = buttons();
            int pressed = down & ~last[0];
            last[0] = down;
            if ((pressed & 0x0200) != 0) next.run();
            else if ((pressed & 0x0100) != 0) previous.run();
            else if ((pressed & 0x2000) != 0) back.run();
            else if ((pressed & 0x1000) != 0) {
                Component focus = window.getFocusOwner();
                if (focus instanceof AbstractButton button) button.doClick();
                else if (focus instanceof JComboBox<?> box) box.setPopupVisible(!box.isPopupVisible());
                else if (focus instanceof JTextField field) field.postActionEvent();
                else if (focus instanceof JList<?> list) {
                    Object key = list.getInputMap().get(KeyStroke.getKeyStroke("ENTER"));
                    Action action = list.getActionMap().get(key);
                    if (action != null) action.actionPerformed(new java.awt.event.ActionEvent(list, 0, "select"));
                }
            } else if ((pressed & 15) != 0) {
                Component focus = window.getFocusOwner();
                boolean forward = (pressed & (2 | 8)) != 0;
                if (focus instanceof JList<?> list && list.getModel().getSize() > 0
                        && (!Boolean.TRUE.equals(list.getClientProperty("postlain-rail")) || (pressed & 12) != 0)) {
                    boolean rail = Boolean.TRUE.equals(list.getClientProperty("postlain-rail"));
                    int columns = rail ? list.getModel().getSize() : Math.max(1, list.getWidth() / Math.max(1, list.getFixedCellWidth()));
                    com.postlain.experience.ExperienceFocus.Direction direction =
                            (pressed & 1) != 0 ? com.postlain.experience.ExperienceFocus.Direction.UP :
                            (pressed & 2) != 0 ? com.postlain.experience.ExperienceFocus.Direction.DOWN :
                            (pressed & 4) != 0 ? com.postlain.experience.ExperienceFocus.Direction.LEFT :
                            com.postlain.experience.ExperienceFocus.Direction.RIGHT;
                    int old=list.getSelectedIndex();
                    int index = com.postlain.experience.ExperienceFocus.move(list.getModel().getSize(), columns,
                            list.getSelectedIndex(), direction);
                    list.setSelectedIndex(index);
                    if (!rail) list.ensureIndexIsVisible(index);
                    if(index==old)moveSpatial(window,focus,pressed);
                } else if (focus instanceof JComboBox<?> box && box.isPopupVisible()) {int i=box.getSelectedIndex()+(forward?1:-1);if(i>=0&&i<box.getItemCount())box.setSelectedIndex(i);}
                else moveSpatial(window,focus,pressed);
            }
        });
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosed(java.awt.event.WindowEvent event) { if (!window.isDisplayable()) input.stop(); }
        });
        input.start();
    }
    static boolean connected(){return (buttons()&0x40000000)!=0;}
    private static void collect(java.awt.Container parent,java.util.List<Component> out){
        for(Component child:parent.getComponents()){
            if(!child.isShowing()||!child.isEnabled())continue;
            if(child.isFocusable()&&(child instanceof AbstractButton||child instanceof JTextField||child instanceof JComboBox||child instanceof JList))out.add(child);
            else if(child instanceof java.awt.Container nested)collect(nested,out);
        }
    }
    private static void moveSpatial(JFrame window,Component from,int pressed){
        java.util.List<Component> candidates=new java.util.ArrayList<>();collect(window,candidates);
        if(from==null||!from.isShowing()){if(!candidates.isEmpty())candidates.get(0).requestFocusInWindow();return;}
        java.awt.Point origin=from.getLocationOnScreen();double x=origin.x+from.getWidth()/2.0,y=origin.y+from.getHeight()/2.0;
        Component best=null;double score=Double.MAX_VALUE;
        for(Component candidate:candidates){
            if(candidate==from)continue;
            java.awt.Point point=candidate.getLocationOnScreen();double dx=point.x+candidate.getWidth()/2.0-x,dy=point.y+candidate.getHeight()/2.0-y;
            double main=(pressed&1)!=0?-dy:(pressed&2)!=0?dy:(pressed&4)!=0?-dx:dx;
            double cross=(pressed&3)!=0?Math.abs(dx):Math.abs(dy);
            if(main<=1)continue;
            double distance=main+cross*2.5;
            if(distance<score){score=distance;best=candidate;}
        }
        if(best!=null)best.requestFocusInWindow();
    }
}
