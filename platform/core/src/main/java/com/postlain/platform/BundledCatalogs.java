package com.postlain.platform;

import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Java host I/O boundary; strict JSON parsing lives in Kotlin commonMain. */
public final class BundledCatalogs {
    public static final List<String> LANGUAGES=Collections.unmodifiableList(
        new java.util.ArrayList<>(com.postlain.foundation.PortableLanguagePolicy.bundledLanguages()));
    private BundledCatalogs(){}
    public static void register(LinguaRuntime runtime,String tag,InputStream input) throws IOException {
        runtime.register(tag,read(tag,input));
    }
    public static void registerSystemMessages(LinguaRuntime runtime,String tag,InputStream input) throws IOException {
        runtime.registerBundledMessages(tag,read(tag,input));
    }
    private static Map<String,String> read(String tag,InputStream input) throws IOException {
        if(input==null)throw new IOException("Missing bundled catalog: "+tag);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] chunk=new byte[4096];int count;
        while((count=input.read(chunk))!=-1){
            if(!com.postlain.foundation.PortablePayloadPolicy.catalogChunkAllowed(bytes.size(),count))
                throw new IOException("Catalog too large");
            bytes.write(chunk,0,count);
        }
        String json=StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        try{return com.postlain.foundation.PortableCatalogParser.parse(json);}
        catch(IllegalArgumentException invalid){throw new IOException("Invalid bundled catalog",invalid);}
    }
}
