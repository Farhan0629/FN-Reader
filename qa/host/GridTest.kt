import app.fnreader.app.ShelfGrid
import kotlin.math.*

fun main(){
    var cases=0
    for((width,h) in listOf(320 to 610,360 to 710,384 to 802,412 to 887,600 to 954,810 to 355,1080 to 480,1180 to 1620)){
        for(d in listOf(1f,1.5f,2.625f,3f)){
            val side=(min(width,478)*43f/941*d).roundToInt()
            val w=(width*d).roundToInt()-2*side
            val v=((h-(if(h<500)48 else 63))*d).roundToInt()-
                (min(width,478)*67f/941*d).roundToInt()-max((d*48).roundToInt(),(min(width,478)*103f/941*d).roundToInt())
            val cols=max(3,(w/(136*d)).roundToInt())
            for(n in listOf(0,1,2,3,4,5,8,10,11,12,13,15,16,20,30,100,1000,5000)){
                val grid=ShelfGrid(w,v,n,cols)
                check(grid.height>=v)
                val seen=mutableSetOf<Int>()
                val end=grid.height-v
                for(y in (0..end step max(1,min(v,grid.rowHeight)/2))+end){
                    val range=grid.range(y)
                    val items=grid.items(range)
                    check(items.count() <= (ceil(v.toDouble()/grid.rowHeight).toInt()+3)*cols)
                    val at=grid.offset(grid.anchor(y))
                    check(at==y)
                    for(i in items){
                        val l=grid.left(i);val r=l+grid.bookWidth
                        val b=grid.bottom(i);val t=b-grid.bookHeight
                        check(i in 0 until n && l>=0 && r<=w && t>=0 && b<=grid.height)
                        if(i%cols>0)check(grid.left(i-1)+grid.bookWidth<l)
                        if(i>=cols)check(grid.bottom(i-cols)<t)
                        if(t>=y && b<=y+v)seen.add(i)
                    }
                    if(y==end && n>0)check(items.last==n-1)
                }
                check(seen.size==n){"not all covers fully visible $width $h $n $v"}
                cases++
            }
        }
    }
    println("PASS: $cases layouts, 0–5,000 books. Every title reachable, bounded rows, no overlaps.")
}
