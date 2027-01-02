package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.text.TextUtils
import android.view.*
import android.widget.*
import android.util.LruCache
import java.util.concurrent.Executor
import kotlin.math.*

/** Shelf art and cover thumbnails have a bounded lifetime. No book file is opened on the UI thread. */
class JacketCache(val ctx:Context,private val worker:Executor) {
    private val covers=object:LruCache<String,Bitmap>(4*1024*1024){
        override fun sizeOf(key:String,value:Bitmap)=value.byteCount
    }
    private var wood:Bitmap?=null
    private var loading=false
    private val waiting=java.util.WeakHashMap<View,Boolean>()
    fun cabinet(v:View):Bitmap?{
        wood?.let{return it}
        waiting[v]=true
        if(!loading){
            loading=true
            worker.execute {
                val pixels=runCatching{ctx.assets.open("cabinet.webp").use{stream->
                    BitmapFactory.decodeStream(stream,null,BitmapFactory.Options().apply{inPreferredConfig=Bitmap.Config.RGB_565})
                }}.getOrNull()
                android.os.Handler(ctx.mainLooper).post{
                    wood=pixels
                    if(pixels!=null)waiting.keys.toList().forEach{it.invalidate()}
                    waiting.clear()
                }
            }
        }
        return null
    }
    fun cover(e:Entry,view:View,done:(Bitmap)->Unit){
        covers.get(e.id)?.let{done(it);return}
        worker.execute{
            val img=runCatching{BitmapFactory.decodeFile(e.cover(ctx).path)}.getOrNull()?:return@execute
            covers.put(e.id,img)
            view.post{done(img)}
        }
    }
    fun clear(){covers.evictAll();if(!loading||wood!=null){wood=null;loading=false}}
}

private class Jacket(ctx:Context,val book:Entry?,val face:Typeface,cache:JacketCache):FrameLayout(ctx){
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // Keep the cover independent of the translucent trim and bookmark paints.
    private val coverPaint=Paint(Paint.FILTER_BITMAP_FLAG)
    private val title=TextView(ctx)
    private var source:Bitmap?=null
    private val ribbon=book?.marks?.any{it.end<0}==true
    private val seal=if(book?.completed==true)Paint(Paint.ANTI_ALIAS_FLAG).apply{
        strokeCap=Paint.Cap.ROUND
    }else null
    private val cloth=intArrayOf(0xff63262a.toInt(),0xff213b42.toInt(),0xff614226.toInt(),0xff29354b.toInt(),0xff344832.toInt())
    private val tint=cloth[((book?.title?.hashCode()?:0) and Int.MAX_VALUE)%cloth.size]
    init{
        setWillNotDraw(false)
        title.apply{
            text=book?.title?:"FN";typeface=face;gravity=Gravity.CENTER;setTextColor(vellum)
            maxLines=4;ellipsize=TextUtils.TruncateAt.END;pad(9,2)
            textSize=if(book==null)27f else if(book.title.length>=12)11.5f else 14f
            importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        addView(title,LayoutParams(MATCH,MATCH))
        if(book!=null)cache.cover(book,this){source=it;title.visibility=GONE;invalidate()}
    }
    override fun dispatchDraw(c:Canvas){
        super.dispatchDraw(c)
        // The smaller gilt seal sits opposite the top ribbon and uses its own paint.
        seal?.let{p->
            val r=min(width*.125f,18f*resources.displayMetrics.density)
            c.save()
            c.translate(width-r*1.32f,height-r*1.33f)
            c.scale(r/12f,r/12f)
            p.style=Paint.Style.FILL
            p.color=0x69000000
            c.drawCircle(0f,1f,12.3f,p)
            p.color=hideGreen
            c.drawCircle(0f,0f,12f,p)
            p.style=Paint.Style.STROKE
            p.strokeWidth=1.5f
            p.color=leafGold
            c.drawCircle(0f,0f,10.5f,p)
            p.strokeWidth=2.4f
            p.color=0xffffdc91.toInt()
            c.drawLine(-4.8f,0f,-1.5f,3.4f,p)
            c.drawLine(-1.5f,3.4f,5f,-3.7f,p)
            c.restore()
        }
        if(!ribbon)return
        val w=width.toFloat()
        c.save();c.scale(w/100f,w/100f);c.translate(28f,0f);c.scale(.75f,.57f)
        val tab=Path().apply{
            moveTo(76f,0f);lineTo(89f,0f);lineTo(89f,26f)
            lineTo(82.5f,21f);lineTo(76f,26f);close()
        }
        pen.color=0x66000000;c.translate(1f,1.2f);c.drawPath(tab,pen);c.translate(-1f,-1.2f)
        pen.color=Color.WHITE
        pen.shader=LinearGradient(76f,0f,89f,0f,intArrayOf(0xff661620.toInt(),0xffb23d38.toInt(),0xff771723.toInt()),null,Shader.TileMode.CLAMP)
        c.drawPath(tab,pen);pen.shader=null;pen.color=leafGold;pen.strokeWidth=.55f
        c.drawLine(77.5f,0f,77.5f,22.5f,pen);c.drawLine(87.5f,0f,87.5f,22.5f,pen)
        c.restore()
    }
    override fun onDraw(c:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        val img=source
        if(img!=null){
            // Preserve all cover typography, including near the top and bottom edges.
            c.drawBitmap(img,null,RectF(0f,0f,w,h),coverPaint)
        }else{
            pen.style=Paint.Style.FILL;pen.color=tint;c.drawRect(0f,0f,w,h,pen)
            pen.style=Paint.Style.STROKE;pen.color=foil;pen.strokeWidth=w*.008f
            c.drawRect(.093f*w,.044f*h,.95f*w,.956f*h,pen)
            pen.strokeWidth=w*.004f;c.drawRect(.117f*w,.06f*h,.925f*w,.94f*h,pen)
            bookStamp(c,w*.52f,h*.187f,w/193f,leafGold)
            pen.style=Paint.Style.FILL
            c.drawCircle(.52f*w,.84f*h,.017f*w,pen)
            c.drawLine(.34f*w,.84f*h,.47f*w,.84f*h,pen);c.drawLine(.57f*w,.84f*h,.7f*w,.84f*h,pen)
        }
        pen.color=Color.WHITE
        pen.shader=LinearGradient(0f,0f,w,0f,intArrayOf(0x97000000.toInt(),0x55fff4df,0x14ffffff,0x67000000,0x36ffffff,0,0,0x25ffffff,0x6c000000),
            floatArrayOf(0f,.016f,.041f,.056f,.068f,.11f,.972f,.99f,1f),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,pen);pen.shader=null
        pen.color=0x55ffedbf;pen.strokeWidth=1.25f;c.drawLine(2f,1f,w-2,1f,pen)
    }
}

class Bookcase(private val ctx:Context,private val cache:JacketCache,
               private val serif:Typeface,private val normal:Typeface,private val bold:Typeface,
               private val add:()->Unit,private val search:()->Unit,private val sample:()->Unit,
               private val open:(Entry)->Unit,private val manage:(Entry)->Unit,private val tab:(Boolean)->Unit,
               private val share:(Entry)->Unit){
    var progress:(()->View)?=null
    private fun label(s:String,size:Int,col:Int=cream,font:Typeface=serif,center:Boolean=true)=TextView(ctx).apply{
        text=s;textSize=size.toFloat();typeface=font;setTextColor(col);includeFontPadding=false
        gravity=if(center)Gravity.CENTER else Gravity.CENTER_VERTICAL
    }
    private fun button(s:String,action:()->Unit)=label(s,17,hideGreen).apply{
        background=Binding(ctx,Finish.GILT);pad(13,8);touch(action)
    }
    private fun heading(s:String)=ctx.row().apply{
        pad(24,0)
        for(i in 0..1){
            if(i==1)put(label(s,11,leafGold,bold).apply{letterSpacing=.17f;pad(12,0)},WRAP,WRAP)
            put(View(ctx).apply{setBackgroundColor(0x88b59253.toInt())},0,1,1f)
        }
    }
    private fun jacket(e:Entry?)=Jacket(ctx,e,serif,cache).apply{
        contentDescription=if(e==null)"Open your first book" else e.title+", "+e.label()+
            (if(e.completed)", completed" else "")+(if(e.marks.any{it.end<0})", bookmarked" else "")
        touch{if(e==null)add()else open(e)}
        if(e!=null)setOnLongClickListener{manage(e);true}
    }
    private fun details(e:Entry?,wide:Boolean)=ctx.row(true).apply{
        gravity=Gravity.CENTER;pad(27,if(wide)0 else 22,27,if(wide)0 else 18)
        if(e==null){
            put(label("Open your first book",if(wide)22 else 26))
            put(label("Choose a PDF or EPUB from your phone.\nYour place is saved as you read.",14,0xffded7bf.toInt(),normal).apply{setLineSpacing(0f,1.18f)},top=10)
            put(button("Choose a book",add),MATCH,50,top=20)
            put(label("Read a sample",16,leafGold).apply{touch(sample)},MATCH,46,top=6)
        }else{
            put(label(e.title,if(wide)23 else 29).apply{
                maxLines=if(wide)2 else 3;ellipsize=TextUtils.TruncateAt.END
                touch{open(e)};setOnLongClickListener{manage(e);true}
            })
            if(e.author.isNotBlank())put(label(e.author,15,0xffdfd7c4.toInt(),normal).apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END},top=4)
            val f=(e.loc.page+1f)/max(1,e.total)
            val progress=ctx.row().apply{
                put(label(e.label(),13,vellum,normal,false),0,WRAP,1f)
                val percent=(f*100).toInt().coerceIn(0,100).toString()+"%"
                put(label(if(e.completed)"Completed  ·  "+percent else percent,13,leafGold,bold),WRAP,WRAP)
            }
            put(progress,top=if(wide)11 else 19)
            put(Ornament(ctx,progress=f),MATCH,12,top=3)
            val actions=ctx.row()
            actions.put(button("Resume reading   →"){open(e)}.apply{maxLines=1;ellipsize=TextUtils.TruncateAt.END},0,50,1f)
            actions.put(Glyph(ctx,"Share",leafGold).apply{
                background=Binding(ctx,Finish.KEY);contentDescription="Share book";tooltipText="Share book"
                touch{share(e)}
            },50,50,left=11)
            put(actions,top=if(wide)10 else 17)
        }
    }
    private fun key(name:String,action:()->Unit)=Glyph(ctx,name,leafGold).apply{
        contentDescription=name;tooltipText=if(name=="Open book")"Add a book" else name
        touch(action)
    }
    private fun home(current:Entry?,wide:Boolean,widthDp:Int,heightDp:Int):View {
        val content=ctx.row(true).apply{gravity=Gravity.CENTER;pad(0,if(wide)12 else 19,0,13)}
        val bar=ctx.row().apply{
            pad(21,0)
            if(current==null)gap(48)else put(key("Search",search),48,48)
            if(wide)put(label("Now reading",21),0,WRAP,1f)
            else put(Ornament(ctx,true),0,41,1f)
            put(key("Open book",add),48,48)
        }
        content.put(bar)
        if(progress!=null)content.put(progress!!.invoke(),MATCH,48)
        val cover=jacket(current)
        val desk=ReadingDesk(ctx,cache,cover)
        if(!wide){
            if(progress==null)content.put(heading(if(current==null)"FN READER" else "NOW READING"),MATCH,42)
            val h=min(widthDp*.86f,heightDp*.425f).roundToInt().coerceIn(194,408)
            content.put(desk,MATCH,h,top=8)
            content.put(details(current,false))
        }else{
            val split=ctx.row()
            split.put(desk,0,(heightDp-if(progress==null)142 else 190).coerceIn(180,388),1f)
            split.put(details(current,true),0,WRAP,1.08f)
            content.put(split,top=7)
        }
        return ScrollView(ctx).apply{
            isFillViewport=true;isVerticalScrollBarEnabled=false
            background=Binding(ctx,Finish.HIDE)
            addView(content)
        }
    }

    private fun tabs(library:Boolean,compact:Boolean)=ctx.row().apply{
        setBackgroundColor(0xff092621.toInt())
        fun destination(name:String,isLibrary:Boolean){
            val selected=library==isLibrary
            val tint=if(selected)0xfff2cf89.toInt() else 0xffb2c0b3.toInt()
            val group=ctx.row(!compact).apply{
                gravity=Gravity.CENTER
                contentDescription=name
                isSelected=selected
                if(!compact)pad(0,3)
                put(Glyph(ctx,name,tint),27,26)
                put(label(name,if(compact)15 else 13,tint,if(selected)bold else normal).apply{
                    maxLines=1
                },WRAP,WRAP,top=if(compact)0 else 3,left=if(compact)9 else 0)
                touch{if(!selected)tab(isLibrary)}
            }
            val cell=FrameLayout(ctx)
            cell.addView(group,FrameLayout.LayoutParams(MATCH,MATCH))
            if(selected)cell.addView(View(ctx).apply{setBackgroundColor(leafGold)},
                FrameLayout.LayoutParams(ctx.dp(54),ctx.dp(2),Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            put(cell,0,MATCH,1f)
        }
        destination("Home",false)
        put(View(ctx).apply{setBackgroundColor(0x446e875f)},1,24)
        destination("Library",true)
    }

    fun build(books:List<Entry>,az:Boolean,widthDp:Int,heightDp:Int,
              library:Boolean=false,anchor:ShelfSpot=ShelfSpot(),remember:(ShelfSpot)->Unit={}):View{
        val wide=widthDp>=550 && widthDp>heightDp
        val compact=heightDp<500
        val root=ctx.row(true).apply{setBackgroundColor(hideGreen);gravity=Gravity.CENTER_HORIZONTAL}
        val content=if(library){
            val entries=if(az)books.sortedBy{it.title.lowercase()}else books
            val case=Cabinet(ctx,cache,entries,{jacket(it)},key("Search",search),
                key("Open book",add),anchor,remember)
            if(entries.isNotEmpty())case else FrameLayout(ctx).apply{
                addView(case)
                val welcome=ctx.row(true).apply{
                    background=Binding(ctx,Finish.HIDE);pad(21,22)
                    put(label("My Library",25))
                    put(label("Add a PDF or EPUB to fill your shelves.",14,vellum,normal),top=8)
                    put(button("Choose a book",add),MATCH,48,top=18)
                }
                addView(welcome,FrameLayout.LayoutParams(ctx.dp((widthDp-68).coerceIn(195,322)),WRAP,Gravity.CENTER))
            }
        }else home(books.firstOrNull(),wide,widthDp,heightDp)
        val limit=if(library)1180 else if(wide)960 else 530
        root.put(content,if(widthDp>limit)limit else MATCH,0,1f)
        root.put(tabs(library,compact),MATCH,if(compact)48 else 63)
        return root
    }
}
