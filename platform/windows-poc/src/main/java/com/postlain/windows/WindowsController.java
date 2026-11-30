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
                else if (focus instanceof JList<?> list) {
                    Object key = list.getInputMap().get(KeyStroke.getKeyStroke("ENTER"));
                    Action action = list.getActionMap().get(key);
                    if (action != null) action.actionPerformed(new java.awt.event.ActionEvent(list, 0, "select"));
                }
            } else if ((pressed & 15) != 0) {
                Component focus = window.getFocusOwner();
                boolean forward = (pressed & (2 | 8)) != 0;
                if (focus instanceof JList<?> list && (pressed & 3) != 0 && list.getModel().getSize() > 0) {
                    int index = Math.max(0, Math.min(list.getModel().getSize()-1, list.getSelectedIndex()+(forward?1:-1)));
                    list.setSelectedIndex(index);
                    list.ensureIndexIsVisible(index);
                } else if (forward) KeyboardFocusManager.getCurrentKeyboardFocusManager().focusNextComponent();
                else KeyboardFocusManager.getCurrentKeyboardFocusManager().focusPreviousComponent();
            }
        });
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosed(java.awt.event.WindowEvent event) { input.stop(); }
        });
        input.start();
    }
}
