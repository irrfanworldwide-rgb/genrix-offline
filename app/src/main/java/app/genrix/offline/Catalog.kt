package app.genrix.offline

import org.json.JSONArray
import java.net.URLEncoder

data class Filter(val author:String="",val sort:String="Trending",val type:String="GGUF") {
    fun path(term:String):String {
        fun enc(v:String)=URLEncoder.encode(v,"UTF-8")
        val args=mutableListOf("limit=30","expand=lastModified&expand=likes&expand=downloads&expand=tags&expand=pipeline_tag&expand=gated&expand=private&expand=gguf")
        val search=if(type=="Coding" && !term.contains("cod",true)) (term+" coder").trim() else term
        if(search.isNotBlank()) args+="search="+enc(search)
        if(author.isNotBlank()) args+="author="+enc(author.trim())
        if(type=="GGUF") args+="filter=gguf"
        if(type=="Vision") args+="pipeline_tag=image-text-to-text"
        val order=when(sort){
            "Trending"->"trendingScore"
            "Latest"->"lastModified"
            "Likes"->"likes"
            "Downloads"->"downloads"
            else->null
        }
        if(order!=null) args+="sort=$order&direction=-1"
        return "?"+args.joinToString("&")
    }
}
data class Entry(val id:String,val downloads:Long,val likes:Long,val date:String,val vision:Boolean,val gguf:Boolean,val gated:Boolean,val family:String,val sample:Long)
data class Page(val rows:List<Entry>,val next:String?)
fun decodePage(raw:String,link:String?):Page {
    val data=JSONArray(raw)
    val rows=(0 until data.length()).mapNotNull {
        val o=data.getJSONObject(it)
        val id=o.optString("id")
        if(o.optBoolean("private") || Hub.repoId(id)!=id) return@mapNotNull null
        val tags=o.optJSONArray("tags")?.toString().orEmpty().lowercase()
        Entry(id,o.optLong("downloads",-1),o.optLong("likes",-1),o.optString("lastModified").take(10),
            o.optString("pipeline_tag")=="image-text-to-text" || tags.contains("image-text-to-text") || tags.contains("vision"),
            tags.contains("\"gguf\"") || id.endsWith("-GGUF",true) || o.has("gguf"),o.optString("gated","false")!="false",
            o.optJSONObject("gguf")?.optString("architecture").orEmpty(),
            o.optJSONObject("gguf")?.optLong("totalFileSize")?:0L)
    }
    val next=link?.split(",")?.firstOrNull {it.contains("rel=\"next\"") || it.contains("rel=next")}
        ?.substringAfter("<")?.substringBefore(">")?.takeIf {it.startsWith("https://huggingface.co/api/models?") || it.startsWith("/api/models?")}
        ?.let {"?"+it.substringAfter("?")}
    return Page(rows,next)
}
