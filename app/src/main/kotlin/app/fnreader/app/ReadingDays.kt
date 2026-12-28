package app.fnreader.app

import java.time.LocalDate

/** Pure calendar logic. Only locations from the active day need to survive. */
const val DAILY_GOAL=10
const val DWELL_MS=6000L
const val EPUB_CHARS=1500

fun readingKey(book:String,page:Int,epub:Boolean,offset:Int):String =
    if(epub) "$book:$page:${offset.coerceAtLeast(0)/EPUB_CHARS}" else "$book:$page"

data class DayStats(val today:Long,val pages:Int,val streak:Int,val best:Int,
                    val completed:Int,val week:List<Boolean>,val messageIndex:Int){
    val earned get()=pages>=DAILY_GOAL
    val remaining get()=(DAILY_GOAL-pages).coerceAtLeast(0)
    val next get()=milestones.keys.firstOrNull{it>streak}?:((streak/100+1)*100)
    val special get()=if(!earned)null else milestones[streak]?:if(streak%100==0)"Another century" else null
    val dayLabel get()=if(streak==1)"1 day" else "$streak days"
    fun message(lines:List<String>)=lines[Math.floorMod(messageIndex,lines.size)]
}
val milestones=sortedMapOf(
    1 to "The first leaf",3 to "A promising start",7 to "A week in the stacks",
    10 to "A hundred pages, at least",15 to "Fifteen days in a row",
    21 to "Three weeks of stories",30 to "Thirty days of reading",
    50 to "The golden bookmark",75 to "A shelf of your own",100 to "The century club",
    150 to "A reader in residence",180 to "One hundred and eighty days",200 to "Two hundred reading days",
    250 to "The gilded spine",300 to "Three hundred days of stories",
    365 to "A year between the covers",500 to "Keeper of the stacks",
    730 to "Two turns around the sun",1000 to "The grand library"
)
class ReadingDays(var date:Long, seen:Set<String> = emptySet(), earned:Collection<Long> = emptySet()){
    private val seenKeys=seen.toMutableSet()
    private val days=earned.toSortedSet()
    val keys:Set<String> get()=seenKeys
    val history:Collection<Long> get()=days
    fun move(day:Long):Boolean{
        if(day<=date)return false
        date=day
        seenKeys.clear()
        return true
    }
    fun has(key:String)=key in seenKeys
    // Returns true exactly at the transition to ten, even after a process restart.
    fun visit(day:Long,key:String):Boolean{
        move(day)
        if(day!=date || !seenKeys.add(key))return false
        return seenKeys.size==DAILY_GOAL && days.add(day)
    }
    fun stats(day:Long):DayStats{
        var last=Long.MIN_VALUE
        var run=0
        var best=0
        for(d in days){
            if(d>day)break
            run=if(last+1==d)run+1 else 1
            best=maxOf(best,run)
            last=d
        }
        val count=if(day==date)seenKeys.size else if(day in days)DAILY_GOAL else 0
        val index=if(day in days)days.headSet(day).size else days.size
        return DayStats(day,count,if(last>=day-1)run else 0,best,days.size,
            (6 downTo 0).map{day-it in days},index)
    }
}
fun localDay():Long=LocalDate.now().toEpochDay()
