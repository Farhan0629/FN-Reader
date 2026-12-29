import app.fnreader.app.*

fun main(){
    fun piece(text:String,left:Float,top:Float,right:Float,line:Boolean=true)=Piece(text,Box(left,top,right,top+.012f),line,false)
    // Justified text that uses tabs as spaces, two indented paragraphs, then an unindented one after a gap.
    val joined=joinPieces(listOf(
        piece("But\tfor\tthe\t",.15f,.10f,.40f),piece("past\tdays",.41f,.10f,.88f,line=false),
        piece("he had spoken.",.12f,.12f,.88f),
        piece("“Well,” she said.",.15f,.14f,.88f),
        piece("“In school.”",.15f,.16f,.35f),
        piece("A half-",.12f,.18f,.88f),piece("destroyed roof.",.12f,.20f,.45f),
        piece("And now.",.12f,.26f,.88f)))
    check(joined.text=="But for the past days he had spoken.\n“Well,” she said.\n“In school.”\nA half-destroyed roof.\nAnd now."){joined.text}
    check(joined.spans.first()==(0..10) && joined.rows.size==7)
    // An indented quotation stays one block.
    val body=(0 until 4).map{piece("body",.12f,.02f+it*.02f,.88f)}
    val quote=joinPieces(body+listOf(piece("an indented",.18f,.10f,.88f),
        piece("quotation going",.18f,.12f,.88f),piece("on",.18f,.14f,.88f)))
    check(quote.text=="body body body body\nan indented quotation going on"){quote.text}

    val w=200;val h=260
    val px=IntArray(w*h){-1}
    fun fill(x0:Float,y0:Float,x1:Float,y1:Float,c:Int){
        for(y in (y0*h).toInt() until (y1*h).toInt())for(x in (x0*w).toInt() until (x1*w).toInt())px[y*w+x]=c
    }
    val rows=listOf(TextRow(0,Box(.1f,.10f,.9f,.12f)),TextRow(20,Box(.1f,.50f,.9f,.52f)))
    for(r in rows)fill(.1f,r.box.top,.9f,r.box.bottom,0xff000000.toInt())
    check(findFigures(px,w,h,rows,40,true).isEmpty())
    fill(.3f,.2f,.7f,.4f,0xffcccccc.toInt())     // pale ornament between the lines
    fill(.4f,.7f,.6f,.85f,0xff333333.toInt())    // drawing below the text
    val found=findFigures(px,w,h,rows,40,true)
    check(found.map{it.at}==listOf(20,40)){found.toString()}
    check(found[0].box.top in .18f..(.2f) && found[0].box.bottom in .4f..(.42f))

    // The screen text gains drawing lines while offsets still refer to the saved text.
    val source="first line second line"
    val shown=FigureText(source,listOf(Figure(11,Box(0f,0f,1f,1f)),Figure(source.length,Box(0f,0f,1f,1f))))
    check(shown.text=="first line \n\uFFFC\nsecond line\n\uFFFC"){shown.text}
    for((i,c) in shown.text.withIndex())if(c!='\n'&&c!='\uFFFC')check(source[shown.toSource(i)]==c)
    check(shown.slots.map{shown.toSource(it)}==listOf(11,source.length))
    check(FigureText(source,emptyList()).let{it.text==source && it.toSource(7)==7})
    println("PASS page text: tab spacing, paragraphs, drawing detection and offset mapping")
}
