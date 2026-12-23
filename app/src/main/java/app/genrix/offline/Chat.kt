package app.genrix.offline

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Turn(val question:String, val answer:String="", val photo:String="", val note:String="")
data class ThreadInfo(val id:String, val title:String, val date:String, val hasPhoto:Boolean)

class Chat(private val app: Application): AndroidViewModel(app) {
    private val preferences=app.getSharedPreferences("ui",0)
    var quick by mutableStateOf(preferences.getBoolean("quick",false))
    fun toggleQuick(enabled:Boolean){
        quick=enabled
        preferences.edit().putBoolean("quick",enabled).apply()
    }
    val models=Models(app)
    var device by mutableStateOf(models.device())
    var overrideChoice by mutableStateOf<Choice?>(null)
    var compatible by mutableStateOf(false)
    fun refreshDevice(){ device=models.device() }
    var active by mutableStateOf(models.current() ?: models.default)
    var pack by mutableStateOf(models.pack(active))
    var showModels by mutableStateOf(false)
    var transfer by mutableStateOf<Choice?>(null)
    private var worker:ModelPack?=null
    var lastChange by mutableLongStateOf(0L)
    var alert by mutableStateOf("")
    var loading by mutableStateOf(false)
    var repos by mutableStateOf(emptyList<Entry>())
    var browsing by mutableStateOf(false)
    var filter by mutableStateOf(Filter())
    var nextPage by mutableStateOf<String?>(null)
    var speed by mutableStateOf("")
    var variants by mutableStateOf(emptyList<Choice>())
    var query by mutableStateOf("")
    var selectedRepo by mutableStateOf("")
    var lookupMessage by mutableStateOf("")
    private var searchJob:Job?=null
    private var lookupVersion=0
    val available get()=app.noBackupFilesDir.usableSpace
    fun clearSearch(keepResults:Boolean=false) {
        lookupVersion++; searchJob?.cancel()
        loading=false; lookupMessage=""; variants=emptyList(); selectedRepo=""
        if(!keepResults) { repos=emptyList();nextPage=null }
    }
    fun lookup(repo:String?=null, more:Boolean=false) {
        val term=query.trim()
        val id=repo ?: Hub.repoId(term)
        val path=if(more) nextPage ?: return else filter.path(term)
        if(more && loading) return
        browsing=true
        clearSearch(repo!=null || more)
        if(term.contains("hf_") || filter.author.contains("hf_") || (id==null && term.contains("/"))) {
            lookupMessage="Enter a model name or public repository, never an access token."
            return
        }
        val version=lookupVersion
        selectedRepo=id.orEmpty()
        loading=true
        searchJob=viewModelScope.launch {
            try {
                if(id==null) {
                    val matches=withContext(Dispatchers.IO){Hub.page(path)}
                    if(version!=lookupVersion) return@launch
                    repos=(repos+matches.rows).distinctBy {it.id}
                    nextPage=matches.next?.takeUnless {it==path}
                    if(repos.isEmpty()) lookupMessage="No models found. Try another author or filter."
                } else {
                    val picks=withContext(Dispatchers.IO){Hub.files(id,models)}
                    if(version!=lookupVersion) return@launch
                    variants=picks
                    if(picks.isEmpty()) lookupMessage="No complete GGUF weight set with checksums. Try Qwen3 0.6B in Featured."
                }
            }catch(e:Exception) {
                if(version==lookupVersion) lookupMessage=when(e){
                    is IllegalArgumentException -> e.message ?: "This model is unsupported."
                    else -> e.message?.takeIf { it.startsWith("Hugging Face") || it.startsWith("Use a public") }
                        ?: "Could not reach Hugging Face. Check your connection and retry."
                }
            }finally { if(version==lookupVersion) loading=false }
        }
    }
    private val chats = File(app.noBackupFilesDir,"chats").apply { mkdirs() }
    private val camera = File(app.cacheDir,"camera").apply { mkdirs() }
    val capture = File(camera,"photo.jpg")
    var ready by mutableStateOf(pack.ready())
    var progress by mutableLongStateOf(pack.progress())
    var downloading by mutableStateOf(false)
    var checking by mutableStateOf(false)
    var error by mutableStateOf("")
    var draft by mutableStateOf("")
    var image by mutableStateOf<Bitmap?>(null)
    var turns by mutableStateOf(listOf<Turn>())
    var history by mutableStateOf(listOf<ThreadInfo>())
    var busy by mutableStateOf(false)
    var generating by mutableStateOf(false)
    var reply by mutableStateOf("")
    private var id = UUID.randomUUID().toString()
    private fun folder(key:String=id) = File(chats,key)
    fun photo(name:String) = File(folder(),name)
    private fun store(key:String=id) = AtomicFile(File(folder(key),"chat.json"))
    private fun read(key:String) = JSONObject(String(store(key).readFully(),Charsets.UTF_8))
    init { refresh() }

    private fun refresh() {
        history = chats.listFiles().orEmpty().filter { it.isDirectory }
            .sortedByDescending { File(it,"chat.json").lastModified() }
            .mapNotNull { runCatching { val obj=read(it.name)
                val whenSaved=java.util.Date(File(it,"chat.json").lastModified())
                val date=java.text.SimpleDateFormat("d MMM · h:mm a",java.util.Locale.getDefault()).format(whenSaved)
                ThreadInfo(it.name,obj.getString("title"),date,obj.optBoolean("hasPhoto")) }.getOrNull() }
    }
    private fun save() {
        runCatching {
            folder().mkdirs()
            val items=JSONArray()
            for (t in turns) items.put(JSONObject().put("q",t.question).put("a",t.answer)
                .put("photo",t.photo).put("note",t.note))
            val data=JSONObject().put("title",turns.first().question.take(60)).put("turns",items).put("hasPhoto",turns.any{ it.photo.isNotBlank() })
            val file=store()
            val stream=file.startWrite()
            try { stream.write(data.toString().toByteArray()); file.finishWrite(stream) }
            catch(e:Exception) { file.failWrite(stream); throw e }
            refresh()
        }.onFailure { error="Could not save this conversation. Check free storage." }
    }
    fun open(key:String?=null) {
        if (busy) return
        try {
            val items=key?.let { read(it).getJSONArray("turns") } ?: JSONArray()
            turns=List(items.length()) { i -> items.getJSONObject(i).run {
                Turn(getString("q"),getString("a"),optString("photo"),optString("note"))
            }}
            id=key ?: UUID.randomUUID().toString()
            draft=""; image=null; reply=""; error=""
        } catch(e:Exception) { error="This chat could not be opened." }
    }
    fun delete(key:String) {
        if (busy) return
        if (!folder(key).deleteRecursively()) { error="Could not delete the chat."; return }
        if (id==key) open()
        refresh()
    }
    fun activate(item:Choice) {
        if(busy || downloading) return
        val next=models.pack(item)
        if(!next.ready()){alert="Download the model first.";return}
        if(!item.photos && image!=null){alert="Remove the attached image before using a text-only model.";return}
        busy=true
        viewModelScope.launch {
            try {
                if(active.key!=item.key) withContext(Dispatchers.IO) {Engine.unload()}
                active=item; pack=next; ready=true
                models.select(item); lastChange++; alert=""; error=""
                showModels=false
            } finally {busy=false}
        }
    }
    fun pause() {worker?.pause=true}
    fun download(item:Choice=models.default) = request(item,false)
    fun request(item:Choice,overrideRam:Boolean) {
        if(downloading || busy) return
        val target=models.pack(item)
        refreshDevice()
        if(!item.supported){alert="Unsupported architecture";return}
        if(!device.hasSpace(item.size-target.progress())){alert="Free more storage before downloading.";return}
        if(!device.fits(item.size) && !overrideRam){overrideChoice=item;return}
        if(target.ready()){activate(item);return}
        speed=""
        val start=android.os.SystemClock.elapsedRealtime()
        val initial=target.progress()
        runCatching {app.startForegroundService(android.content.Intent(app,TransferService::class.java))}
            .onFailure { alert="Keep Genrix open for this download." }
        models.remember(item)
        transfer=item;worker=target;progress=target.progress()
        downloading=true;checking=false;alert="";error=""
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    target.install { n, verify -> viewModelScope.launch(Dispatchers.Main) {
                        if(worker===target){progress=n;checking=verify
                            val ms=android.os.SystemClock.elapsedRealtime()-start
                            if(ms>500) speed=String.format(java.util.Locale.US,"%.2f MB/s",(n-initial)/1000.0/ms)
                        }
                    }}
                }
            } catch(e:Exception) {
                if(!target.pause) alert=e.message?.take(140)?.takeUnless {it.contains("https:")}
                    ?: "Could not download. Check your connection and resume."
            } finally {
                app.stopService(android.content.Intent(app,TransferService::class.java))
                refreshDevice();progress=target.progress();downloading=false;checking=false;worker=null;lastChange++
                if(target.ready()) {
                    transfer=null
                    if(!ready) activate(item) else alert="Download complete. Tap Use to switch."
                } else if(target.pause) alert="Paused. You can resume this download later."
            }
        }
    }
    fun remove(item:Choice=active) {
        if(busy || downloading) return
        busy=true
        viewModelScope.launch {
            try {
                val current=active.key==item.key
                withContext(Dispatchers.IO) {
                    if(current) Engine.unload()
                    models.pack(item).remove()
                }
                models.clear(item);refreshDevice()
                if(current) {
                    val other=models.current()
                    active=other ?: models.default;models.select(other)
                    pack=models.pack(active);ready=pack.ready()
                }
                if(transfer?.key==item.key) transfer=null
                alert="Removed model files. Chats are unchanged."
            } catch(e:Exception) {alert="Could not remove model files."}
            finally {busy=false; lastChange++}
        }
    }
    fun attach(uri:Uri, fromCamera:Boolean=false) {
        if (busy) return
        if(!active.photos){showModels=true;alert="Choose a photo model first.";return}
        busy=true; error=""
        viewModelScope.launch {
            try {
                image=withContext(Dispatchers.IO) {
                    val source=ImageDecoder.createSource(app.contentResolver,uri)
                    ImageDecoder.decodeBitmap(source) { decoder,info,_ ->
                        val w=info.size.width; val h=info.size.height
                        require(maxOf(w,h).toLong() <= minOf(w,h)*18L)
                        val scale=minOf(1f,704f/maxOf(w,h))
                        decoder.setTargetSize((w*scale).toInt().coerceAtLeast(1),(h*scale).toInt().coerceAtLeast(1))
                        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
                    }
                }
            } catch(e:Exception) { error="Cannot read this image. Try a JPG or PNG." }
            finally { if(fromCamera) capture.delete(); busy=false }
        }
    }

    private fun rgb(bitmap:Bitmap):ByteArray {
        val pixels=IntArray(bitmap.width*bitmap.height)
        bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
        return ByteArray(pixels.size*3) { i ->
            (pixels[i/3] shr (16 - 8*(i%3))).toByte()
        }
    }

    private fun prompt(context:List<Turn>, usePhoto:Boolean):ByteArray {
        fun clean(s:String)=s.replace("<|","< |").replace("<__media__>","[image]").replace('\u0000',' ')
        if(active.arch!="qwen35" && active.arch!="qwen3") {
            val parts=mutableListOf("You are Genrix. Give a brief, accurate reply in the user's language.")
            context.forEachIndexed {i,t->
                parts.add(clean(t.question))
                if(i<context.lastIndex) parts.add(clean(t.answer))
            }
            return parts.joinToString("\u0000",prefix="\u0000").toByteArray()
        }
        val sb=StringBuilder("<|im_start|>system\nYou are Genrix, a helpful assistant. Give brief, accurate answers. Match the user's language, including Hinglish.<|im_end|>\n")
        val latest=context.indexOfLast { it.photo.isNotEmpty() }
        context.forEachIndexed { i,t ->
            sb.append("<|im_start|>user\n")
            if (usePhoto && i==latest) sb.append("<__media__>\n")
            sb.append(clean(t.question)).append("<|im_end|>\n<|im_start|>assistant\n")
            if(i<context.lastIndex) sb.append(clean(t.answer)).append("<|im_end|>\n")
        }
        return sb.append("<think>\n\n</think>\n\n").toString().toByteArray()
    }

    fun send(retry:Boolean=false) {
        if(busy || !ready || (retry && turns.isEmpty())) return
        if(!active.photos && (image!=null || (retry && turns.last().photo.isNotEmpty()))) {
            alert="Choose a model with photo support.";showModels=true;return
        }
        val current = if(retry) turns.last().copy(answer="",note="") else {
            if (draft.isBlank() && image==null) return
            Turn(draft.trim().ifEmpty { "Describe this image." },photo=if(image==null) "" else "${UUID.randomUUID()}.jpg")
        }
        val attached=if(retry) null else image
        if(!retry) {draft=""; image=null}
        turns=(if(retry) turns.dropLast(1) else turns)+current
        busy=true; generating=true; reply=""; error=""
        Engine.reset()
        viewModelScope.launch {
            var note=""
            var result=""
            try {
                if(attached!=null) withContext(Dispatchers.IO) {
                    folder().mkdirs()
                    photo(current.photo).outputStream().use { check(attached.compress(Bitmap.CompressFormat.JPEG,90,it)) }
                }
                save()
                val status=withContext(Dispatchers.Default) {
                    var window=turns.takeLast(if(quick) 2 else 5)
                    val latest=if(!active.photos) null else window.lastOrNull { it.photo.isNotEmpty() }?.photo
                    val bmp=attached ?: latest?.let { requireNotNull(BitmapFactory.decodeFile(photo(it).path)) }
                    val bytes=bmp?.let { rgb(it) }
                    var code:Int
                    while(true) {
                        val include=active.photos && window.any { it.photo.isNotEmpty() }
                        code=Engine.generate(pack.dir.path,prompt(window,include),if(include) bytes else null,
                            bmp?.width ?: 0,bmp?.height ?: 0) { output ->
                            val value=output.toString(Charsets.UTF_8).trimEnd('\uFFFD')
                            result=value
                            viewModelScope.launch(Dispatchers.Main) { if(generating) reply=value }
                        }
                        if(code!=-3 || window.size<=1) break
                        window=window.drop(1)
                    }
                    code
                }
                note=when(status) {
                    0 -> if(result.isBlank()) "No response. Try rephrasing." else ""
                    1 -> "Stopped"
                    2 -> "Response limit reached"
                    -1 -> "Could not load the model. Close other apps and retry."
                    -2 -> "Image could not be processed."
                    -3 -> "Message too long. Try a shorter question."
                    -5 -> "Unsupported chat format. Choose a different model."
                    else -> "Generation failed. Please retry."
                }
            } catch(e:Exception) { note="Unable to process this message. Check storage and retry." }
            finally {
                turns=turns.dropLast(1)+current.copy(answer=result.trim(),note=note)
                generating=false; busy=false; reply=""; save()
            }
        }
    }
    override fun onCleared() {
        worker?.pause=true
        if(generating) Engine.cancel()
        super.onCleared()
    }
}
