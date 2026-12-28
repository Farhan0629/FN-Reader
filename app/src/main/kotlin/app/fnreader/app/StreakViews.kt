package app.fnreader.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.*
import android.widget.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.*

/** A line of ten gold lozenges, in the style of the book's gilt edges. */
class PageRule(ctx:Context,private val count:Int):View(ctx){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape=Path()
    override fun onDraw(c:Canvas){
        val step=width/10f
        val r=min(height*.34f,step*.34f)
        val mid=height*.5f
        p.color=0x66dbba7a;p.strokeWidth=context.dp(1).toFloat()
        c.drawLine(step/2,mid,width-step/2,mid,p)
        repeat(10){
            val x=step*(it+.5f)
            shape.reset();shape.moveTo(x-r,mid);shape.lineTo(x,mid-r);shape.lineTo(x+r,mid);shape.lineTo(x,mid+r);shape.close()
            p.style=Paint.Style.FILL;p.color=if(it<count)0xffffd888.toInt() else hideGreen;c.drawPath(shape,p)
            p.style=Paint.Style.STROKE;p.color=foil;c.drawPath(shape,p)
        }
    }
}

fun streakRibbon(ctx:Context,s:DayStats,font:Typeface,open:()->Unit)=ctx.row().apply{
    pad(18,0)
    val days=if(s.streak==0)"Reading streak" else "${s.streak}-day streak"
    fun text(s:String)=TextView(ctx).apply{
        text=s;typeface=font;textSize=13f;setTextColor(leafGold);gravity=Gravity.CENTER
        maxLines=1;includeFontPadding=false
    }
    put(text(days),WRAP,WRAP)
    put(PageRule(ctx,s.pages).apply{pad(0,0)},0,18,1f,left=7)
    put(text(if(s.earned)"Goal met" else "${s.pages} / 10"),WRAP,WRAP,left=7)
    put(Glyph(ctx,"Next",leafGold),18,18,left=2)
    contentDescription="Reading streak, ${s.dayLabel}. ${s.pages} pages today. View progress"
    touch(open)
}

/** Hand-drawn brass seal. Only the milestone presentation runs the short reveal. */
class ReadingSeal(ctx:Context):View(ctx){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val star=Path()
    var fraction=1f
        set(v){field=v;invalidate()}
    override fun onDraw(c:Canvas){
        val unit=min(height/106f,width/230f)
        c.save()
        c.translate(width*.5f,height*.5f);c.scale(unit,unit)
        val t=fraction
        for(i in 0..39){
            val a=i*PI/20
            val r=(58+(if(i%2==0) 28 else 12))* (.65f+.35f*t)
            val x=cos(a).toFloat();val y=sin(a).toFloat()
            p.color=0x98f5cd80.toInt();p.strokeWidth=.85f
            c.drawLine(46*x,30*y,r*x*1.2f,r*y*.55f,p)
        }
        p.style=Paint.Style.FILL;p.color=0xff122e27.toInt();c.drawCircle(0f,0f,42f,p)
        p.style=Paint.Style.STROKE;p.color=leafGold;p.strokeWidth=1.2f
        c.drawCircle(0f,0f,42f,p);p.strokeWidth=.6f;c.drawCircle(0f,0f,39f,p)
        p.style=Paint.Style.FILL
        for(i in 0..11){
            val a=i*PI/6
            val x=cos(a).toFloat()*(56+55*t);val y=sin(a).toFloat()*(24+24*t)
            val r=(if(i%3==0)7f else 4f)*(.45f+.55f*sin(PI*t).toFloat())
            star.reset();star.moveTo(x,y-r);star.lineTo(x+r*.42f,y);star.lineTo(x,y+r);star.lineTo(x-r*.42f,y);star.close()
            p.color=0xffffdf98.toInt();c.drawPath(star,p)
        }
        bookStamp(c,0f,2f,.67f+.14f*t,0xffffdd9b.toInt())
        c.restore()
    }
}

// Kept independent of the Activity so the actual layouts can be rendered in the host QA harness.
class ReadingArt(val ctx:Context,val display:Typeface,val normal:Typeface,val bold:Typeface){
    private fun text(str:String,sz:Int,col:Int,font:Typeface=normal)=TextView(ctx).apply{
        text=str;typeface=font;textSize=sz.toFloat();gravity=Gravity.CENTER
        setTextColor(col);includeFontPadding=false;setLineSpacing(0f,1.12f)
    }
    fun award(s:DayStats,message:String,grand:Boolean,animate:Boolean):LinearLayout{
        val box=ctx.row(true)
        box.gravity=Gravity.CENTER
        box.background=Binding(ctx,Finish.HIDE)
        box.pad(22,if(grand)24 else 19)
        if(grand){
            val seal=ReadingSeal(ctx)
            box.put(seal,MATCH,103)
            if(animate && ValueAnimator.areAnimatorsEnabled()){
                seal.fraction=0f
                ValueAnimator.ofFloat(0f,1f).apply{
                    duration=1350;addUpdateListener{seal.fraction=it.animatedValue as Float};start()
                }
            }
        }
        val header=when(s.streak){
            1->"YOUR FIRST DAY"
            10->"TEN DAYS  ·  AT LEAST 100 PAGES"
            15->"FIFTEEN DAYS  ·  AT LEAST 150 PAGES"
            else->if(s.special!=null)"READING MILESTONE" else "DAILY GOAL REACHED"
        }
        box.put(text(header,11,leafGold,bold).apply{letterSpacing=.1f},top=if(grand)7 else 0)
        val title=if(s.streak==1)"Your streak begins" else "${s.streak}-day streak"
        box.put(text(title,if(grand)31 else 23,cream,display),top=5)
        if(grand)box.put(Ornament(ctx),MATCH,17,top=7)
        val special=when(s.streak){
            10->"Double digits. You’ve made room for a book every day for ten days."
            15->"Halfway to thirty. Fifteen days ago, this was just a first page."
            else->s.special
        }
        if(grand && special!=null && s.streak!=1)
            box.put(text(special,17,leafGold,display),top=9)
        box.put(text(message,if(grand)16 else 15,vellum),top=if(grand)13 else 6)
        return box
    }
    fun week(s:DayStats,night:Boolean)=ctx.row().apply{
        val fg=if(night)cream else forest
        val dim=if(night)leafGold else bronze
        for(i in 0..6){
            val day=LocalDate.ofEpochDay(s.today-6+i)
            val yes=s.week[i]
            val col=ctx.row(true)
            col.gravity=Gravity.CENTER
            col.put(text(day.dayOfWeek.name.take(1),11,dim,bold))
            val stamp=text(if(yes)"✓" else day.dayOfMonth.toString(),13,if(yes)hideGreen else fg,bold)
            stamp.background=rounded(ctx,if(yes)leafGold else Color.TRANSPARENT,15).apply{
                if(i==6)setStroke(ctx.dp(1),if(yes)bronze else dim)
            }
            col.put(stamp,28,28,top=5)
            col.contentDescription=day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))+if(yes)", goal reached" else ", goal not reached"
            put(col,0,WRAP,1f)
        }
    }
}

fun MainActivity.artwork()=ReadingArt(this,display,normal,bold)

fun MainActivity.streakSheet(night:Boolean=false){
    val s=streaks.stats()
    val fg=if(night)cream else forest
    val dim=if(night)leafGold else bronze
    sheet("Reading streak",night){dlg,body->
        val art=artwork()
        if(s.earned)body.put(art.award(s,streaks.message(s),s.special!=null,false))
        else{
            val deck=row(true).apply{
                background=Binding(this@streakSheet,Finish.HIDE);pad(18,19)
                put(label(if(s.streak==0)"Start a streak" else "${s.streak}-day streak",26,cream,this@streakSheet.display,true))
                put(PageRule(this@streakSheet,s.pages),MATCH,21,top=8)
                val unit=if(s.remaining==1)"page" else "pages"
                put(label("${s.remaining} more $unit today",15,leafGold,bold,true),top=5)
            }
            body.put(deck)
        }
        val stats=row()
        fun number(title:String,value:String){
            val cell=row(true)
            cell.put(label(value,21,fg,display,true))
            cell.put(label(title,12,dim,bold,true),top=3)
            stats.put(cell,0,WRAP,1f)
        }
        number("Pages today",s.pages.toString());number("Best streak",s.dayLabelForBest());number("Goals met",s.completed.toString())
        body.put(stats,top=17)
        body.put(Ornament(this,tint=dim),MATCH,16,top=12)
        body.put(label("Last seven days",17,fg,display,true),top=5)
        body.put(art.week(s,night),top=10)
        body.put(label("Next milestone  ·  ${s.next} days",14,dim,bold,true),top=14)
        val toggle=Switch(this).apply{
            text="Celebrate while reading";setTextColor(fg);typeface=bold;textSize=15f
            isChecked=streaks.celebrate
            setOnCheckedChangeListener{_,checked->streaks.celebrate=checked}
        }
        body.put(toggle,MATCH,48,top=10)
        body.put(label("Read 10 different pages across your books each day. A page counts after 6 seconds of uninterrupted reading. A PDF page counts once, even in Book mode. EPUBs use blocks of 1,500 characters per section.",14,fg).apply{setLineSpacing(0f,1.2f)},top=6)
        body.put(label("A new day starts at local midnight. Missing a day resets your streak. Your personal best stays.",14,fg),top=10)
        body.put(btn("Done"){dlg.dismiss()},MATCH,48,top=16)
    }
}
private fun DayStats.dayLabelForBest()=if(best==1)"1 day" else "$best days"
