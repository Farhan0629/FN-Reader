package app.fnreader.app

import android.content.*
import android.graphics.*
import android.net.Uri
import org.json.*
import java.io.File
import java.util.UUID

const val ORIGINAL=0
const val FIT=1
const val BOOK=2
const val PAPER=0
const val WHITE=1
const val NIGHT=2
val papers=intArrayOf(0xfff7efda.toInt(),Color.WHITE,0xff1f2321.toInt())
val inks=intArrayOf(0xff30291f.toInt(),0xff191a18.toInt(),0xffe6e0cf.toInt())
val forest=0xff153b31.toInt()
val cream=0xfff9efd9.toInt()
val ink=0xff30291f.toInt()
val muted=0xff635b4b.toInt()
val rust=0xff8d5929.toInt()
val rule=0xffd5bf93.toInt()
val gold=0xffe3bd78.toInt()
fun pageLabel(epub:Boolean, page:Int, total:Int) =
    (if(epub) "Section " else "PDF ") + (page+1).toString()+" / "+total

// A source page is never a screen count. Offset is a character index inside it.
// Y is the original page fraction used when no selectable text exists.
data class Spot(val page:Int=0, val offset:Int=0, val y:Float=0f,val legacy:Boolean=false) {
    fun json()=JSONArray().put(page).put(offset).put(y.toDouble()).put(legacy)
    companion object {
        fun read(a:JSONArray?)=if(a==null) Spot() else Spot(a.optInt(0),a.optInt(1),a.optDouble(2,0.0).toFloat(),a.optBoolean(3,true))
    }
}
data class Style(val mode:Int=FIT,val theme:Int=PAPER,val size:Int=19,val margin:Int=24,
                 val spacing:Int=150,val serif:Boolean=true,val curl:Boolean=true,
                 val footer:Boolean=true,val crop:Int=0,val brightness:Int=0,
                 // 0 automatic, -1 whole trimmed page, 1..100 percent of available width
                 val wideFit:Int=0,val tallFit:Int=0,val justify:Boolean=false,val spread:Boolean=true) {
    fun json()=JSONArray().put(mode).put(theme).put(size).put(margin).put(spacing)
        .put(serif).put(curl).put(footer).put(crop).put(brightness).put(wideFit).put(tallFit).put(justify).put(spread)
    companion object {
        fun read(a:JSONArray?)=if(a==null) Style() else Style(a.getInt(0),a.getInt(1),a.getInt(2),
            a.getInt(3),a.getInt(4),a.getBoolean(5),a.getBoolean(6),a.getBoolean(7),a.getInt(8),a.getInt(9),
            a.optInt(10,0),a.optInt(11,0),a.optBoolean(12,false),a.optBoolean(13,true))
    }
}
data class Mark(val loc:Spot,val label:String,val end:Int= -1) {
    fun json()=JSONArray().put(loc.json()).put(label).put(end)
}
data class Zoom(val scale:Float=1f,val x:Float=.5f,val y:Float=.5f)
class Entry(val id:String=UUID.randomUUID().toString(), var uri:String="", var title:String="",
            var epub:Boolean=false,var author:String="", var local:Boolean=false) {
    var total=0
    // A reader's decision, independent of the current page, recency and streaks.
    var completed=false
    var loc=Spot()
    var zoom=Zoom()
    var used=System.currentTimeMillis()
    var style=Style()
    val marks=ArrayList<Mark>()
    fun label(p:Int=loc.page)=pageLabel(epub,p,total)
    fun cover(c:Context)=File(c.cacheDir,"cover-$id.jpg")
    fun file(c:Context)=File(c.filesDir,"book-$id")
    fun address(c:Context)=if(local) Uri.fromFile(file(c)) else Uri.parse(uri)
    fun save(c:Context) {
        val list=JSONArray()
        marks.forEach{list.put(it.json())}
        val json=JSONObject().put("title",title).put("uri",uri).put("epub",epub).put("author",author)
            .put("local",local).put("used",used).put("total",total).put("loc",loc.json())
            .put("zoom",JSONArray().put(zoom.scale.toDouble()).put(zoom.x.toDouble()).put(zoom.y.toDouble()))
            .put("style",style.json()).put("marks",list).put("completed",completed)
        c.getSharedPreferences("shelf",0).edit().putString(id,json.toString()).apply()
    }
    companion object {
        fun all(c:Context):MutableList<Entry> = c.getSharedPreferences("shelf",0).all.mapNotNull{(k,v)->
            runCatching {
                val j=JSONObject(v.toString())
                Entry(k,j.getString("uri"),j.getString("title"),j.getBoolean("epub"),j.optString("author"),j.optBoolean("local")).apply {
                    completed=j.optBoolean("completed",false)
                    total=j.optInt("total");used=j.optLong("used");loc=Spot.read(j.optJSONArray("loc")).let{if(epub)it.copy(legacy=false)else it};style=Style.read(j.optJSONArray("style"))
                    j.optJSONArray("zoom")?.let{zoom=Zoom(it.getDouble(0).toFloat(),it.getDouble(1).toFloat(),it.getDouble(2).toFloat())}
                    j.optJSONArray("marks")?.let{ a-> for(i in 0 until a.length()){
                        val m=a.getJSONArray(i); marks.add(Mark(Spot.read(m.optJSONArray(0)).let{if(epub)it.copy(legacy=false)else it},m.getString(1),m.getInt(2)))
                    }}
                }
            }.getOrNull()
        }.sortedByDescending{it.used}.toMutableList()
    }
}
data class Chapter(val name:String,val pos:Spot)
data class Word(val start:Int,val end:Int,val rect:RectF)
data class TextPage(val text:String,val words:List<Word> = emptyList(),val simple:Boolean=true,
                    val images:Map<Int,String> = emptyMap(),val headings:List<IntRange> = emptyList(),
                    val emphasis:List<Pair<IntRange,Int>> = emptyList(),
                    val lines:List<PdfLine> = emptyList(),val oldOffsets:IntArray?=null,
                    val rasters:List<RectF> = emptyList(),val typography:PdfType?=null) {
    fun remap(offset:Int)=if(offset<=0 || oldOffsets==null)offset else oldOffsets.getOrElse(offset){text.length}
    fun resolve(loc:Spot)=if(!loc.legacy || oldOffsets==null)loc else loc.copy(offset=remap(loc.offset),legacy=false)
}
data class Spec(val w:Int,val h:Int,val d:Float,val style:Style)
data class Sheet(val bitmap:Bitmap,val pos:Spot,val before:Spot?,val after:Spot?,
                 val body:TextPage,val boxes:List<Word>,val mode:Int,val area:RectF?=null,val fallback:Boolean=false,
                 val end:Int=Int.MAX_VALUE,val fitWidth:Float=1f,val minWidth:Float=1f)
abstract class Source:java.io.Closeable {
    abstract val total:Int
    abstract fun text(page:Int):TextPage
    abstract fun chapters():List<Chapter>
    abstract fun cover():Bitmap?
    open fun image(path:String,w:Int,h:Int):Bitmap?=null
    open val author=""
    open val title=""
}
