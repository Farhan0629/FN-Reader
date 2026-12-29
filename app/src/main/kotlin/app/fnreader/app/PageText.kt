package app.fnreader.app

import kotlin.math.*

/* Pure page analysis for PDF Book view. No Android types, so host tests can run it.
 * All coordinates are fractions of the source page. */

data class Box(val left:Float,val top:Float,val right:Float,val bottom:Float)
data class Piece(val text:String,val box:Box,val newLine:Boolean,val newPara:Boolean)
data class TextRow(val start:Int,val box:Box)
data class Joined(val text:String,val spans:List<IntRange>,val rows:List<TextRow>,val column:Float)
/** A drawing that sits before character [at] of the page text, or after all of it. */
data class Figure(val at:Int,val box:Box)

/**
 * Builds the page text from the extractor's pieces.
 *
 * Saved highlights and bookmarks are character offsets into this text, so its length must match
 * version 1.4 exactly: the same places get a separator and every odd whitespace character
 * becomes exactly one space. Only the choice between a space and a line break is new.
 */
fun joinPieces(pieces:List<Piece>):Joined{
    val rowBoxes=ArrayList<Box>()
    val rowOf=IntArray(pieces.size)
    for((i,p) in pieces.withIndex()){
        if(i==0 || p.newLine)rowBoxes.add(p.box)
        else rowBoxes[rowBoxes.lastIndex]=rowBoxes.last().let{
            Box(min(it.left,p.box.left),min(it.top,p.box.top),max(it.right,p.box.right),max(it.bottom,p.box.bottom))
        }
        rowOf[i]=rowBoxes.lastIndex
    }
    // The body margin is where most lines begin. Indented first lines are the minority.
    val bodyLeft=rowBoxes.groupingBy{(it.left*200).roundToInt()}.eachCount().entries
        .sortedWith(compareByDescending<Map.Entry<Int,Int>>{it.value}.thenBy{it.key}).firstOrNull()?.key?.div(200f)?:0f
    val rights=rowBoxes.map{it.right}.sorted()
    val bodyRight=if(rights.isEmpty())1f else rights[((rights.size-1)*.9f).roundToInt()]
    val column=(bodyRight-bodyLeft).coerceIn(.2f,1f)

    fun startsParagraph(prev:Box,row:Box,before:String):Boolean{
        val gap=row.top-prev.bottom>(prev.bottom-prev.top)*.95f
        val inset=row.left-bodyLeft
        // Two indented lines in a row are separate paragraphs only if the first one ended.
        // Otherwise they belong to an indented block, such as a quotation.
        val ended=before.trimEnd().lastOrNull()?.let{it in ".!?…\"”"}==true
        val indent=inset>.02f && inset<.25f && (row.left-prev.left>.012f || prev.right<bodyRight-.03f || ended)
        val short=prev.right<bodyLeft+column*.7f
        return gap||indent||short
    }

    val text=StringBuilder()
    val spans=ArrayList<IntRange>()
    val rows=ArrayList<TextRow>()
    for((i,piece) in pieces.withIndex()){
        if(i>0){
            val prev=pieces[i-1].box
            // This test decides only whether 1.4 added a separator. Do not change it.
            val broke=piece.newPara || (piece.newLine &&
                (piece.box.top-prev.bottom>(prev.bottom-prev.top)*.95f || prev.right<.62f))
            if(broke || !(piece.newLine && text.endsWith('-')))
                text.append(if(piece.newLine && startsParagraph(rowBoxes[rowOf[i]-1],rowBoxes[rowOf[i]],pieces[i-1].text))'\n' else ' ')
        }
        val start=text.length
        for(ch in piece.text.trim())text.append(if(ch.isWhitespace())' ' else ch)
        spans.add(start until text.length)
        if(rows.size==rowOf[i])rows.add(TextRow(start,rowBoxes[rowOf[i]]))
    }
    return Joined(text.toString(),spans,rows,column)
}

/**
 * Finds artwork in the empty bands between, above and below the text lines of a rendered page.
 * A drawing that text wraps around has no empty band and is not found.
 */
fun findFigures(px:IntArray,w:Int,h:Int,rows:List<TextRow>,length:Int,includeTop:Boolean):List<Figure>{
    if(rows.isEmpty() || w<8 || h<8)return emptyList()
    val back=intArrayOf(px[w*2+2],px[w*3-3],px[w*(h-3)+2],px[w*(h-2)-3])
        .toList().groupingBy{it}.eachCount().maxByOrNull{it.value}!!.key
    fun ink(c:Int)=abs((c shr 16 and 255)-(back shr 16 and 255))+
        abs((c shr 8 and 255)-(back shr 8 and 255))+abs((c and 255)-(back and 255))>36
    val pad=.0035f
    val found=ArrayList<Figure>()
    var floor=.025f
    for(i in 0..rows.size){
        val top=floor
        val bottom=if(i<rows.size)rows[i].box.top-pad else .975f
        if(i<rows.size)floor=max(floor,rows[i].box.bottom+pad)
        if((i==0 && !includeTop) || bottom-top<.008f)continue
        var l=w;var r=-1;var t=h;var b=-1
        for(y in ceil(top*h).toInt() until min(h,(bottom*h).toInt()))
            for(x in (w*.03f).toInt() until (w*.97f).toInt())
                if(ink(px[y*w+x])){l=min(l,x);r=max(r,x);t=min(t,y);b=max(b,y)}
        if(r<0 || (b-t+1f)/h<.0055f || (r-l+1f)/w<.015f)continue
        found.add(Figure(if(i<rows.size)rows[i].start else length,
            Box(max(0,l-2)/w.toFloat(),max(0,t-2)/h.toFloat(),min(w,r+3)/w.toFloat(),min(h,b+3)/h.toFloat())))
    }
    // Many scattered marks mean a scan or a patterned page, not illustrations.
    return if(found.size>6)emptyList() else found
}

/** Screen text for a page with drawings, with a mapping back to the saved text offsets. */
class FigureText(source:String,val figures:List<Figure>){
    private class Block(val start:Int,val size:Int,val at:Int)
    private val blocks=ArrayList<Block>()
    val text:String
    /** Display index of each drawing's placeholder character, in the order of [figures]. */
    val slots:List<Int>
    init{
        val out=StringBuilder()
        val places=ArrayList<Int>()
        var from=0
        for(f in figures){
            val at=f.at.coerceIn(from,source.length)
            out.append(source,from,at);from=at
            val start=out.length
            if(out.isNotEmpty() && out.last()!='\n')out.append('\n')
            places.add(out.length);out.append('\uFFFC')
            if(at<source.length)out.append('\n')
            blocks.add(Block(start,out.length-start,at))
        }
        out.append(source,from,source.length)
        text=out.toString();slots=places
    }
    fun toSource(shown:Int):Int{
        var added=0
        for(b in blocks){
            if(shown<b.start)break
            if(shown<b.start+b.size)return b.at
            added+=b.size
        }
        return shown-added
    }
}
