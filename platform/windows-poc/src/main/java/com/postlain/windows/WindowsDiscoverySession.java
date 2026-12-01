package com.postlain.windows;
import javax.swing.*;
import java.util.List;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
final class WindowsDiscoverySession {
    private WindowsDiscoverySession(){}
    static void refresh(JFrame window,WindowsDesktopCatalog catalog,WindowsCollection collection){
        JRootPane root=window.getRootPane();
        if(Boolean.TRUE.equals(root.getClientProperty("postlain-scanning")))return;
        root.putClientProperty("postlain-scanning",true);
        JLabel status=(JLabel)root.getClientProperty("postlain-discovery-status");
        JButton button=(JButton)root.getClientProperty("postlain-discovery-button");
        if(status!=null)status.setText("Discovering installed games…");
        if(button!=null)button.setEnabled(false);
        new SwingWorker<List<WindowsDesktopCatalog.Entry>,Void>(){
            protected List<WindowsDesktopCatalog.Entry> doInBackground(){return catalog.confirmedGames();}
            protected void done(){
                try{if(window.isDisplayable()){collection.mergeDiscovered(get(),catalog);if(status!=null)status.setText(collection.entries.size()+" games");}}
                catch(Exception e){if(status!=null)status.setText("Game scan unavailable");}
                finally{root.putClientProperty("postlain-scanning",false);if(button!=null)button.setEnabled(true);}
            }
        }.execute();
    }
}
