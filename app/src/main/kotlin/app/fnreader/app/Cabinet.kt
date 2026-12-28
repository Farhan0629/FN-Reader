package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.view.*
import android.widget.*
import kotlin.math.*

private fun exact(size:Int)=View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY)
private val woodPaint=Paint(Paint.FILTER_BITMAP_FLAG)
private val walnut=0xff31180a.toInt()

// Source coordinates in cabinet.webp. Only the empty cabinet is in the app.
// Cap, rails and foot never move. Each new shelf repeats a lit wood section.
private fun plank(c:Canvas,wood:Bitmap?,w:Int,y:Int,h:Int,row:Int) {
    if(wood==null)return
    val src=when {
        row==0 -> Rect(43,103,898,509)
        row%2==1 -> Rect(43,509,898,872)
        else -> Rect(43,872,898,1234)
    }
    c.drawBitmap(wood,src,Rect(0,y,w,y+h),woodPaint)
}

private fun shadow(c:Canvas,v:View,pen:Paint) {
    val x=v.left.toFloat();val y=v.bottom.toFloat();val w=v.width.toFloat()
    pen.color=0x1a080301
    for(k in 1..8){
        val a=k*w*.011f
        c.drawRoundRect(x-a*1.45f,v.top-a*.33f,x+w+a*.6f,y+a*.26f,a,a,pen)
    }
    pen.color=0x90090300.toInt()
    c.drawOval(x-w*.1f,y-w*.019f,x+w*1.08f,y+w*.023f,pen)
}

/** Home is a single lectern. It never reserves space for any other titles. */
internal class ReadingDesk(ctx:Context,private val cache:JacketCache,book:View):ViewGroup(ctx) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    init {setWillNotDraw(false);addView(book);setBackgroundColor(walnut)}
    override fun onMeasure(ws:Int,hs:Int){
        val w=MeasureSpec.getSize(ws);val h=MeasureSpec.getSize(hs)
        setMeasuredDimension(w,h)
        val bh=min((h*.815f).roundToInt(),(w*.79f).roundToInt())
        getChildAt(0).measure(exact((bh*.685f).roundToInt()),exact(bh))
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        val v=getChildAt(0);val x=(width-v.measuredWidth)/2;val y=(height*.919f).roundToInt()
        v.layout(x,y-v.measuredHeight,x+v.measuredWidth,y)
    }
    override fun onDraw(c:Canvas){
        val wood=cache.cabinet(this)
        if(wood!=null){
            // Spread the pair of reading lights across the shoulders of the cover.
            c.drawBitmap(wood,Rect(173,506,768,873),Rect(0,0,width,height),woodPaint)
        }
        shadow(c,getChildAt(0),pen)
    }
}

/** Real focusable covers in a small sliding window, including one buffered row
 * above and below the viewport. Offscreen titles don't allocate bitmaps or Views. */
private class Shelves(ctx:Context,val cache:JacketCache,val items:List<Entry>,
                      val jacket:(Entry)->View):ViewGroup(ctx) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    lateinit var grid:ShelfGrid
    private var drawn=IntRange.EMPTY
    private val visible=linkedMapOf<Int,View>()
    init{setWillNotDraw(false);setBackgroundColor(walnut)}
    fun display(y:Int){
        val next=grid.range(y)
        if(next==drawn)return
        drawn=next
        requestLayout();invalidate()
    }
    override fun onMeasure(ws:Int,hs:Int){
        val g=grid
        setMeasuredDimension(g.width,g.height)
        val needed=g.items(drawn)
        val iterator=visible.iterator()
        while(iterator.hasNext()){
            val (i,v)=iterator.next()
            if(i !in needed){removeViewInLayout(v);iterator.remove()}
        }
        for(i in needed){
            val view=visible.getOrPut(i){
                jacket(items[i]).also{addViewInLayout(it,i-needed.first,LayoutParams(g.bookWidth,g.bookHeight),true)}
            }
            view.measure(exact(g.bookWidth),exact(g.bookHeight))
        }
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        for((i,v) in visible){
            val x=grid.left(i);val y=grid.bottom(i)
            v.layout(x,y-grid.bookHeight,x+grid.bookWidth,y)
        }
    }
    override fun onDraw(c:Canvas){
        val art=cache.cabinet(this)
        for(i in drawn)plank(c,art,width,i*grid.rowHeight,grid.rowHeight,i)
        for(v in visible.values)shadow(c,v,pen)
    }
}

internal class Cabinet(ctx:Context,private val cache:JacketCache,private val books:List<Entry>,
                       make:(Entry)->View,search:View,add:View,private var anchor:ShelfSpot,
                       private val remember:(ShelfSpot)->Unit):ViewGroup(ctx){
    private val shelves=Shelves(ctx,cache,books,make)
    private val scroller=ScrollView(ctx).apply{
        isVerticalScrollBarEnabled=false;overScrollMode=OVER_SCROLL_NEVER
        addView(shelves,FrameLayout.LayoutParams(MATCH,WRAP))
        setOnScrollChangeListener { _,_,y,_,_->
            shelves.display(y);anchor=shelves.grid.anchor(y);remember(anchor)
        }
    }
    private var side=0
    private var cap=0
    private var foot=0
    private var restore:Int?=null
    private val glass=Paint()
    init{
        setWillNotDraw(false);setBackgroundColor(hideGreen)
        addView(scroller);addView(search);addView(add)
        if(android.os.Build.VERSION.SDK_INT>=28)accessibilityPaneTitle="My Library"
    }
    override fun onMeasure(ws:Int,hs:Int){
        val w=MeasureSpec.getSize(ws);val h=MeasureSpec.getSize(hs)
        setMeasuredDimension(w,h)
        val scale=min(w,context.dp(478))
        side=max(1,(scale*43f/941).roundToInt())
        cap=max(context.dp(48),(scale*103f/941).roundToInt())
        foot=(scale*67f/941).roundToInt()
        val pw=max(1,w-2*side);val ph=max(1,h-cap-foot)
        if(pw!=scroller.measuredWidth || ph!=scroller.measuredHeight){
            val columns=max(3,(pw.toFloat()/context.dp(136)).roundToInt())
            shelves.grid=ShelfGrid(pw,ph,books.size,columns)
            restore=shelves.grid.offset(anchor)
            shelves.display(restore!!)
            shelves.requestLayout()
        }
        scroller.measure(exact(pw),exact(ph))
        for(i in 1..2)getChildAt(i).measure(exact(context.dp(48)),exact(cap))
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        scroller.layout(side,cap,side+scroller.measuredWidth,cap+scroller.measuredHeight)
        restore?.let{scroller.scrollTo(0,it);restore=null}
        for(i in 1..2){
            val key=getChildAt(i);val edge=side+context.dp(15)
            val x=if(i==1)edge else width-edge-key.measuredWidth
            key.layout(x,0,x+key.measuredWidth,cap)
        }
    }
    override fun onDraw(c:Canvas){
        val bmp=cache.cabinet(this)?:return
        val w=width;val h=height
        fun part(x:Int,y:Int,r:Int,b:Int,l:Int,t:Int,right:Int,bottom:Int){
            c.drawBitmap(bmp,Rect(x,y,r,b),Rect(l,t,right,bottom),woodPaint)
        }
        // The central emblem and the two gilt corners keep their proportions in landscape.
        val mid=w/2;val span=min(w/6,(cap*1.1f).roundToInt())
        val edge=side*5/2
        part(0,0,108,103,0,0,edge,cap)
        part(108,0,360,103,edge,0,mid-span,cap)
        part(360,0,581,103,mid-span,0,mid+span,cap)
        part(581,0,833,103,mid+span,0,w-edge,cap)
        part(833,0,941,103,w-edge,0,w,cap)
        part(0,103,43,1605,0,cap,side,h-foot)
        part(898,103,941,1605,w-side,cap,w,h-foot)
        part(0,1605,108,1672,0,h-foot,edge,h)
        part(108,1605,833,1672,edge,h-foot,w-edge,h)
        part(833,1605,941,1672,w-edge,h-foot,w,h)
    }
    override fun dispatchDraw(c:Canvas){
        super.dispatchDraw(c)
        c.save();c.clipRect(side,cap,width-side,height-foot)
        // Fixed reflections on the glass over the moving jackets.
        val d=min(width,height)*.42f
        if(d>0){
            for(i in 0..1){
                val x=if(i==0)side.toFloat() else width-side-d
                glass.shader=LinearGradient(x,cap.toFloat(),x+d,cap+d*.78f,
                    intArrayOf(0,0x12fff7ed,0,0,0x08ffffff,0),
                    floatArrayOf(0f,.14f,.21f,.24f,.29f,.35f),Shader.TileMode.CLAMP)
                c.drawPaint(glass)
            }
        }
        c.restore()
    }
}
