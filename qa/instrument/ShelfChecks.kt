package app.fnreader.checks

import android.app.Instrumentation
import android.graphics.*
import android.view.*
import android.widget.*
import app.fnreader.app.*
import java.util.concurrent.Executor

/** Android cover binding, hit targets, tab callbacks and recycling. No real shelf is changed. */
fun Instrumentation.checkLibrary(example:Entry){
    val ctx=ContextThemeWrapper(targetContext,android.R.style.Theme_Material_Light_NoActionBar)
    val cache=JacketCache(ctx,Executor{it.run()})
    val display=Typeface.createFromAsset(ctx.assets,"fonts/fraunces.ttf")
    val normal=Typeface.createFromAsset(ctx.assets,"fonts/dm-sans.ttf")
    val bold=Typeface.createFromAsset(ctx.assets,"fonts/bold.ttf")
    val current=Entry(title="The Last Ferry",author="N. Sen").apply{
        total=4;loc=Spot(1);marks.add(Mark(loc,"Saved"))
    }
    val shelves=listOf(current)+(1..149).map{i->Entry(title="River volume "+i,epub=i%2==1).apply{total=i+11}}
    var opened:Entry?=null
    var managed:Entry?=null
    var shared:Entry?=null
    var tab=false;var added=false;var searched=false
    val ui=Bookcase(ctx,cache,display,normal,bold,{added=true},{searched=true},{},{opened=it},{managed=it},{tab=it},{shared=it})
    val ledger=ReadingDays(1L)
    repeat(7){ledger.visit(1L,"p$it")}
    var ribbonTaps=0
    ui.progress={streakRibbon(ctx,ledger.stats(1L),bold){ribbonTaps++}}
    fun flat(view:View):List<View>{
        if(view !is ViewGroup)return listOf(view)
        return listOf(view)+(0 until view.childCount).flatMap{flat(view.getChildAt(it))}
    }
    fun render(items:List<Entry>,w:Int,h:Int,library:Boolean,bottom:Boolean=false,az:Boolean=false){
        val root=ui.build(items,az,w,h,library)
        val x=ctx.dp(w);val y=ctx.dp(h)
        fun layout(){
            root.measure(View.MeasureSpec.makeMeasureSpec(x,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(y,View.MeasureSpec.EXACTLY))
            root.layout(0,0,x,y)
        }
        layout()
        val scroll=flat(root).filterIsInstance<ScrollView>().single()
        if(bottom){scroll.scrollTo(0,scroll.getChildAt(0).height);layout()}
        val snapshot=Bitmap.createBitmap(x,y,Bitmap.Config.ARGB_8888)
        root.draw(Canvas(snapshot))
        snapshot.recycle()
        val views=flat(root)
        fun control(name:String)=views.single{it.contentDescription==name}
        tab=library;added=false;searched=false
        check(control(if(library)"Library" else "Home").isSelected)
        check(control(if(library)"Home" else "Library").performClick() && tab!=library)
        check(control("Open book").performClick() && added)
        if(!library){
            val summary=views.single{it.contentDescription?.startsWith("Reading streak,")==true}
            val before=ribbonTaps
            check(summary.width>0 && summary.height>0 && summary.performClick() && ribbonTaps==before+1)
        }
        if(items.isEmpty())return
        check(control("Search").performClick() && searched)
        val ordered=if(library&&az)items.sortedBy{it.title.lowercase()}else items
        val book=if(bottom)ordered.last()else ordered.first()
        val covers=views.filter{it.contentDescription?.contains(" / ")==true}
        if(!library)check(covers.size==1)
        if(items.size>100)check(covers.size<32)
        val cover=covers.single{it.contentDescription.toString().startsWith(book.title+", "+book.label())}
        check(cover.width>0 && cover.height>0)
        opened=null;managed=null
        check(cover.performClick() && opened===book)
        check(cover.performLongClick() && managed===book)
        if(!library){
            shared=null;opened=null
            check(control("Share book").performClick()&&shared===book)
            check(views.filterIsInstance<TextView>().single{it.text.startsWith("Resume reading")}.performClick()&&opened===book)
        }
    }
    try{
        PdfSource(ctx,example).use{pdf->current.cover(ctx).outputStream().use{pdf.cover().compress(Bitmap.CompressFormat.JPEG,87,it)}}
        runOnMainSync{
            val v=View(ctx)
            cache.cabinet(v);cache.cover(current,v){}
        }
        var error:Throwable?=null
        runOnMainSync{
            try{
                for(n in listOf(0,1,5,10,12,15,150))render(shelves.take(n),384,802,true,n>=15)
                render(shelves,810,355,true,true,true)
                render(shelves,810,355,false)
                render(emptyList(),360,720,false)
                render(shelves,320,610,false)
                val recent=shelves.last()
                render(listOf(recent)+shelves.dropLast(1),384,802,false,az=true)
            }catch(t:Throwable){error=t}
        }
        error?.let{throw it}
        // Regression: a cover without a bookmark must look the same when redrawn.
        val plain=Entry(title="Unmarked").apply{total=4}
        try{
            Bitmap.createBitmap(120,180,Bitmap.Config.ARGB_8888).let{img->
                img.eraseColor(Color.WHITE)
                plain.cover(ctx).outputStream().use{img.compress(Bitmap.CompressFormat.JPEG,95,it)}
                img.recycle()
            }
            var same=false
            runOnMainSync{
                cache.cover(plain,View(ctx)){}
                val root=ui.build(listOf(plain),false,384,802,true)
                val x=ctx.dp(384);val y=ctx.dp(802)
                root.measure(View.MeasureSpec.makeMeasureSpec(x,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(y,View.MeasureSpec.EXACTLY))
                root.layout(0,0,x,y)
                fun shot()=Bitmap.createBitmap(x,y,Bitmap.Config.ARGB_8888).also{root.draw(Canvas(it))}
                same=shot().sameAs(shot())
            }
            check(same){"An unmarked cover changed between two draws"}
        }finally{plain.cover(ctx).delete()}
    }finally{current.cover(ctx).delete()}
}
