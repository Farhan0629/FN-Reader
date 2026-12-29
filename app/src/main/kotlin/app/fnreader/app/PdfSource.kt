package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import com.tom_roush.pdfbox.text.*
import java.io.*
import kotlin.math.*

class PdfSource(private val ctx:Context,private val item:Entry):Source() {
    private val uri=item.address(ctx)
    private fun fd()=ctx.contentResolver.openFileDescriptor(uri,"r") ?: throw FileNotFoundException()
    private val reader=fd().let{p->try{PdfRenderer(p)}catch(t:Throwable){p.close();throw t}}
    override val total=reader.pageCount
    private var doc:PDDocument?=null
    private var raw:ParcelFileDescriptor?=null
    private var tried=false
    private fun document():PDDocument? {
        if(!tried) {
            tried=true
            try {
                val settings=MemoryUsageSetting.setupMixed(12L shl 20,96L shl 20).setTempDir(ctx.cacheDir)
                val p=fd();raw=p
                val f=if(item.local)item.file(ctx) else File("/proc/self/fd/"+p.fd)
                doc=if(f.canRead()) PDDocument.load(f,settings)
                    else ctx.contentResolver.openInputStream(uri)?.use{ PDDocument.load(it,settings) }
            } catch (t:Exception){ android.util.Log.w("FNReader","Text layer unavailable",t) }
        }
        return doc
    }
    private val crop=android.util.LruCache<Int,RectF>(64)
    private val texts=android.util.LruCache<Int,TextPage>(8)
    override fun text(page:Int):TextPage {
        texts.get(page)?.let{return it}
        val empty=TextPage("",simple=false)
        val d=document()?:return empty
        if(!d.currentAccessPermission.canExtractContent()) return empty
        val body=try {
            val pg=d.getPage(page)
            val x=Strip(page,pg.cropBox.width,pg.cropBox.height)
            x.getText(d)
            x.result(pg.rotation)
        }catch(t:Exception){empty}
        texts.put(page,body)
        return body
    }
    override fun chapters():List<Chapter> {
        val res=ArrayList<Chapter>()
        val d=document()?:return res
        val visited=HashSet<Any>()
        fun walk(parent:PDOutlineNode,depth:Int){
            if(depth>6) return
            var ch=parent.firstChild
            while(ch!=null && visited.size<1200) {
                val entry=ch
                if(!visited.add(entry.cosObject))break
                runCatching{
                    val dest=entry.findDestinationPage(d)
                    if(dest!=null){
                        val index=d.pages.indexOf(dest)
                        if(index in 0 until total) res.add(Chapter(entry.title?.take(150)?:"Page "+(index+1),Spot(index)))
                    }
                }
                walk(entry,depth+1)
                ch=entry.nextSibling
            }
        }
        d.documentCatalog.documentOutline?.let{walk(it,0)}
        return res
    }
    override fun cover():Bitmap=reader.openPage(0).use {pg->
        val w=240;val h=(w*pg.height.toLong()/max(1,pg.width)).toInt().coerceIn(60,480)
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE);pg.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }
    private fun detect(pg:PdfRenderer.Page):RectF {
        crop.get(pg.index)?.let{return RectF(it)}
        val w=228;val h=(w*pg.height.toLong()/max(1,pg.width)).toInt().coerceIn(80,480)
        val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.eraseColor(-1)
        pg.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        val px=IntArray(w*h);b.getPixels(px,0,w,0,0,w,h);b.recycle()
        var l=w;var r=0;var t=h;var bottom=0
        for(y in 1 until h-1) for(x in 1 until w-1){
            val c=px[y*w+x]
            if(minOf(Color.red(c),Color.green(c),Color.blue(c))<211){
                l=min(l,x);r=max(r,x);t=min(t,y);bottom=max(bottom,y)
            }
        }
        val rect=if(r<=l || bottom<=t) RectF(0f,0f,1f,1f) else RectF(
            ((l-5f)/w).coerceIn(0f,.23f),((t-6f)/h).coerceIn(0f,.17f),
            ((r+6f)/w).coerceIn(.77f,1f),((bottom+7f)/h).coerceIn(.83f,1f))
        crop.put(pg.index,RectF(rect))
        return rect
    }
    // A graphic ornament or chapter numeral has no character range. Keep it
    // outside the text stream so that existing highlights and search still line up.
    private val headers=android.util.LruCache<Int,RectF>(64)
    fun header(page:Int,t:TextPage):RectF? {
        headers.get(page)?.let{return it.takeUnless{r->r.isEmpty}}
        val first=t.words.minOfOrNull{it.rect.top}?:return null
        if(first !in .065f.. .72f)return null
        val result=runCatching{reader.openPage(page).use { pg->
            val w=320
            val h=(w*pg.height.toFloat()/pg.width).roundToInt().coerceIn(100,720)
            val stop=(h*(first-.009f)).toInt()
            val b=Bitmap.createBitmap(w,stop,Bitmap.Config.ARGB_8888)
            val px=IntArray(w*stop)
            try {
                b.eraseColor(Color.WHITE)
                val m=Matrix().apply{setScale(w.toFloat()/pg.width,h.toFloat()/pg.height)}
                pg.render(b,null,m,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                b.getPixels(px,0,w,0,0,w,stop)
            }finally{b.recycle()}
            var l=w;var r=0;var top=stop;var bottom=0
            for(y in 2 until stop)for(x in 10 until w-10){
                val c=px[y*w+x]
                if(Color.red(c)+Color.green(c)+Color.blue(c)<615){
                    l=min(l,x);r=max(r,x);top=min(top,y);bottom=max(bottom,y)
                }
            }
            if(bottom-top<max(4f,.014f*h) || r-l<3 || abs((r+l)-w)>.32f*w ||
                bottom>=stop-1 || r-l>w*.91f) RectF()
            else RectF(max(0,l-10)/w.toFloat(),max(0,top-8)/h.toFloat(),
                min(w,r+11)/w.toFloat(),min(stop,bottom+9)/h.toFloat())
        }}.getOrDefault(RectF())
        headers.put(page,result)
        return result.takeUnless{it.isEmpty}
    }
    private val drawings=android.util.LruCache<Int,List<Figure>>(32)
    /** Artwork between and below the text lines. Opening art above them is left to [header]. */
    fun figures(page:Int,t:TextPage,hasHeader:Boolean):List<Figure> {
        if(!t.simple)return emptyList()
        drawings.get(page)?.let{return it}
        val result=runCatching{reader.openPage(page).use { pg->
            val w=420
            val h=(w*pg.height.toFloat()/pg.width).roundToInt().coerceIn(100,1200)
            val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val px=IntArray(w*h)
            try{
                b.eraseColor(Color.WHITE)
                pg.render(b,null,Matrix().apply{setScale(w.toFloat()/pg.width,h.toFloat()/pg.height)},
                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                b.getPixels(px,0,w,0,0,w,h)
            }finally{b.recycle()}
            findFigures(px,w,h,t.rows,t.text.length,!hasHeader)
        }}.getOrDefault(emptyList())
        drawings.put(page,result)
        return result
    }
    /** One region of a source page on white, [w] by [h] pixels. */
    fun picture(page:Int,box:Box,w:Int,h:Int):Bitmap = reader.openPage(page).use { pg->
        val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE)
        val sx=w/((box.right-box.left)*pg.width);val sy=h/((box.bottom-box.top)*pg.height)
        val m=Matrix().apply{setScale(sx,sy);postTranslate(-box.left*pg.width*sx,-box.top*pg.height*sy)}
        pg.render(b,null,m,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        b
    }
    fun bounds(page:Int,fit:Boolean,adjust:Int):Pair<Float,RectF> = reader.openPage(page).use { pg->
        val box=if(!fit)RectF(0f,0f,1f,1f) else detect(pg).apply{
            inset(adjust/100f,adjust/100f)
            left=left.coerceAtLeast(0f);top=top.coerceAtLeast(0f);right=right.coerceAtMost(1f);bottom=bottom.coerceAtMost(1f)
        }
        (pg.height.toFloat()/max(1,pg.width)).coerceIn(.02f,100f) to box
    }
    // area is the full source page in screen coordinates, even when clipped.
    fun paint(page:Int,area:RectF,b:Bitmap,clip:Rect) {
        reader.openPage(page).use { pg->
            val m=Matrix()
            m.setScale(area.width()/pg.width,area.height()/pg.height)
            m.postTranslate(area.left,area.top)
            pg.render(b,clip,m,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }
    override fun close(){runCatching{reader.close()};runCatching{doc?.close()};runCatching{raw?.close()}}
}

private class Strip(val pageIndex:Int,val pw:Float,val ph:Float):PDFTextStripper(){
    private val pieces=ArrayList<Piece>()
    private var length=0
    private var line=false
    private var para=false
    private var gaps=0
    init{startPage=0;sortByPosition=true;setShouldSeparateByBeads(false)}
    override fun processPages(pages:PDPageTree){processPage(pages.get(pageIndex))}
    override fun writeLineSeparator(){line=true}
    override fun writeParagraphStart(){para=true}
    override fun writeParagraphSeparator(){para=true}
    override fun writeWordSeparator(){}
    override fun writeString(s:String,positions:MutableList<TextPosition>){
        if(positions.isEmpty() || s.isBlank())return
        if(length>400000) throw IOException("Page too dense")
        val box=RectF(1f,1f,0f,0f)
        for(p in positions){
            val x=p.xDirAdj/pw;val y=p.yDirAdj/ph
            box.union(x,y-max(1f,p.heightDir*1.2f)/ph,x+max(.5f,p.widthDirAdj)/pw,y+p.heightDir*.32f/ph)
        }
        val prev=pieces.lastOrNull()?.box
        if(prev!=null && !line && box.left-prev.right>.085f && abs(box.top-prev.top)<.012f)gaps++
        pieces.add(Piece(s.trim(),Box(box.left,box.top,box.right,box.bottom),line,para))
        line=false;para=false
        length+=s.length+1
    }
    fun result(turn:Int):TextPage {
        val joined=joinPieces(pieces)
        val s=joined.text
        val words=joined.spans.mapIndexed{i,span->
            val b=pieces[i].box
            Word(span.first,span.last+1,RectF(b.left,b.top,b.right,b.bottom))
        }
        return TextPage(s,words,turn==0 && gaps<3 && s.length>=18 && s.count{it.isLetterOrDigit()}>10 && s.count{it=='\uFFFD'}<=s.length/50,
            rows=joined.rows,column=joined.column)
    }
}
