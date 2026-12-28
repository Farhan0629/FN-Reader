package app.fnreader.app

import kotlin.math.*

data class ShelfSpot(val first:Int=0,val fraction:Float=0f)

/** Pixel geometry for the clear opening in the cabinet. The last row uses
 * the same slots as the first, even when only one book sits on it. */
class ShelfGrid(val width:Int,val viewport:Int,val count:Int,val columns:Int) {
    private val pitch=width.toFloat()/columns
    private val ideal=max(1f,pitch*1.293f)
    private val nearest=max(1,(viewport/ideal).roundToInt())
    // Let a whole number of shelves fit when doing so preserves the cover proportions.
    val rowHeight=if(abs(viewport/ideal-nearest)<.125f*nearest)
        max(1,ceil(viewport.toDouble()/nearest).toInt()) else max(1,ideal.roundToInt())
    val rows=max((count+columns-1)/columns,(viewport+rowHeight-1)/rowHeight)
    val height=max(viewport,((count+columns-1)/columns)*rowHeight)
    val bookHeight=min((rowHeight*.817f).roundToInt(),(pitch*1.125f).roundToInt())
    val bookWidth=min((pitch*.756f).roundToInt(),(bookHeight*.704f).roundToInt())
    fun left(i:Int)=(((i%columns)+.5f)*pitch-bookWidth*.5f).roundToInt()
    fun bottom(i:Int)=(i/columns+1)*rowHeight-(rowHeight*.083f).roundToInt()
    fun range(y:Int):IntRange{
        val start=y.coerceIn(0,max(0,height-viewport))
        return max(0,start/rowHeight-1)..min(rows-1,(start+viewport-1)/rowHeight+1)
    }
    fun items(range:IntRange)=(range.first*columns) until min(count,(range.last+1)*columns)
    fun anchor(y:Int)=ShelfSpot(max(0,y/rowHeight)*columns,(y%rowHeight).toFloat()/rowHeight)
    fun offset(anchor:ShelfSpot)=(anchor.first/columns*rowHeight+(anchor.fraction*rowHeight).roundToInt()).coerceIn(0,max(0,height-viewport))
}
