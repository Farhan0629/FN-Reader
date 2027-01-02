package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.text.*
import android.text.style.*
import kotlin.math.*

/** All access is serial on the document thread. Each leaf belongs to exactly one source page. */
class Pages(private val context:Context, val src:Source,val entry:Entry) {
    private val serif=Typeface.createFromAsset(context.assets,"fonts/lora.ttf")
    private val sans=Typeface.createFromAsset(context.assets,"fonts/dm-sans.ttf")
    // PDF emphasis is measured as well as drawn, so glyphs rewrap consistently
    // even when the selected reading face only ships a regular cut.
    private inner class PrintStyle(private val run:PrintRun):MetricAffectingSpan(){
        override fun updateDrawState(p:TextPaint)=applyTo(p)
        override fun updateMeasureState(p:TextPaint)=applyTo(p)
        private fun applyTo(p:TextPaint){
            when(run.face){
                Face.MONO->p.typeface=Typeface.MONOSPACE
                Face.SERIF->p.typeface=serif
                Face.SANS->p.typeface=sans
                else->Unit
            }
            if(run.style and Typeface.BOLD!=0)p.isFakeBoldText=true
            if(run.style and Typeface.ITALIC!=0)p.textSkewX=-.24f
            p.textSize*=run.scale
        }
    }
    private val density=context.resources.displayMetrics.density
    private val textPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=sans;textAlign=Paint.Align.CENTER}
    private val token=Regex("\\S+")
    private var layoutKey:Pair<Int,Spec>?=null
    private var lastLayout:StaticLayout?=null
    private fun footer(c:Canvas,sp:Spec,p:Int) {
        if(!sp.style.footer)return
        textPaint.color=if(sp.style.theme==NIGHT)0xffb6c0b9.toInt() else 0xff786b55.toInt()
        textPaint.textSize=12.5f*sp.d
        val counter=entry.label(p)
        val mid=sp.w*.5f
        val d=sp.d
        val baseline=sp.h-17*d
        c.drawText(counter,mid,baseline,textPaint)
        val inset=textPaint.measureText(counter)*.5f+12*d
        val y=baseline+(textPaint.ascent()+textPaint.descent())*.5f
        if(inset+36*d<mid){
            textPaint.color=if(sp.style.theme==NIGHT)leafGold else bronze
            textPaint.alpha=146;textPaint.strokeWidth=.66f*d
            for(dir in intArrayOf(-1,1)){
                val x=mid+dir*inset
                c.drawLine(x,y,x+dir*27*d,y,textPaint)
                c.save();c.rotate(45f,x,y)
                c.drawRect(x-1.5f*d,y-1.5f*d,x+1.5f*d,y+1.5f*d,textPaint)
                c.restore()
            }
        }
    }
    private fun background(b:Bitmap,sp:Spec):Canvas {
        val c=Canvas(b);val bg=papers[sp.style.theme];c.drawColor(bg)
        if(sp.style.theme==PAPER){
            val edge=Paint()
            edge.shader=LinearGradient(0f,0f,11*sp.d,0f,0x248e6731,0x008e6731,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,11*sp.d,sp.h.toFloat(),edge)
        }
        return c
    }
    private fun letter(p:Int,delta:Int)=if(p+delta in 0 until src.total)
        Spot(p+delta,if(delta<0) -1 else 0,if(delta<0) -1f else 0f) else null
    fun render(sp:Spec,loc:Spot,withText:Boolean=false):Sheet {
        val p=loc.page
        val textMode=entry.epub || sp.style.mode==BOOK
        val t=if(textMode || withText || loc.offset>0)src.text(p) else TextPage("")
        val spot=t.resolve(loc)
        if(textMode && entry.epub)return flow(sp,spot,t,PdfArt())
        if(textMode && t.simple && src is PdfSource){
            val art=src.artwork(p,t)
            if(!art.unsafe)try {
                return flow(sp,spot,t,art)
            }catch(_:Exception){ /* Preserve the source page if reflow fails. */ }
        }
        return fixed(sp,spot,t,textMode)
    }
    private fun flow(sp:Spec,loc:Spot,body:TextPage,art:PdfArt):Sheet{
        val st=sp.style;val d=sp.d;val p=loc.page
        val margin=min((st.margin*d).roundToInt(),sp.w/4)
        val type=body.typography
        val columns=if(type?.titlePage!=true && st.spread && sp.w>sp.h && sp.w>=620*d && sp.w>=st.size*d*29 && body.images.isEmpty() && art.items.isEmpty())2 else 1
        val gap=max(margin,(28*d).toInt())
        val w=(sp.w-2*margin-(columns-1)*gap)/columns
        val top=(if(st.footer && sp.h>sp.w)57*d else 17*d).toInt()
        val h=max(48,(sp.h-top-(if(st.footer)49 else 12)*d).toInt())
        val key=p to sp
        val layout=if(key==layoutKey)lastLayout!! else {
            val paint=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            paint.typeface=if(st.serif)serif else sans; paint.textSize=st.size*d
            paint.color=inks[st.theme]
            // Break the paragraph at the source gap without adding characters
            // to the offsets used by navigation, selection, search or annotations.
            val display=if(art.items.isEmpty() && type==null)body.text else StringBuilder(body.text).apply{
                type?.blocks?.forEach{block->
                    if(block.start in 1 until length && this[block.start-1].isWhitespace())this[block.start-1]='\n'
                }
                for(fig in art.items)if(fig.at in 1 until length && this[fig.at-1].isWhitespace())
                    this[fig.at-1]='\n'
            }.toString()
            val content=SpannableString(display)
            if(type!=null){
                val flags=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                for(run in type.runs)content.setSpan(PrintStyle(run),run.start,run.end,flags)
                for(block in type.blocks){
                    val span=when(block.placement){
                        Placement.CENTRE -> AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER)
                        Placement.RIGHT -> AlignmentSpan.Standard(Layout.Alignment.ALIGN_OPPOSITE)
                        Placement.BODY -> if(block.indent>0f)
                            LeadingMarginSpan.Standard(min(w/8,(paint.textSize*block.indent).roundToInt()),0)
                            else null
                    }
                    if(span!=null)content.setSpan(span,block.start,block.end,flags)
                }
            }
            for(range in body.headings){
                val end=min(content.length,range.last+1)
                if(range.first>=end)continue
                content.setSpan(RelativeSizeSpan(1.28f),range.first,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                content.setSpan(StyleSpan(Typeface.BOLD),range.first,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            for((range,style) in body.emphasis){
                val end=min(content.length,range.last+1)
                if(range.first<end)content.setSpan(StyleSpan(style),range.first,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            var budget=2300000
            body.images.forEach{(at,file)->
                if(at<content.length && budget>0)src.image(file,w,h)?.let {image->
                    budget-=image.width*image.height
                    val f=min(w.toFloat()/image.width,(h-10*d)/image.height)
                    val dr=BitmapDrawable(context.resources,image)
                    dr.setBounds(0,0,max(1,(image.width*f).toInt()),max(1,(image.height*f).toInt()))
                    content.setSpan(ImageSpan(dr,ImageSpan.ALIGN_BASELINE),at,at+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            StaticLayout.Builder.obtain(content,0,content.length,paint,w).setIncludePad(false)
                .setLineSpacing(0f,st.spacing/127f)
                .setJustificationMode(if(st.justify && type?.titlePage!=true)Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build().also{layoutKey=key;lastLayout=it}
        }
        val offset=when {
            loc.offset<0 -> body.text.length
            loc.offset==0 && loc.y>0 && body.words.isNotEmpty()->body.words.firstOrNull{it.rect.bottom>loc.y+.001f}?.start?:0
            else->loc.offset.coerceIn(0,body.text.length)
        }
        data class Inline(val area:RectF,val height:Int,val pad:Int,val width:Int)
        val beforeLine=HashMap<Int,Inline>()
        val afterLine=HashMap<Int,Inline>()
        val reserves=IntArray(layout.lineCount)
        for(figure in art.items){
            val trailing=figure.at>=body.text.length
            val line=if(trailing)layout.lineCount-1 else layout.getLineForOffset(figure.at)
            val room=h-(layout.getLineBottom(line)-layout.getLineTop(line))-reserves[line]
            val pad=min((8*d).roundToInt(),room/9)
            val rect=figure.rect
            val aspect=art.ratio*rect.height()/rect.width()
            // Keep ornaments small, give illustrations room to show detail, and
            // keep at least one line with each image, even on a short screen.
            val maxH=min(room-2*pad,when {
                figure.at==0 && rect.height()<.19f -> min((100*d).toInt(),(h*.28f).toInt())
                else -> (h*.66f).toInt()
            })
            if(maxH<5 || !aspect.isFinite() || aspect<=0f)return fixed(sp,loc,body,true)
            val maxW=min(w*.98f,max(w*.23f,w*rect.width()*1.75f))
            val target=min(maxW,maxH/aspect)
            val block=Inline(rect,(target*aspect).roundToInt().coerceIn(1,maxH),pad,max(1,target.roundToInt()))
            val dest=if(trailing)afterLine else beforeLine
            if(dest.put(line,block)!=null)return fixed(sp,loc,body,true)
            reserves[line]+=block.height+pad*2
        }
        // Keep spacing outside the source text, and suppress a gap at the
        // top of a new leaf. Never give a blank line its own reading position.
        val gaps=IntArray(layout.lineCount)
        if(type!=null)for(block in type.blocks){
            val at=layout.getLineForOffset(block.start)
            if(at !in beforeLine && layout.getLineStart(at)==block.start)
                gaps[at]=min(h/8,(block.gap*st.size*d).roundToInt())
        }
        val starts=ArrayList<Int>()
        var first=0
        while(first<layout.lineCount){
            starts.add(first)
            var end=first
            var used=0
            while(end<layout.lineCount){
                val cost=layout.getLineBottom(end)-layout.getLineTop(end)+reserves[end]+(if(end==first)0 else gaps[end])
                if(used+cost>h && end>first)break
                used+=cost;end++
            }
            first=end
        }
        val i=starts.indexOfLast{layout.getLineStart(it)<=offset}.coerceAtLeast(0)/columns*columns
        val l0=starts[i];val l1=starts.getOrNull(i+columns)?:layout.lineCount
        fun lineSpot(line:Int):Spot{
            val a=layout.getLineStart(line)
            return Spot(p,a,if(a==0)0f else body.words.firstOrNull{it.end>a}?.rect?.top?:0f)
        }
        val before=if(i>0)lineSpot(starts[i-columns])else letter(p,-1)
        val after=if(i+columns<starts.size)lineSpot(l1)else letter(p,1)
        val b=Bitmap.createBitmap(sp.w,sp.h,Bitmap.Config.ARGB_8888)
        val c=background(b,sp)
        if(st.footer && sp.h>sp.w){
            textPaint.color=if(st.theme==NIGHT)0xffb5bcae.toInt() else 0xff746443.toInt()
            textPaint.textSize=10.5f*d;textPaint.letterSpacing=.09f
            val label=entry.title.uppercase()
            val space=max(1f,sp.w-52*d)
            val title=if(textPaint.measureText(label)<=space)label else {
                val n=textPaint.breakText(label,true,max(0f,space-textPaint.measureText("…")),null)
                label.take(n).trimEnd()+"…"
            }
            c.drawText(title,sp.w/2f,29*d,textPaint);textPaint.letterSpacing=0f
        }
        fun illustration(block:Inline,y:Int){
            val r=block.area
            val x=(sp.w-block.width)/2
            val t=y+block.pad
            val clip=Rect(x,t,x+block.width,t+block.height)
            val scale=block.width/r.width()
            val vertical=block.height/r.height()
            val left=x-scale*r.left
            val up=t-vertical*r.top
            val area=RectF(left,up,left+scale,up+vertical)
            // Night retains the original ink on a small, warm paper inset.
            if(st.theme==NIGHT){
                val pad=min(block.pad*.68f,margin*.5f)
                c.drawRoundRect(x-pad,t-pad,clip.right+pad,clip.bottom+pad,3*d,3*d,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply{color=papers[PAPER]})
            }
            shadePdf(b,area,clip,sp,p,if(st.theme==NIGHT)PAPER else st.theme)
        }
        val boxes=ArrayList<Word>()
        for(column in 0 until columns){
            val firstLine=starts.getOrNull(i+column)?:break
            val lastLine=starts.getOrNull(i+column+1)?:layout.lineCount
            val leftEdge=margin+column*(w+gap)
            val centre=if(type?.titlePage==true && starts.size==1 && art.items.isEmpty())
                max(0,((h-layout.height-gaps.sum())*.42f).toInt()) else 0
            var shift=top+centre-layout.getLineTop(firstLine)
            var nextCut=firstLine
            for(line in firstLine until lastLine) {
                // Paint each contiguous range in one draw. Clip at line edges
                // so adjacent text cannot leak under a picture or onto a footer.
                if(line!=firstLine)shift+=gaps[line]
                beforeLine[line]?.let{
                    illustration(it,layout.getLineTop(line)+shift)
                    shift+=it.height+2*it.pad
                }
                if(line==nextCut){
                    nextCut=line+1
                    while(nextCut<lastLine && gaps[nextCut]==0 && nextCut !in beforeLine)nextCut++
                    val until=nextCut
                    val startY=layout.getLineTop(line)+shift
                    c.save()
                    c.clipRect(leftEdge-2,startY,leftEdge+w+2,min(top+h,layout.getLineTop(until)+shift))
                    c.translate(leftEdge.toFloat(),shift.toFloat());layout.draw(c);c.restore()
                }
                afterLine[line]?.let{illustration(it,layout.getLineBottom(line)+shift)}
                val from=layout.getLineStart(line);val to=layout.getLineEnd(line)
                for(m in token.findAll(body.text.substring(from,to))){
                    val a=from+m.range.first;val e=from+m.range.last+1
                    if(body.text[a]=='\uFFFC')continue
                    val left=layout.getPrimaryHorizontal(a)
                    val right=if(e==to)layout.getLineRight(line) else layout.getPrimaryHorizontal(e)
                    val y=layout.getLineBaseline(line)+shift
                    val t=if(type==null)y+layout.paint.ascent() else (shift+layout.getLineTop(line)).toFloat()
                    val bottom=if(type==null)y+layout.paint.descent() else min((shift+layout.getLineBottom(line)).toFloat(),y+layout.paint.descent()*1.3f)
                    boxes.add(Word(a,e,RectF(leftEdge+min(left,right),t,leftEdge+max(left,right),bottom)))
                }
            }
        }
        footer(c,sp,p)
        return Sheet(b,lineSpot(l0),before,after,body,boxes,BOOK,end=if(l1<layout.lineCount)layout.getLineStart(l1)else body.text.length)
    }
    fun attachText(sheet:Sheet):Sheet {
        if(sheet.area==null || sheet.boxes.isNotEmpty())return sheet
        val t=src.text(sheet.pos.page)
        return sheet.copy(body=t,boxes=mapBoxes(t,sheet.area))
    }
    private fun mapBoxes(t:TextPage,a:RectF)=t.words.map {w->
        val r=w.rect
        Word(w.start,w.end,RectF(a.left+r.left*a.width(),a.top+r.top*a.height(),a.left+r.right*a.width(),a.top+r.bottom*a.height()))
    }
    private fun fixed(sp:Spec,loc:Spot,body:TextPage,fallback:Boolean):Sheet {
        val pdf=src as PdfSource;val st=sp.style;val p=loc.page;val d=sp.d
        val fit=st.mode!=ORIGINAL
        val (ratio,box)=pdf.bounds(p,fit,st.crop)
        val inset=(if(fit)9 else 3)*d
        val w=sp.w-inset*2
        val h=sp.h-inset*2-(if(st.footer)37*d else 0f)
        val wide=sp.w>sp.h
        val setting=if(wide)st.wideFit else st.tallFit
        val minimum=min(w,h*box.width()/(ratio*box.height()))
        val target=when{
            !fit || setting<0 -> minimum
            setting>0 -> w*setting/100f
            wide -> h*1.22f
            else -> w
        }.coerceIn(minimum,w)
        val fullW=target/box.width()
        val fullH=ratio*fullW
        val step=max(.0001f,h/fullH*.93f)
        val last=max(box.top,box.bottom-h/fullH)
        val segments=ArrayList<Float>().apply{add(box.top)}
        while(segments.last()<last-.0001f && segments.size<1500)segments.add(min(last,segments.last()+step))
        val want=if(loc.offset>0 && loc.y==0f)body.words.firstOrNull{it.end>loc.offset}?.rect?.top?:0f else loc.y
        val idx=if(loc.y<0)segments.lastIndex else segments.indexOfLast{it<=want+.00001f}.coerceAtLeast(0)
        val y=segments[idx]
        val x0=inset+(w-fullW*box.width())/2-fullW*box.left
        val y0=inset+max(0f,(h-fullH*box.height())/2)-fullH*y
        val area=RectF(x0,y0,x0+fullW,y0+fullH)
        val b=Bitmap.createBitmap(sp.w,sp.h,Bitmap.Config.ARGB_8888)
        val c=background(b,sp)
        val clip=Rect(inset.toInt(),inset.toInt(),(inset+w).roundToInt(),(inset+h).roundToInt())
        val window=RectF(x0+fullW*box.left,y0+fullH*box.top,x0+fullW*box.right,y0+fullH*box.bottom)
        val r=Rect();window.roundOut(r);clip.intersect(r)
        shadePdf(b,area,clip,sp,p)
        footer(c,sp,p)
        fun spot(n:Int)=Spot(p,0,if(n==0)0f else segments[n])
        return Sheet(b,spot(idx),if(idx>0)spot(idx-1)else letter(p,-1),
            if(idx<segments.lastIndex)spot(idx+1)else letter(p,1),body,mapBoxes(body,area),
            if(fit)FIT else ORIGINAL,area,fallback,fitWidth=target/w,minWidth=minimum/w)
    }
    fun zoomed(sheet:Sheet,sp:Spec,m:Matrix):Bitmap {
        val b=Bitmap.createBitmap(sp.w,sp.h,Bitmap.Config.ARGB_8888);background(b,sp)
        val a=RectF(sheet.area!!);m.mapRect(a)
        val r=Rect();a.roundOut(r)
        if(r.intersect(0,0,b.width,b.height))shadePdf(b,a,r,sp,sheet.pos.page)
        return b
    }
    private fun shadePdf(b:Bitmap,area:RectF,clip:Rect,sp:Spec,p:Int,theme:Int=sp.style.theme){
        val c=Canvas(b);c.drawRect(clip,Paint().apply{color=Color.WHITE})
        (src as PdfSource).paint(p,area,b,clip)
        when(theme){
            PAPER->c.drawRect(clip,Paint().apply{color=papers[PAPER];xfermode=PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)})
            NIGHT->{
                val original=Bitmap.createBitmap(b,clip.left,clip.top,clip.width(),clip.height())
                val mat=ColorMatrix(floatArrayOf(-.77f,0f,0f,0f,230f,0f,-.74f,0f,0f,224f,0f,0f,-.69f,0f,207f,0f,0f,0f,1f,0f))
                c.drawBitmap(original,clip.left.toFloat(),clip.top.toFloat(),Paint().apply{colorFilter=ColorMatrixColorFilter(mat)})
                if(original!==b)original.recycle()
            }
        }
    }
}
