package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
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
    // Metadata only. A page is analysed once on demand, never during a full-book search.
    private val drawings=android.util.LruCache<Int,PdfArt>(32)
    fun artwork(page:Int,t:TextPage):PdfArt {
        drawings.get(page)?.let{return it}
        val result=try {
            reader.openPage(page).use{pg->detectArt(pg,t.lines,t.rasters)}
        }catch(_:Exception){PdfArt(unsafe=true)}
        drawings.put(page,result)
        return result
    }
    fun header(page:Int,t:TextPage):RectF?=artwork(page,t).items.firstOrNull{it.at==0}?.rect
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

data class PdfLine(val at:Int,val rect:RectF)

// PDFBox may pass a whole line, a word, or a run containing embedded tab glyphs.
// Retain the old normalized run boundaries for migrating saved character offsets.
private class Strip(val pageIndex:Int,val pw:Float,val ph:Float):PDFTextStripper(){
    private val type=TypeCollector()
    private val glyphs=ArrayList<TextPosition>()
    private val previous=StringBuilder()
    private val text=StringBuilder()
    private val words=ArrayList<Word>()
    private val lines=ArrayList<PdfLine>()
    private var line=false
    private var para=false
    private var gaps=0
    private var rotated=false
    private var oldBox:RectF?=null
    private var left=1f
    private var lastBase=-1f
    init{startPage=0;sortByPosition=true;setShouldSeparateByBeads(false)}
    private val rasters=ArrayList<RectF>()
    private var x0=0f
    private var y0=0f
    override fun processPages(pages:PDPageTree){
        val page=pages.get(pageIndex)
        x0=page.cropBox.lowerLeftX
        y0=page.cropBox.lowerLeftY
        processPage(page)
    }
    // Record the image bounds from the text pass, without decoding image data.
    // This catches images beside lines, very pale art and OCR scans behind text.
    override fun processOperator(operator:Operator, operands:MutableList<COSBase>){
        if(rasters.size<=64 && (operator.name=="Do" || operator.name=="BI")){
            val key=operands.firstOrNull() as? COSName
            if(operator.name=="BI" || (key!=null && resources?.isImageXObject(key)==true)){
                val m=graphicsState.currentTransformationMatrix
                var l=1f;var r=0f;var top=1f;var bottom=0f
                for(i in 0..3){
                    val xy=m.transformPoint((i%2).toFloat(),(i/2).toFloat())
                    val x=(xy.x-x0)/pw;val y=1f-(xy.y-y0)/ph
                    l=min(l,x);r=max(r,x);top=min(top,y);bottom=max(bottom,y)
                }
                if(r-l>.004f && bottom-top>.002f)rasters.add(RectF(l,top,r,bottom))
            }
        }
        super.processOperator(operator,operands)
    }
    override fun writeLineSeparator(){line=true}
    override fun writeParagraphStart(){para=true}
    override fun writeParagraphSeparator(){para=true}
    override fun writeWordSeparator(){}
    private fun boxOf(p:TextPosition):RectF {
        val x=p.xDirAdj/pw;val y=p.yDirAdj/ph
        return RectF(x,y-max(1f,p.heightDir*1.2f)/ph,x+max(.5f,p.widthDirAdj)/pw,y+p.heightDir*.32f/ph)
    }
    private fun space(c:Char)=c.isWhitespace()||c=='\u200b'||c=='\u0000'
    private fun emit(token:String,box:RectF,baseline:Float){
        if(token.isEmpty())return
        val last=lines.lastOrNull()?.rect
        val newLine=last==null || line || baseline-lastBase>max(last.height(),box.height())*.61f
        if(last!=null){
            val prev=words.last().rect
            val dy=box.top-last.bottom
            val indent=(box.left-min(left,last.left))*pw
            val em=box.height()*ph
            val paragraph=newLine && (dy>max(last.height(),box.height())*.68f ||
                (indent>em*.68f && box.left>last.left+.008f) ||
                (last.right<.64f && last.width()>.08f && box.left<=last.left+.015f) ||
                (para && (dy>box.height()*.36f || indent>em*.5f || last.right<.76f)))
            if(!newLine && box.left-prev.right>.085f)gaps++
            if(paragraph)text.append('\n')
            else if(newLine && (text.endsWith('-') || text.endsWith('\u00ad')))Unit
            else text.append(' ')
        }
        val at=text.length
        if(newLine){
            lines.add(PdfLine(at,RectF(box)))
            left=min(left,box.left)
        }else last!!.union(box)
        if(glyphs.size==token.length){
            for(i in glyphs.indices)type.record(at+i,glyphs[i])
        }else if(glyphs.isNotEmpty())type.record(at,glyphs.first(),token.length)
        glyphs.clear()
        text.append(token)
        words.add(Word(at,text.length,box))
        lastBase=baseline
        line=false;para=false
    }
    override fun writeString(s:String,positions:MutableList<TextPosition>){
        if(positions.isEmpty() || s.isBlank())return
        if(previous.length>400000 || positions.size>400000)throw IOException("Page too dense")
        val box=RectF()
        for(p in positions){
            if(p.dir!=0f)rotated=true
            box.union(boxOf(p))
        }
        oldBox?.let{prev->
            if(para || (line && (box.top-prev.bottom>prev.height()*.95f || prev.right<.62f)))previous.append('\n')
            else if(!(line && previous.endsWith('-')))previous.append(' ')
        }
        previous.append(s.trim());oldBox=box

        // Keep PDFBox's Unicode order for ligatures and bidi runs. Use geometry
        // only when there is a one-to-one correspondence to the source characters.
        val token=StringBuilder()
        var group=RectF()
        var base=positions.first().yDirAdj/ph
        var prior:TextPosition?=null
        fun flush(){
            if(token.isEmpty())return
            emit(token.toString(),group,base)
            token.clear();group=RectF()
        }
        val aligned=positions.size==s.length && positions.indices.all{
            val u=positions[it].unicode
            u!=null && u.length==1 && (u[0]==s[it] || (space(u[0])&&space(s[it])))
        }
        if(!aligned){
            var cursor=0
            for(p in positions){
                val u=p.unicode.orEmpty()
                if(u.isNotEmpty() && s.startsWith(u,cursor))cursor+=u.length else {cursor=-1;break}
            }
            if(cursor==s.length){
                for(p in positions)for(c in p.unicode)if(space(c))flush() else{
                    glyphs.add(p);token.append(c);group=RectF(box)
                }
            }else for(c in s)if(space(c))flush() else{
                glyphs.add(positions.first());token.append(c);group=RectF(box)
            }
            flush()
            return
        }
        for(i in positions.indices){
            val p=positions[i];val ch=s[i]
            if(space(ch)){flush();prior=null;continue}
            val last=prior
            if(last!=null){
                val dx=p.xDirAdj-last.xDirAdj-last.widthDirAdj
                val em=max(1f,min(last.heightDir,p.heightDir))
                val threshold=(p.widthOfSpace*.48f).coerceIn(.21f*em,.39f*em)
                if(dx>threshold && abs(p.yDirAdj-last.yDirAdj)<em*.35f && ch !in ",.;:!?)]}")flush()
            }
            if(token.isEmpty())base=p.yDirAdj/ph
            group.union(boxOf(p));glyphs.add(p);token.append(ch);prior=p
        }
        flush()
    }
    fun result(turn:Int):TextPage {
        val s=text.toString()
        // Both streams contain identical non-space characters. Walk once to map
        // old saved highlights/bookmarks even when a missing space was inserted.
        val remap=IntArray(previous.length+1)
        var j=0
        for(i in previous.indices){
            if(!space(previous[i]))while(j<s.length && space(s[j]))j++
            remap[i]=j
            if(j<s.length && (!space(previous[i]) || space(s[j])))j++
        }
        remap[previous.length]=s.length
        val simple=turn==0 && !rotated && gaps<3 && rasters.size<=64 && s.length in 18..80000 &&
            s.count{it.isLetterOrDigit()}>10 && s.count{it=='\uFFFD'||it in '\ue000'..'\uf8ff'}<=s.length/50
        return TextPage(s,words,simple,lines=lines,oldOffsets=remap,rasters=rasters,
            typography=if(simple)type.finish(s,lines,pw) else null)
    }
}
