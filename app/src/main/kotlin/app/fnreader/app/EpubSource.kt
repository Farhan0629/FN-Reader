package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.net.Uri
import org.jsoup.Jsoup
import org.jsoup.nodes.*
import org.jsoup.parser.Parser
import java.io.*
import java.util.zip.ZipFile
import kotlin.math.*

// Treat EPUBs as data. Only read named archive entries, never run HTML scripts or fetch URLs.
class EpubSource(ctx:Context,entry:Entry):Source(){
    private val handle=if(entry.local)null else ctx.contentResolver.openFileDescriptor(entry.address(ctx),"r")
    private val zip=try{ZipFile(if(entry.local) entry.file(ctx) else File("/proc/self/fd/"+handle!!.fd))}catch(e:Exception){handle?.close();throw e}
    private val spine=ArrayList<String>()
    private val headings=HashMap<Int,String>()
    private val cache=android.util.LruCache<Int,TextPage>(5)
    private var coverName=""
    override val total get()=spine.size
    override val title:String
    override val author:String
    private fun resolve(base:String,path:String):String {
        val pathOnly=Uri.decode(path.substringBefore('#').substringBefore('?'))
        if(pathOnly.contains(':'))return ""
        val parts=ArrayList<String>()
        val combined=(if(pathOnly.startsWith('/'))"" else base.substringBeforeLast('/',""))+"/"+pathOnly
        for(s in combined.split('/'))when(s){
            ".",""->Unit
            ".."-> if(parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else->parts.add(s)
        }
        return parts.joinToString("/")
    }
    private fun bytes(path:String,maxSize:Int):ByteArray {
        val part=zip.getEntry(path) ?: throw IOException("Missing EPUB section")
        if(part.size>maxSize)throw IOException("Section too large")
        return zip.getInputStream(part).use{input->
            val buf=ByteArray(8192);val result=ByteArrayOutputStream()
            while(true){
                val n=input.read(buf)
                if(n<0)break
                if(n+result.size()>maxSize)throw IOException("Section too large")
                result.write(buf,0,n)
            }
            result.toByteArray()
        }
    }
    private fun xml(path:String)=Jsoup.parse(String(bytes(path,4 shl 20),Charsets.UTF_8),"",Parser.xmlParser())
    private fun Document.tag(n:String)=getAllElements().firstOrNull{it.tagName().substringAfterLast(':').equals(n,true)}
    init{
        try{
            val path=xml("META-INF/container.xml").tag("rootfile")?.attr("full-path")?:error("Invalid EPUB")
            val opf=xml(path)
            title=opf.tag("title")?.text().orEmpty().take(180)
            author=opf.tag("creator")?.text().orEmpty().take(100)
            val coverId=opf.selectFirst("meta[name=cover]")?.attr("content")
            val assets=HashMap<String,String>()
            var nav="";var ncx=""
            for(x in opf.select("item")){
                val file=resolve(path,x.attr("href"))
                assets[x.id()]=file
                val tags=x.attr("properties").split(" ")
                if("cover-image" in tags || x.id()==coverId)coverName=file
                if("nav" in tags)nav=file
                if(x.attr("media-type").contains("ncx"))ncx=file
            }
            for(x in opf.select("itemref")){
                val f=assets[x.attr("idref")]?:continue
                if(zip.getEntry(f)!=null)spine.add(f)
            }
            require(spine.isNotEmpty() && spine.size<=20000)
            runCatching{
                val index=spine.withIndex().associate{it.value to it.index}
                if(nav.isNotEmpty())for(a in xml(nav).select("nav a[href]")){
                    val i=index[resolve(nav,a.attr("href"))]?:continue
                    if(a.text().isNotBlank())headings.putIfAbsent(i,a.text().take(120))
                }
                if(ncx.isNotEmpty())for(a in xml(ncx).select("navPoint")){
                    val f=a.selectFirst("content")?.attr("src")?:continue
                    val i=index[resolve(ncx,f)]?:continue
                    val name=a.selectFirst("navLabel")?.text().orEmpty()
                    if(name.isNotBlank())headings.putIfAbsent(i,name.take(120))
                }
            }
        }catch(e:Exception){close();throw e}
    }
    override fun chapters()=spine.indices.map{Chapter(headings[it]?:"Section "+(it+1),Spot(it))}
    override fun text(page:Int):TextPage{
        cache.get(page)?.let{return it}
        val path=spine[page]
        val doc=Jsoup.parse(String(bytes(path,5 shl 20),Charsets.UTF_8))
        doc.select("script,style,iframe,object,form,template,[hidden],noscript").remove()
        val sb=StringBuilder()
        val pics=LinkedHashMap<Int,String>()
        val titles=ArrayList<IntRange>()
        val emphasis=ArrayList<Pair<IntRange,Int>>()
        val space=Regex("\\s+")
        fun line(){if(sb.isNotEmpty() && sb.last()!='\n')sb.append('\n')}
        fun visit(node:Node,depth:Int){
            if(depth>160 || sb.length>1500000)throw IOException("Section too complex")
            if(node is TextNode){
                val s=node.wholeText.replace(space," ")
                sb.append(if(sb.isEmpty()||sb.last().isWhitespace()) s.trimStart() else s)
            }
            if(node !is Element)return
            val tag=node.normalName()
            if(node.isBlock||tag=="br")line()
            if(tag=="li")sb.append("• ")
            if(tag=="img" || tag=="image"){
                val src=listOf("src","href","xlink:href").map{node.attr(it)}.firstOrNull{it.isNotBlank()}
                if(src!=null && pics.size<150){line();pics[sb.length]=resolve(path,src);sb.append('\uFFFC');line()}
            }
            val start=sb.length
            for(ch in node.childNodes())visit(ch,depth+1)
            if(tag.length==2 && tag[0]=='h' && tag[1] in '1'..'6' && sb.length>start)
                titles.add(start until sb.length)
            if(sb.length>start && emphasis.size<10000)when(tag){
                "em","i" -> emphasis.add((start until sb.length) to android.graphics.Typeface.ITALIC)
                "strong","b" -> emphasis.add((start until sb.length) to android.graphics.Typeface.BOLD)
            }
            if(node.isBlock)line()
        }
        visit(doc.body(),0)
        val label=doc.selectFirst("h1,h2,h3")?.text().orEmpty()
        if(label.isNotBlank())headings.putIfAbsent(page,label.take(120))
        val s=sb.toString().trimEnd()
        val result=TextPage(s.ifBlank{label.ifBlank{"This section contains no readable text."}},images=pics,headings=titles,emphasis=emphasis)
        cache.put(page,result);return result
    }
    override fun cover():Bitmap?=image(coverName.ifBlank{text(0).images.values.firstOrNull().orEmpty()},250,410)
    override fun image(path:String,w:Int,h:Int):Bitmap? = runCatching {
        val data=bytes(path,12 shl 20)
        val o=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeByteArray(data,0,data.size,o)
        if(o.outWidth<1 || o.outHeight<1)return@runCatching null
        o.inJustDecodeBounds=false
        while(o.outWidth/o.inSampleSize>w*1.55 || o.outHeight/o.inSampleSize>h*1.55)o.inSampleSize*=2
        BitmapFactory.decodeByteArray(data,0,data.size,o)
    }.getOrNull()
    override fun close(){zip.close();handle?.close()}
}
