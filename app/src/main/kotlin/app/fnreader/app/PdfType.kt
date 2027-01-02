package app.fnreader.app

import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.text.TextPosition
import java.util.IdentityHashMap
import kotlin.math.*

enum class Face { BODY, SERIF, SANS, MONO }
enum class Placement { BODY, CENTRE, RIGHT }
data class PrintRun(val start:Int, val end:Int, val style:Int, val scale:Float, val face:Face)
data class PrintBlock(val start:Int, val end:Int, val placement:Placement, val indent:Float, val gap:Float)
data class PdfType(val runs:List<PrintRun>, val blocks:List<PrintBlock>, val titlePage:Boolean)

// Offsets always refer to the normalized, searchable string. PDF font names
// are hints only. Never load a font program from an untrusted book as a UI font.
internal class TypeCollector {
    private data class Font(val style:Int,val face:Face)
    private data class Run(val start:Int,var end:Int,val style:Int,val size:Int,val face:Face)
    private val names=IdentityHashMap<PDFont,Font>()
    private val runs=ArrayList<Run>()
    private fun describe(font:PDFont):Font {
        val d=runCatching{font.fontDescriptor}.getOrNull()
        val name=(font.name.orEmpty().substringAfter('+')+" "+d?.fontName.orEmpty().substringAfter('+')).lowercase()
        val bold=d?.isForceBold==true || (d?.fontWeight?:0f)>=600f ||
            listOf("bold","black","demi","heavy","extrabold","semibold","-bd").any{name.contains(it)}
        val italic=d?.isItalic==true || abs(d?.italicAngle?:0f)>2f ||
            listOf("italic","oblique","slant","-it","boldit").any{name.contains(it)}
        val face=when{
            d?.isFixedPitch==true || "mono" in name || "courier" in name ->Face.MONO
            listOf("sans","arial","helvetica","calibri","verdana","gothic").any{name.contains(it)}->Face.SANS
            d?.isSerif==true || listOf("serif","times","georgia","garamond","baskerville","palatino").any{name.contains(it)}->Face.SERIF
            else->Face.BODY
        }
        return Font((if(bold)1 else 0) or (if(italic)2 else 0),face)
    }
    fun record(at:Int,p:TextPosition,count:Int=1){
        val f=names.getOrPut(p.font){describe(p.font)}
        val m=p.textMatrix
        val em=m.scalingFactorY.takeIf{it.isFinite() && it>0f}?:max(1f,p.heightDir*1.5f)
        val size=(em*4).roundToInt().coerceIn(1,8000)
        // Some generators shear the text matrix instead of naming an italic font.
        val style=if(abs(m.getValue(1,0)/em) in 0.12f..0.45f)f.style or 2 else f.style
        val r=runs.lastOrNull()
        if(r!=null && r.style==style && r.size==size && r.face==f.face && at-r.end<=1)r.end=at+count
        else runs.add(Run(at,at+count,style,size,f.face))
    }
    fun finish(s:String,lines:List<PdfLine>,width:Float):PdfType? {
        if(lines.isEmpty() || runs.isEmpty() || runs.size>6000 || lines.size>450)return null
        // Weight by printed characters. A very large title shouldn't define the
        // body size just because it uses several distinct font resources.
        val sizes=HashMap<Int,Int>()
        val faces=HashMap<Face,Int>()
        for(r in runs){
            sizes[r.size]=(sizes[r.size]?:0)+r.end-r.start
            faces[r.face]=(faces[r.face]?:0)+r.end-r.start
        }
        val normal=sizes.maxByOrNull{it.value}!!.key
        val family=faces.maxByOrNull{it.value}!!.key
        val styled=ArrayList<PrintRun>()
        for(r in runs){
            val ratio=r.size.toFloat()/normal
            val scale=when{
                ratio<.94f->max(.80f,ratio)
                ratio>1.06f->min(1.55f,1f+(ratio-1f)*.78f)
                else->1f
            }
            val face=if(r.face==family)Face.BODY else r.face
            if(scale!=1f || r.style!=0 || face!=Face.BODY)
                styled.add(PrintRun(r.start,r.end,r.style,scale,face))
        }
        val left=lines.minOf{it.rect.left}
        val right=lines.maxOf{it.rect.right}
        val axis=if(right-left>.52f)(right+left)/2 else .5f
        val em=(normal/4f)/width
        val centreOnly=lines.size<=14 && s.length<=440 && lines.all{
            abs(it.rect.centerX()-.5f)<.033f && it.rect.width()<.78f
        } && lines.any{it.rect.width()<.48f}
        val blocks=ArrayList<PrintBlock>()
        var ri=0
        for((i,line)in lines.withIndex()){
            val box=line.rect
            val prev=lines.getOrNull(i-1)?.rect
            val next=lines.getOrNull(i+1)?.rect
            val stop=(lines.getOrNull(i+1)?.at?:s.length)
            val end=if(stop>line.at && s[stop-1].isWhitespace())stop-1 else stop
            if(end<=line.at)continue
            while(ri<runs.size && runs[ri].end<=line.at)ri++
            var k=ri
            var enlarged=false
            var strong=0
            while(k<runs.size && runs[k].start<end){
                val r=runs[k++]
                if(r.size>normal*1.12f)enlarged=true
                if(r.style and 1!=0)strong+=min(r.end,end)-max(line.at,r.start)
            }
            val gap=if(prev==null)0f else (box.top-prev.bottom)/max(.001f,min(prev.height(),box.height()))
            val separate=gap>.7f || (next!=null && next.top-box.bottom>box.height()*.7f)
            val centred=abs(box.centerX()-axis)<.026f && box.left>left+.042f && box.right<right-.042f
            val special=enlarged || strong>(end-line.at)*.55f || separate
            val align=when{
                centreOnly || (centred && (special || box.width()<(right-left)*.73f))->Placement.CENTRE
                box.left>left+max(.15f,(right-left)*.37f) && abs(box.right-right)<.021f &&
                    (special || (next==null && gap>.4f))->Placement.RIGHT
                else->Placement.BODY
            }
            val starts=i==0 || s[line.at-1]=='\n'
            val last=blocks.lastOrNull()
            val newBlock=starts || last?.placement!=align || (align!=Placement.BODY && (separate && gap>.62f || enlarged && gap>.4f))
            if(!newBlock && last!=null){
                blocks[blocks.lastIndex]=last.copy(end=end)
                continue
            }
            val dx=(box.left-left)/max(.0001f,em)
            val indent=if(align==Placement.BODY && dx in .54f..2.6f && right-left>.42f)dx.coerceIn(.8f,1.4f) else 0f
            val space=when{
                i==0 ->0f
                centreOnly -> if(gap>1f).96f else .34f
                last?.placement==Placement.CENTRE && align==Placement.BODY ->.98f
                gap>1f ->.65f
                align!=Placement.BODY ->.24f
                indent==0f && gap>.35f ->.23f
                else->0f
            }
            blocks.add(PrintBlock(line.at,end,align,indent,space))
        }
        return PdfType(styled,blocks,centreOnly)
    }
}
