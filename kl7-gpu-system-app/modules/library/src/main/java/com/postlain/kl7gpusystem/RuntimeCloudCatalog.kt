package com.postlain.kl7gpusystem

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.function.Consumer

/** Advisory-only, never activates or downloads GPU drivers. */
internal object RuntimeCloudCatalog {
    private const val BASE="https://postlain-runtime-catalog.postlain-music.workers.dev"
    @JvmStatic fun check(host:FeatureHost,onResult:Consumer<String>) {
        val kl7=RuntimeSettingsStore.forAndroid(GtaRuntimeProfile.Mode.ADAPTIVE).deviceKey=="TECNO_KL7"
        Thread({
            var status="Cloud catalog: unavailable (offline profile retained)"
            var connection:HttpURLConnection?=null
            try {
                connection=(URL("$BASE/v1/catalog?device=" + (if (kl7) "kl7" else "generic")).openConnection() as HttpURLConnection)
                connection.connectTimeout=4000
                connection.readTimeout=4000
                connection.instanceFollowRedirects=false
                if(connection.responseCode!=200)throw IllegalStateException("Catalog HTTP response")
                if(connection.contentLengthLong>16000)throw IllegalStateException("Oversized catalog")
                val bytes=ByteArrayOutputStream()
                connection.inputStream.use { stream ->
                    val buffer=ByteArray(2048)
                    while(true) {
                        val count=stream.read(buffer)
                        if(count<0)break
                        if(bytes.size()+count>16000)throw IllegalStateException("Oversized catalog")
                        bytes.write(buffer,0,count)
                    }
                }
                val body=JSONObject(String(bytes.toByteArray(),StandardCharsets.UTF_8))
                if(body.optString("protocol")!="postlain-runtime-catalog-v1" ||
                   body.optString("runtime")!="gtav" ||
                   body.optBoolean("gameplayVerified",true) ||
                   body.optBoolean("executableUpdatesAllowed",true))
                    throw IllegalStateException("Untrusted catalog contract")
                val profile=body.getJSONObject("defaultProfile")
                status="Cloud catalog: online · ${body.optString("device")} · ${profile.optString("mode")} · PanVK gameplay unqualified"
            }catch(failure:Exception) {
                PostlainLogger.info("runtime","CATALOG_UNAVAILABLE",failure.javaClass.simpleName)
            }finally { connection?.disconnect() }
            host.runOnUiThread { onResult.accept(status) }
        },"Postlain-Runtime-Catalog").start()
    }
}
