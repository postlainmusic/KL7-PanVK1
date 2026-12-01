package com.postlain.windows;

import java.awt.*;
import java.beans.PropertyChangeListener;
import java.io.BufferedInputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.*;
import javax.swing.*;
import javax.swing.plaf.ColorUIResource;

final class WindowsExperience {
    private static final ExecutorService AUDIO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "postlain-audio"); t.setDaemon(true); return t;
    });
    private static final java.util.prefs.Preferences PREFS=java.util.prefs.Preferences.userNodeForPackage(WindowsExperience.class);
    static boolean motion(){return PREFS.getBoolean("motion",true);}
    static void setMotion(boolean value){PREFS.putBoolean("motion",value);}
    static boolean audio(){return PREFS.getBoolean("audio",true);}
    static void setAudio(boolean value){PREFS.putBoolean("audio",value);}
    static String label(com.postlain.kl7gpusystem.lingua.LinguaRuntime lingua,String key){boolean vi="vi".equals(lingua.locale().getLanguage());return switch(key){case "windows.scan"->vi?"Quét game":"Scan games";case "windows.favorite"->vi?"Yêu thích":"Favorite";default->lingua.text(key);};}
    private WindowsExperience() {}
    static void installLook() {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); } catch(Exception ignored) {}
        ColorUIResource base = new ColorUIResource(0x17283c), text = new ColorUIResource(0xe5edf8), accent = new ColorUIResource(0x3c5976);
        for (String key : new String[]{"Panel.background","OptionPane.background","ComboBox.background","TextField.background","List.background","ScrollPane.background","Viewport.background","Button.background","TextArea.background","FileChooser.background"}) UIManager.put(key,base);
        for (String key : new String[]{"Label.foreground","OptionPane.messageForeground","ComboBox.foreground","TextField.foreground","List.foreground","Button.foreground","TextArea.foreground"}) UIManager.put(key,text);
        UIManager.put("ComboBox.selectionBackground",accent); UIManager.put("ComboBox.selectionForeground",text);
        UIManager.put("List.selectionBackground",accent); UIManager.put("List.selectionForeground",text);
        UIManager.put("TextField.caretForeground",text);
        Font font = new Font("Segoe UI", Font.PLAIN, 16);
        for(Object key : UIManager.getDefaults().keySet().toArray()) if(key.toString().endsWith(".font")) UIManager.put(key,new javax.swing.plaf.FontUIResource(font));
    }
    static void cue(String name) {
        if(!audio())return;
        AUDIO.execute(() -> {
            try (var resource = WindowsExperience.class.getResourceAsStream("/postlain-audio/"+name+".wav")) {
                if(resource==null)return;
                try(var stream=AudioSystem.getAudioInputStream(new BufferedInputStream(resource))) {
                    Clip clip=AudioSystem.getClip();
                    clip.addLineListener(event->{if(event.getType()==LineEvent.Type.STOP)clip.close();});
                    try { clip.open(stream); if(clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) ((FloatControl)clip.getControl(FloatControl.Type.MASTER_GAIN)).setValue(-18f); clip.start(); }
                    catch(Exception failure){clip.close();}
                }
            } catch(Exception ignored) {}
        });
    }
    static void attachAudio(JFrame frame) {
        KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        PropertyChangeListener listener = event -> {
            if(frame.isActive() && !frame.getGlassPane().isVisible() && event.getNewValue() instanceof Component c && SwingUtilities.isDescendingFrom(c,frame)) cue("move");
        };
        manager.addPropertyChangeListener("focusOwner",listener);
        frame.addWindowListener(new java.awt.event.WindowAdapter(){public void windowClosed(java.awt.event.WindowEvent e){if(!frame.isDisplayable())manager.removePropertyChangeListener("focusOwner",listener);}});
    }
}
