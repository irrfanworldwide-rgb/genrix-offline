package app.genrix.offline

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

private val repository = Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,95}/[A-Za-z0-9_-][A-Za-z0-9_.-]{0,95}")
private val filename = Regex("[A-Za-z0-9_+.-]{1,200}\\.gguf",RegexOption.IGNORE_CASE)
private val sha256 = Regex("[0-9a-f]{64}")
private val families = setOf("qwen2","qwen3","qwen35","llama","gemma","gemma2","gemma3","phi3","phi2","minicpm","smollm3","granite","stablelm")
private val split=Regex("-[0-9]+-of-[0-9]+",RegexOption.IGNORE_CASE)
private fun JSONArray.objects()=(0 until length()).map {getJSONObject(it)}
fun bytesLabel(n:Long)=when {
    n>=1000000000L->String.format(Locale.US,"%.2f GB",n/1e9)
    else->"${(n+500000)/1000000} MB"
}
data class Weight(val name:String,val bytes:Long,val hash:String) {
    init {
        require(filename.matches(name) && !name.contains("..") && !split.containsMatchIn(name))
        require(bytes in 1_000_000L..900_000_000_000L && sha256.matches(hash))
    }
    fun json()=JSONObject().put("name",name).put("bytes",bytes).put("hash",hash)
}
data class Choice(val repo:String,val revision:String,val name:String,val arch:String,val files:List<Weight>) {
    init {
        require(repository.matches(repo) && !repo.contains("..") && revision.matches(Regex("[0-9a-f]{40}")))
        require(arch in families && files.size in 1..2)
    }
    val key get()=files[0].hash
    val size get()=files.sumOf { it.bytes }
    val photos get()=files.size==2
    val type get()=if(photos) "Text + photos" else "Text only"
    val quant get()=Regex("(?:I?Q[0-9][A-Za-z0-9_]*|BF16|F16|F32)(?=\\.gguf$)",RegexOption.IGNORE_CASE)
        .find(files[0].name)?.value?.uppercase(Locale.ROOT) ?: "GGUF"
    fun json()=JSONObject().put("id",repo).put("sha",revision).put("name",name).put("arch",arch)
        .put("files",JSONArray().also {a->files.forEach {a.put(it.json())}})
    companion object {
        fun parse(obj:JSONObject)=Choice(obj.getString("id"),obj.getString("sha"),obj.getString("name"),
            obj.getString("arch"),obj.getJSONArray("files").objects().map {
                Weight(it.getString("name"),it.getLong("bytes"),it.getString("hash"))
            })
    }
}
class Models(private val app:Application) {
    private val prefs=app.getSharedPreferences("models",Context.MODE_PRIVATE)
    val featured=JSONArray(app.assets.open("models.json").bufferedReader().use { it.readText() }).objects().map(Choice::parse)
    val default=featured.first()
    val memory=ActivityManager.MemoryInfo().also {
        (app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
    }.totalMem
    // Conservative upper bound for Hub files. Android also needs memory for context and other apps.
    val limit=if(memory>0) (memory*45/100).coerceIn(950_000_000L,3_500_000_000L) else 1_800_000_000L
    fun pack(item:Choice):ModelPack {
        if(item.key==default.key) return ModelPack(File(app.noBackupFilesDir,"model"))
        val folder=File(app.noBackupFilesDir,"models/"+item.key)
        return ModelPack(folder,"https://huggingface.co/${item.repo}/resolve/${item.revision}/",
            item.files.map {it.name}.toTypedArray(),item.files.map {it.bytes}.toLongArray(),
            item.files.map {it.hash}.toTypedArray(),false)
    }
    fun remember(item:Choice) {
        if(featured.none {it.key==item.key}) prefs.edit().putString("file."+item.key,item.json().toString()).apply()
    }
    fun clear(item:Choice) {prefs.edit().remove("file."+item.key).apply()}
    fun known():List<Choice> = (featured + prefs.all.filterKeys {it.startsWith("file.")}.values.mapNotNull {
        runCatching { Choice.parse(JSONObject(it.toString())) }.getOrNull()
    }).distinctBy {it.key}
    fun current():Choice? {
        val list=known()
        val key=prefs.getString("active",null)
        return list.firstOrNull {it.key==key && pack(it).ready()} ?: list.firstOrNull {pack(it).ready()}
    }
    fun select(item:Choice?) {prefs.edit().putString("active",item?.key).apply()}
}

object Hub {
    private fun read(path:String,headers:(String?)->Unit={}):String {
        val c=URL("https://huggingface.co/api/models"+path).openConnection() as HttpsURLConnection
        try {
            c.connectTimeout=12000;c.readTimeout=20000;c.instanceFollowRedirects=false
            c.setRequestProperty("User-Agent","Genrix-Android/0.4")
            val status=c.responseCode
            if(status !in 200..299) throw IOException(when(status){
                401,403,404->"Use a public, ungated Hugging Face model repository."
                429->"Hugging Face is busy. Try again later."
                else->"Hugging Face returned HTTP $status."
            })
            headers(c.getHeaderField("Link"))
            return c.inputStream.bufferedReader().use { reader->
                val out=StringBuilder()
                val buf=CharArray(16384)
                while(true) {
                    val n=reader.read(buf)
                    if(n<0) break
                    if(out.length+n>4_000_000) throw IOException("This repository has too many files to list.")
                    out.append(buf,0,n)
                }
                out.toString()
            }
        } finally {c.disconnect()}
    }
    fun repoId(query:String):String? {
        val raw=query.trim().removePrefix("https://huggingface.co/").removePrefix("https://www.huggingface.co/")
            .substringBefore('?').substringBefore('#').trimEnd('/')
        if(raw.startsWith("hf_")) return null
        val candidate=raw.split('/').take(2).joinToString("/")
        return candidate.takeIf { repository.matches(it) && !it.contains("..") }
    }
    fun page(path:String):Page {
        require(path.startsWith("?"))
        var link:String?=null
        val body=read(path){link=it}
        return decodePage(body,link)
    }
    fun files(repo:String,models:Models):List<Choice> {
        require(repoId(repo)==repo)
        return parse(JSONObject(read("/$repo?blobs=true")),models)
    }
    fun parse(data:JSONObject,models:Models):List<Choice> {
        require(!data.optBoolean("private") && data.optString("gated","false")=="false") {"Only public, ungated models are supported."}
        val info=data.optJSONObject("gguf")
        val arch=info?.optString("architecture")?:""
        require(arch in families) {"Unsupported model. Genrix needs a compatible GGUF file."}
        val repo=data.getString("id")
        val revision=data.getString("sha")
        val files=data.getJSONArray("siblings").objects().mapNotNull { obj->
            runCatching { Weight(obj.getString("rfilename"),obj.getLong("size"),obj.getJSONObject("lfs").getString("sha256")) }.getOrNull()
        }
        val vision=files.singleOrNull {it.name.equals("mmproj-F16.gguf",true) && arch=="qwen35"}
        val title=repo.substringAfter('/').removeSuffix("-GGUF")
        return files.filter {f->
            !listOf("mmproj","projector","lora","adapter","imatrix","vocab","embedding","rerank").any { f.name.contains(it,true) }
        }.map { f->
            models.featured.firstOrNull {it.key==f.hash} ?: Choice(repo,revision,title,arch,listOfNotNull(f,vision))
        }.distinctBy {it.key}
            .sortedWith(compareBy<Choice> {it.quant!="Q4_K_M"}.thenBy {it.size})
    }
}
