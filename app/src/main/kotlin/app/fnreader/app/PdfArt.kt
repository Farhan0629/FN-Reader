package app.fnreader.app

import android.graphics.*
import android.graphics.pdf.PdfRenderer
import kotlin.math.*

data class Figure(val at:Int,val rect:RectF)
data class PdfArt(val items:List<Figure> = emptyList(),val ratio:Float=1f,val unsafe:Boolean=false)

// Find non-text ink between physical lines, including raster images, vector
// paths and hairline rules. Use a small preview, then render only visible
// crops from the original PDF at display resolution. Coordinates are fractions.
internal fun detectArt(pg:PdfRenderer.Page,lines:List<PdfLine>,rasters:List<RectF>):PdfArt {
    val ratio=pg.height.toFloat()/pg.width
    if(lines.isEmpty() || ratio !in .25f..4f || lines.size>450)return PdfArt(unsafe=true)
    // If there's no clean horizontal cut above and below an embedded image,
    // keep the page intact. Never detach a caption or crop through prose.
    val inserts=HashMap<Int,RectF>()
    for(raster in rasters){
        val index=lines.indexOfFirst{it.rect.centerY()>raster.centerY()}.let{if(it<0)lines.size else it}
        val above=lines.getOrNull(index-1)?.rect?.bottom?:0f
        val below=lines.getOrNull(index)?.rect?.top?:1f
        if(above>raster.top+.002f || below<raster.bottom-.002f)return PdfArt(unsafe=true)
        inserts.getOrPut(index){RectF()}.union(raster)
    }
    val w=480
    val h=(w*ratio).roundToInt().coerceIn(240,960)
    val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    val pixels=IntArray(w*h)
    try {
        b.eraseColor(Color.WHITE)
        val m=Matrix().apply{setScale(w.toFloat()/pg.width,h.toFloat()/pg.height)}
        pg.render(b,null,m,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        b.getPixels(pixels,0,w,0,0,w,h)
    }finally{b.recycle()}
    val result=ArrayList<Figure>()
    val background=IntArray(256)
    fun value(c:Int)=minOf((c shr 16) and 255,(c shr 8) and 255,c and 255)
    for(y in 0 until h step 3)for(x in intArrayOf(3,w-4))background[value(pixels[y*w+x])]++
    val bg=background.indices.maxByOrNull{background[it]}?:255
    if(bg<155)return PdfArt(unsafe=true)
    val threshold=min(238,bg-17)
    var bottom=0
    var previousTop=-1f
    var lineHeight=0
    var stray=0
    for(index in 0..lines.size){
        val next=lines.getOrNull(index)
        val rect=next?.rect
        val top=if(rect==null)h else floor(rect.top*h).toInt().coerceIn(0,h)
        if(rect!=null && (rect.top<previousTop-.012f || rect.left<-.03f || rect.right>1.04f))return PdfArt(unsafe=true)
        val current=if(rect!=null)ceil(rect.height()*h).toInt().coerceIn(2,h) else lineHeight
        val from=if(index==0)2 else bottom+max(1,lineHeight/9)
        val until=if(rect==null)h-2 else top-max(1,current/7)
        // Use known bounds for image-only gaps even if the picture is faint.
        // For mixed raster and vector art, the preview also includes the paths.
        val known=inserts[index]
        if(known!=null || until-from>=max(3,min(current,lineHeight)/3)){
            var l=w;var r=-1;var t=until;var end=from;var ink=0
            for(y in from until until)for(x in 2 until w-2){
                if(value(pixels[y*w+x])<threshold){
                    l=min(l,x);r=max(r,x);t=min(t,y);end=max(end,y);ink++
                }
            }
            val width=r-l+1;val height=end-t+1
            val rule=width>=w/16 && height in 1..3
            val meaningful=(width>=4 && height>=3 && ink>=8) || (rule && ink>=15)
            if(known!=null){
                val visible=RectF(known)
                if(meaningful && t>from && end<until-1)
                    visible.union(RectF(l/w.toFloat(),t/h.toFloat(),(r+1f)/w,(end+1f)/h))
                val pad=min(.005f,visible.height()*.15f)
                val y0=max(lines.getOrNull(index-1)?.rect?.bottom?:0f,visible.top-pad)
                val y1=min(rect?.top?:1f,visible.bottom+pad)
                if(y1<=y0)return PdfArt(unsafe=true)
                result.add(Figure(next?.at?:Int.MAX_VALUE,
                    RectF(max(0f,visible.left-pad),y0,min(1f,visible.right+pad),y1)))
            }else if(meaningful){
                // Ink flush against the line above/below may be an ascender or
                // descender. Never include a fragment of the neighbouring prose.
                val touches=(index>0 && t==from)||(rect!=null && end==until-1)
                if(!touches || height>max(4,current/2)){
                    if(touches && width>w*.78f && height>current*2)return PdfArt(unsafe=true)
                    val crop=RectF(max(0,l-4)/w.toFloat(),max(from,t-3)/h.toFloat(),
                        min(w,r+5)/w.toFloat(),min(until,end+4)/h.toFloat())
                    result.add(Figure(next?.at?:Int.MAX_VALUE,crop))
                }
            }
        }
        if(rect!=null){
            // Large blocks of ink alongside prose mean wrapped art or an
            // irregular layout. Preserve that page whole instead of losing it.
            val end=ceil(rect.bottom*h).toInt().coerceIn(0,h)
            val startX=(rect.left*w-6).toInt().coerceIn(0,w)
            val endX=(rect.right*w+6).toInt().coerceIn(0,w)
            for(y in top until end){
                for(x in 3 until startX)if(value(pixels[y*w+x])<threshold)stray++
                for(x in endX until w-3)if(value(pixels[y*w+x])<threshold)stray++
            }
            lineHeight=current;previousTop=rect.top;bottom=max(bottom,end)
        }
    }
    return PdfArt(result,ratio,unsafe=result.size>20 || stray>w*h/220)
}
