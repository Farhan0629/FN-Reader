import app.fnreader.app.*
import java.time.LocalDate
import java.io.File

fun main(args:Array<String>){
    val lines=File(args.single()).readLines().map{it.trim()}
    check(lines.size==400 && lines.all{it.isNotEmpty()} && lines.map{it.lowercase()}.distinct().size==400)
    val day=LocalDate.of(2028,2,28).toEpochDay()
    val first=ReadingDays(day)
    check(first.stats(day).remaining==10)
    val key=readingKey("a",2,false,0)
    check(key==readingKey("a",2,false,9000))
    check(readingKey("x",1,true,0)==readingKey("x",1,true,1499))
    check(readingKey("x",1,true,0)!=readingKey("x",1,true,1500))
    repeat(12){check(!first.visit(day,key))}
    check(first.stats(day).pages==1)
    repeat(8){check(!first.visit(day,readingKey("b",it,false,0)))}
    check(first.stats(day).remaining==1 && first.stats(day).streak==0)
    val resumed=ReadingDays(first.date,first.keys,first.history)
    check(resumed.visit(day,readingKey("x",1,true,0)))
    check(!resumed.visit(day,"extra"))
    check(!resumed.visit(day,"extra"))
    check(resumed.stats(day).pages==11 && resumed.stats(day).streak==1)
    val saved=ReadingDays(resumed.date,resumed.keys,resumed.history)
    check(!saved.visit(day,key))
    check(saved.stats(day+1).pages==0 && saved.stats(day+1).streak==1)
    fun complete(store:ReadingDays,d:Long){
        repeat(10){check(store.visit(d,"k:$it")==(it==9))}
        check(store.stats(d).earned)
    }
    complete(saved,day+1)
    check(saved.stats(day+1).streak==2)
    check(!saved.visit(day,"another"))
    check(saved.stats(day+1).pages==10)
    check(saved.stats(day+3).streak==0 && saved.stats(day+3).best==2)
    complete(saved,day+3)
    check(saved.stats(day+3).streak==1 && saved.stats(day+3).messageIndex==2)
    check(saved.stats(day+3).week==listOf(false,false,false,true,true,false,true))
    val library=ReadingDays(day)
    val shown=mutableSetOf<String>()
    repeat(400){
        val d=day+it+(it/20)
        complete(library,d)
        val s=library.stats(d)
        check(shown.add(s.message(lines)))
        check(s.streak==it%20+1 && s.completed==it+1)
        if(s.streak in listOf(1,3,7,10,15))check(s.special!=null)
    }
    check(library.stats(day+418).message(lines)==lines.last())
    val long=ReadingDays(day)
    repeat(1001){complete(long,day+it)}
    check(long.stats(day+364).special!=null)
    check(long.stats(day+1000).best==1001 && long.stats(day+1000).next==1100)
    check(long.stats(day+400).message(lines)==lines.first())
    println("PASS 400 distinct rewards across 19 breaks, 1001 consecutive days, rollover, restart, mixed books, duplicate locations and milestones")
}
