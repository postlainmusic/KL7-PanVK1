package com.postlain.kl7gpusystem;

import android.net.Uri;
import java.io.File;
import java.io.IOException;

/** In-app-only game folder policy; external engine grants remain SAF content URI only. */
final class RuntimeHostFolderAccess {
    private RuntimeHostFolderAccess() {}

    static boolean allowed(Uri folder) {
        if(folder==null)return false;
        if("content".equalsIgnoreCase(folder.getScheme()))return true;
        if(!"file".equalsIgnoreCase(folder.getScheme())||
            !PostlainStorage.hasAllFilesAccess()||folder.getPath()==null)return false;
        try {
            File games=new File(PostlainStorage.publicPath(),"Games").getCanonicalFile();
            File target=new File(folder.getPath()).getCanonicalFile();
            return target.isDirectory() &&
                (target.equals(games) ||
                    target.getPath().startsWith(games.getPath()+File.separator));
        }catch(IOException|SecurityException badPath){
            return false;
        }
    }
}
