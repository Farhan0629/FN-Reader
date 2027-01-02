package app.fnreader.app

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowDialog
import android.app.*
import android.graphics.*
import android.os.*
import android.view.*
import android.widget.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[34],qualifiers="w380dp-h800dp-xhdpi")
class CompletionUiTest{
    fun views(v:View):List<View> = if(v is ViewGroup)listOf(v)+(0 until v.childCount).flatMap{views(v.getChildAt(it))} else listOf(v)
    fun ctrl(v:View,title:String)=views(v).first{it.contentDescription==title}
    fun latest()=ShadowDialog.getLatestDialog()!!.window!!.decorView
    fun settle(a:MainActivity){
        repeat(3){a.worker.submit{}.get();Shadows.shadowOf(Looper.getMainLooper()).idle()}
    }
    fun draw(a:MainActivity,v:View,name:String,w:Int=380,h:Int=800,sheet:Boolean=false){
        val x=a.dp(w)
        v.measure(View.MeasureSpec.makeMeasureSpec(x,View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(a.dp(h),if(sheet)View.MeasureSpec.AT_MOST else View.MeasureSpec.EXACTLY))
        v.layout(0,0,x,v.measuredHeight)
        settle(a)
        val b=Bitmap.createBitmap(x,v.height,Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b)); settle(a); v.draw(Canvas(b))
        System.getenv("FN_TEST_PREVIEWS")?.let{dir->
            File(dir).mkdirs()
            File(dir,name+".png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        b.recycle()
    }
    @Test fun markFromBothShelves(){
        val ctx=RuntimeEnvironment.getApplication()
        val sample=Entry("sample","sample","The Last Ferry",false,"N. Sen",true).apply{
            total=4;loc=Spot(1,28,.4f);used=300;marks.add(Mark(loc,"Bookmark"));marks.add(Mark(loc,"Highlight",39));save(ctx)
            ctx.assets.open("ferry.pdf").use{input->file(ctx).outputStream().use{input.copyTo(it)}}
            // Supply an optional cover when capturing screenshots. The normal test uses cloth.
            System.getenv("FN_TEST_COVER")?.let{File(it).copyTo(cover(ctx),true)}
        }
        val ep=Entry(title="River Notes",epub=true).apply{total=2;loc=Spot(1);used=200;save(ctx)}
        Entry(title="The Opening").apply{total=4;used=100;save(ctx)}
        val c=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=c.get()
        fun root()=a.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        fun cover(n:String)=views(root()).single{it.contentDescription?.startsWith(n+", ")==true}
        fun state()=Entry.all(ctx)
        val stats=a.streaks.stats()
        draw(a,root(),"initial")
        check(cover(sample.title).performLongClick())
        draw(a,latest(),"mark",368,800,true)
        check(ctrl(latest(),"Mark as completed").performClick())
        draw(a,root(),"completed")
        check(cover(sample.title).contentDescription.contains("completed, bookmarked"))
        val saved=state().first()
        check(saved.completed && saved.loc==sample.loc && saved.marks==sample.marks && saved.used==300L)
        check(a.streaks.stats()==stats)
        check(ctrl(root(),"Library").performClick())
        draw(a,root(),"library")
        check(cover(ep.title).performLongClick())
        ctrl(latest(),"Mark as completed").performClick()
        draw(a,root(),"library2")
        check(state().map{it.completed}==listOf(true,true,false))
        check(cover(sample.title).performLongClick())
        draw(a,latest(),"undo",368,800,true)
        ctrl(latest(),"Mark as incomplete").performClick()
        draw(a,root(),"reverted")
        check(!cover(sample.title).contentDescription.contains("completed"))
        check(state().map{it.completed}==listOf(false,true,false))
        check(ctrl(root(),"Search").performClick())
        draw(a,latest(),"search",368,800,true)
        check(views(latest()).count{it.contentDescription=="Completed"}==1)
        ShadowDialog.getLatestDialog().dismiss()
        c.recreate()
        val next=c.get()
        next.shelf(true)
        val shelf=next.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        draw(next,shelf,"restored")
        check(views(shelf).any{it.contentDescription?.contains("River Notes, Section 2 / 2, completed")==true})
        c.pause().stop().destroy()
    }
    @Test @Config(qualifiers="w320dp-h580dp-xhdpi")
    fun compactScreen(){
        val ctx=RuntimeEnvironment.getApplication()
        val b=Entry(title="The Harbour at Sunrise",epub=true).apply{completed=true;total=50;save(ctx)}
        val c=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=c.get()
        val root=a.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        draw(a,root,"small",320,580)
        check(views(root).single{it.contentDescription?.startsWith(b.title+", ")==true}.performLongClick())
        draw(a,latest(),"small-undo",308,580,true)
        val action=ctrl(latest(),"Mark as incomplete")
        check(action.height>=a.dp(48))
        val text=views(action).filterIsInstance<TextView>().single()
        check(text.layout.lineCount==1 && text.layout.getEllipsisCount(0)==0)
        action.performClick()
        check(!Entry.all(a).single().completed)
        c.pause().stop().destroy()
    }
    @Test fun inReader(){
        val c=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=c.get()
        val book=Entry(title="River Notes",epub=true).apply{total=2;loc=Spot(0);style=Style(mode=BOOK,theme=NIGHT);save(a)}
        val source=object:Source(){
            override val total=2
            override fun cover():Bitmap?=null
            override fun text(page:Int)=TextPage("A river on a winter morning. ".repeat(300))
            override fun chapters()=listOf(Chapter("At the river",Spot()),Chapter("Sunrise",Spot(1)))
            override fun close(){}
        }
        val reader=Reader(a,book,source)
        a.setContentView(reader.container);reader.start()
        draw(a,reader.container,"page")
        reader.toggle()
        draw(a,reader.container,"controls")
        val old=book.loc
        ctrl(reader.container,"Contents").performClick()
        draw(a,latest(),"contents",368,780,true)
        ctrl(latest(),"Mark as completed").performClick()
        settle(a)
        check(book.completed && book.loc==old && Entry.all(a).single().completed)
        ctrl(reader.container,"Contents").performClick()
        draw(a,latest(),"contents-undo",368,800,true)
        ctrl(latest(),"Mark as incomplete").performClick()
        check(!book.completed && book.loc==old && !Entry.all(a).single().completed)
        reader.dispose()
        c.pause().stop().destroy()
    }
}
