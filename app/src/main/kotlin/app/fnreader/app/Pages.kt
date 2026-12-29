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
        if(textMode && (entry.epub||t.simple))return flow(sp,loc,t)
        return fixed(sp,loc,t,textMode)
    }
    private fun flow(sp:Spec,loc:Spot,body:TextPage):Sheet{
        val st=sp.style;val d=sp.d;val p=loc.page
        val margin=min((st.margin*d).roundToInt(),sp.w/4)
        val header=(src as? PdfSource)?.header(p,body)
        // PDF drawings are added to the screen text only. Saved offsets stay in body.text.
        val shown=FigureText(body.text,(src as? PdfSource)?.figures(p,body,header!=null).orEmpty())
        val columns=if(st.spread && sp.w>sp.h && sp.w>=620*d && sp.w>=st.size*d*29 && body.images.isEmpty() && shown.figures.isEmpty())2 else 1
        val gap=max(margin,(28*d).toInt())
        val w=(sp.w-2*margin-(columns-1)*gap)/columns
        val top=(if(st.footer && sp.h>sp.w)57*d else 17*d).toInt()
        val h=max(48,(sp.h-top-(if(st.footer)49 else 12)*d).toInt())
        val ratio=if(header!=null || shown.figures.isNotEmpty())(src as PdfSource).bounds(p,false,0).first else 1f
        val scale=if(header==null)0f else min(w*.9f/header.width(),
            min(84*d,h*.23f)/(header.height()*ratio))
        val opening=if(header==null)null else artwork(p,Box(header.left,header.top,header.right,header.bottom),
            scale*header.width(),scale*header.height()*ratio,st)
        val reserve=if(opening!=null)opening.height+(12*d).toInt() else 0
        val key=p to sp
        val layout=if(key==layoutKey)lastLayout!! else {
            val paint=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            paint.typeface=if(st.serif)serif else sans; paint.textSize=st.size*d
            paint.color=inks[st.theme]
            val content=SpannableString(shown.text)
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
            shown.figures.forEachIndexed{n,figure->
                val at=shown.slots[n]
                val image=figureArt(p,figure.box,ratio,body.column,w,h,st)
                val dr=BitmapDrawable(context.resources,image)
                dr.setBounds(0,0,image.width,image.height)
                content.setSpan(ImageSpan(dr,ImageSpan.ALIGN_BASELINE),at,at+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                content.setSpan(AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER),at,at+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            StaticLayout.Builder.obtain(content,0,content.length,paint,w).setIncludePad(false)
                .setLineSpacing(0f,st.spacing/127f)
                .setJustificationMode(if(st.justify)Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build().also{layoutKey=key;lastLayout=it}
        }
        val offset=when {
            loc.offset<0 -> body.text.length
            loc.offset==0 && loc.y>0 && body.words.isNotEmpty()->body.words.firstOrNull{it.rect.bottom>loc.y+.001f}?.start?:0
            else->loc.offset.coerceIn(0,body.text.length)
        }
        val starts=ArrayList<Int>()
        var first=0
        while(first<layout.lineCount){
            starts.add(first)
            val limit=layout.getLineTop(first)+h-(if(first==0)reserve else 0)
            var end=layout.getLineForVertical(limit-1)
            if(layout.getLineBottom(end)<=limit)end++
            first=max(first+1,end)
        }
        val i=starts.indexOfLast{shown.toSource(layout.getLineStart(it))<=offset}.coerceAtLeast(0)/columns*columns
        val l0=starts[i];val l1=starts.getOrNull(i+columns)?:layout.lineCount
        fun lineSpot(line:Int):Spot{
            val start=layout.getLineStart(line)
            val a=shown.toSource(start)
            val figure=shown.slots.indexOf(start)
            if(figure>=0)return Spot(p,a,shown.figures[figure].box.top)
            return Spot(p,a,if(line==0)0f else body.words.firstOrNull{it.end>a}?.rect?.top?:0f)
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
        if(opening!=null && i==0)c.drawBitmap(opening,margin+(w-opening.width)/2f,top.toFloat(),null)
        val boxes=ArrayList<Word>()
        for(column in 0 until columns){
            val firstLine=starts.getOrNull(i+column)?:break
            val lastLine=starts.getOrNull(i+column+1)?:layout.lineCount
            val leftEdge=margin+column*(w+gap)
            val startY=top+if(firstLine==0)reserve else 0
            val shift=startY-layout.getLineTop(firstLine)
            c.save()
            c.clipRect(leftEdge-2,startY-2,leftEdge+w+2,min(top+h,layout.getLineTop(lastLine)+shift))
            c.translate(leftEdge.toFloat(),shift.toFloat());layout.draw(c);c.restore()
            for(line in firstLine until lastLine) {
                val from=layout.getLineStart(line);val to=layout.getLineEnd(line)
                for(m in token.findAll(shown.text.substring(from,to))){
                    val first=from+m.range.first;val past=from+m.range.last+1
                    if(shown.text[first]=='\uFFFC')continue
                    val left=layout.getPrimaryHorizontal(first)
                    val right=if(past==to)layout.getLineRight(line) else layout.getPrimaryHorizontal(past)
                    val y=layout.getLineBaseline(line)+shift
                    val a=shown.toSource(first)
                    boxes.add(Word(a,a+past-first,RectF(leftEdge+min(left,right),y+layout.paint.ascent(),leftEdge+max(left,right),y+layout.paint.descent())))
                }
            }
        }
        footer(c,sp,p)
        return Sheet(b,lineSpot(l0),before,after,body,boxes,BOOK,end=if(l1<layout.lineCount)shown.toSource(layout.getLineStart(l1))else body.text.length)
    }
    /** A drawing at its size relative to the text column, never taller than most of a screen. */
    private fun figureArt(p:Int,box:Box,ratio:Float,column:Float,w:Int,h:Int,st:Style):Bitmap{
        val wide=box.right-box.left;val tall=(box.bottom-box.top)*ratio
        var width=min(w.toFloat(),w*wide/column*1.2f)
        var height=width*tall/wide
        // Line spacing also stretches the image line, so allow for it.
        val most=max(h*.2f,h*.6f/max(1f,st.spacing/127f)-36*density)
        if(height>most){width*=most/height;height=most}
        val art=artwork(p,box,width,height,st)
        val air=(10*density).toInt()
        val spaced=Bitmap.createBitmap(art.width,art.height+2*air,Bitmap.Config.ARGB_8888)
        Canvas(spaced).drawBitmap(art,0f,air.toFloat(),null)
        art.recycle()
        return spaced
    }
    /** Paper and White keep the ink on the page. Night puts it on parchment; thin dividers turn gilt. */
    private fun artwork(p:Int,box:Box,width:Float,height:Float,st:Style):Bitmap{
        val w=max(1,width.roundToInt());val h=max(1,height.roundToInt())
        val ink=(src as PdfSource).picture(p,box,w,h)
        if(st.theme==WHITE)return ink
        if(st.theme==PAPER){
            Canvas(ink).drawRect(0f,0f,w.toFloat(),h.toFloat(),Paint().apply{color=papers[PAPER];xfermode=PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)})
            return ink
        }
        if(box.bottom-box.top<.03f){
            val gilt=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val tint=ColorMatrix(floatArrayOf(0f,0f,0f,0f,223f, 0f,0f,0f,0f,189f, 0f,0f,0f,0f,122f, -1.2f,-1.2f,-1.2f,0f,918f))
            Canvas(gilt).drawBitmap(ink,0f,0f,Paint().apply{colorFilter=ColorMatrixColorFilter(tint)})
            ink.recycle()
            return gilt
        }
        val edge=(8*density).roundToInt()
        val panel=Bitmap.createBitmap(w+2*edge,h+2*edge,Bitmap.Config.ARGB_8888)
        val c=Canvas(panel)
        val shape=RectF(0f,0f,panel.width.toFloat(),panel.height.toFloat())
        val round=10*density
        c.drawRoundRect(shape,round,round,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=papers[PAPER]})
        c.drawBitmap(ink,edge.toFloat(),edge.toFloat(),Paint().apply{xfermode=PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)})
        shape.inset(3*density,3*density)
        c.drawRoundRect(shape,round*.7f,round*.7f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=foil;style=Paint.Style.STROKE;strokeWidth=.8f*density})
        ink.recycle()
        return panel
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
    private fun shadePdf(b:Bitmap,area:RectF,clip:Rect,sp:Spec,p:Int){
        val c=Canvas(b);c.drawRect(clip,Paint().apply{color=Color.WHITE})
        (src as PdfSource).paint(p,area,b,clip)
        when(sp.style.theme){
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
