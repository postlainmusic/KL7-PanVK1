package com.postlain.kl7gpusystem;

import android.content.Context;
import android.net.Uri;
import androidx.documentfile.provider.DocumentFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Read-only, bounded Android SAF scanner. No copyrighted payloads are exported. */
final class PostlainDataAnalyzer {
    private static final int MAX_FILES=250000, MAX_DEPTH=24, MAX_REPORT_ENTRIES=20000;
    private static final int MAX_ERRORS=100;
    static final class Result {
        final long files, bytes;
        final boolean completed;
        final String output;
        final int errors;
        Result(long files,long bytes,boolean completed,String output,int errors) {
            this.files=files;this.bytes=bytes;this.completed=completed;this.output=output;this.errors=errors;
        }
        String summary() {
            return "Files: "+files+"\nIndexed bytes: "+bytes+"\nComplete: "+completed+
                "\nRead errors: "+errors+"\nReport: "+output+
                "\nRPF content and GTA V gameplay have NOT been verified.";
        }
    }
    private static final class Item {
        final DocumentFile node;
        final String path;
        final int depth;
        Item(DocumentFile node,String path,int depth){this.node=node;this.path=path;this.depth=depth;}
    }
    private PostlainDataAnalyzer() {}
    private static String signedRecognition(JSONObject rules,String filename,byte[] magic,int read){
        if(rules==null||rules.optInt("schema")!=1)return null;
        JSONArray patterns=rules.optJSONArray("signatures");
        if(patterns==null||patterns.length()>128)return null;
        for(int i=0;i<patterns.length();i++){
            JSONObject item=patterns.optJSONObject(i);if(item==null)continue;
            String extension=item.optString("extension","").toLowerCase(Locale.ROOT);
            String header=item.optString("header","");
            if(extension.length()<2||extension.length()>16||header.length()<1||
               header.length()>4||!filename.toLowerCase(Locale.ROOT).endsWith(extension))continue;
            byte[] expected=header.getBytes(StandardCharsets.US_ASCII);
            if(read<expected.length)continue;
            boolean same=true;
            for(int j=0;j<expected.length;j++)if(magic[j]!=expected[j])same=false;
            if(!same)continue;
            if(".rpf".equals(extension))return "RPF_HEADER_"+(char)magic[3];
            if(".exe".equals(extension))return "WINDOWS_EXECUTABLE_CANDIDATE";
            return "MODULE_RECOGNIZED";
        }
        return null;
    }
    static Result scan(Context context,Uri uri,String gameType) throws Exception {
        if(uri==null)throw new IllegalArgumentException("Game folder not selected");
        JSONObject recognition=PostlainModuleManager.dataModule(context,"analyzer-rules");
        DocumentFile root="file".equalsIgnoreCase(uri.getScheme())?
            DocumentFile.fromFile(new File(uri.getPath())):DocumentFile.fromTreeUri(context,uri);
        if(root==null||!root.isDirectory()||!root.canRead())
            throw new IllegalArgumentException("Folder not readable. Re-grant Storage Access permission.");
        ArrayDeque<Item> queue=new ArrayDeque<>();
        queue.add(new Item(root,"",0));
        Set<String> seen=new HashSet<>();
        JSONArray entries=new JSONArray(),problems=new JSONArray();
        JSONObject types=new JSONObject();
        long files=0,bytes=0;
        int errors=0;
        boolean complete=true;
        while(!queue.isEmpty()) {
            Item node=queue.removeFirst();
            if(node.depth>MAX_DEPTH){complete=false;continue;}
            String key=node.node.getUri().toString();
            if(!seen.add(key)){continue;}
            DocumentFile[] children;
            try{children=node.node.listFiles();}
            catch(RuntimeException e){
                errors++;
                if(problems.length()<MAX_ERRORS)problems.put(node.path+": "+e.getClass().getSimpleName());
                continue;
            }
            for(DocumentFile child:children) {
                String name=child.getName();
                if(name==null||name.isEmpty())continue;
                String path=node.path.isEmpty()?name:node.path+"/"+name;
                if(child.isDirectory()) {
                    if(node.depth<MAX_DEPTH)queue.addLast(new Item(child,path,node.depth+1));
                    else complete=false;
                    continue;
                }
                if(!child.isFile())continue;
                if(files>=MAX_FILES){complete=false;queue.clear();break;}
                files++;
                long size=Math.max(0,child.length());
                bytes=Long.MAX_VALUE-bytes<size?Long.MAX_VALUE:bytes+size;
                String signature="OTHER";
                try(InputStream in=context.getContentResolver().openInputStream(child.getUri())) {
                    if(in==null)throw new java.io.IOException("No input stream");
                    byte[] magic=new byte[4];
                    int read=0;
                    while(read<magic.length){
                        int n=in.read(magic,read,magic.length-read);
                        if(n<0)break;
                        if(n==0)continue;
                        read+=n;
                    }
                    String recognized=signedRecognition(recognition,name,magic,read);
                    if(recognized!=null)signature=recognized;
                    else if(name.toLowerCase(Locale.ROOT).endsWith(".rpf")) {
                        signature=read>=3&&magic[0]=='R'&&magic[1]=='P'&&magic[2]=='F'?
                            "RPF_HEADER_"+(read>=4?(char)magic[3]:'?'):"RPF_UNRECOGNIZED";
                    } else if(name.toLowerCase(Locale.ROOT).endsWith(".dat"))signature="METADATA_CANDIDATE";
                }catch(Exception e){
                    signature="READ_ERROR";
                    errors++;
                    if(problems.length()<MAX_ERRORS)problems.put(path+": "+e.getClass().getSimpleName());
                }
                types.put(signature,types.optLong(signature)+1);
                if(entries.length()<MAX_REPORT_ENTRIES) {
                    JSONObject record=new JSONObject();
                    record.put("path",path).put("bytes",size).put("signature",signature);
                    entries.put(record);
                }else complete=false;
            }
        }
        JSONObject report=new JSONObject();
        report.put("protocol","postlain-analyzer-report-v1");
        report.put("game","gtav").put("gameType",gameType).put("device","kl7");
        report.put("scanMode","headers").put("filesIndexed",files).put("bytesIndexed",bytes);
        report.put("recognitionRules",PostlainModuleManager.moduleVersion(context,"analyzer-rules"));
        report.put("completed",complete).put("readErrors",errors);
        report.put("signatures",types).put("sampleEntries",entries).put("errors",problems);
        report.put("gameplayVerified",false).put("engineVerified",false);
        report.put("note","Read-only inventory. RPF payload decoding not implemented.");
        File base=PostlainStorage.hasAllFilesAccess()?
            new File(PostlainStorage.publicDataPath(),"Analyzer/Reports"):
            new File(context.getExternalFilesDir(null),"Analyzer/Reports");
        if(!base.isDirectory()&&!base.mkdirs())throw new java.io.IOException("Cannot create reports directory");
        File target=new File(base,"gtav-analysis-"+System.currentTimeMillis()+".json");
        byte[] data=report.toString(2).getBytes(StandardCharsets.UTF_8);
        try(FileOutputStream out=new FileOutputStream(target)){out.write(data);out.getFD().sync();}
        PostlainLogger.info("gtav","DATA_ANALYZER_SCAN",
            "FILES="+files+" BYTES="+bytes+" COMPLETE="+complete+" ERRORS="+errors);
        return new Result(files,bytes,complete,target.getAbsolutePath(),errors);
    }
}
