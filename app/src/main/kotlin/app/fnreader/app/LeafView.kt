package app.fnreader.app

import android.animation.*
import android.graphics.*
import android.view.*
import android.view.animation.DecelerateInterpolator
import kotlin.math.*

/** A page fold reflects the paper across the perpendicular bisector of the finger and corner. */
class LeafView(val reader:Reader):View(reader.host){
    var sheet:Sheet?=null
    var next:Sheet?=null
    var prev:Sheet?=null
    var detail:Bitmap?=null
    var zoom=reader.book.zoom
    var selection:Pair<Int,Int>?=null
    var query:Pair<Int,Int>?=null
    private var turnDir=0
    private var fraction=0f
    private var lift=0f
    private var fromTop=false
    private var motion:ValueAnimator?=null
    private val color=Paint(Paint.ANTI_ALIAS_FLAG)
    private val img=Paint(Paint.FILTER_BITMAP_FLAG)
    private val d=resources.displayMetrics.density
    private var downX=0f;private var downY=0f;private var lastX=0f;private var lastY=0f
    private var moved=false;private var multi=false;private var held=false;private var selecting=false
    private var initial:Word?=null
    private var gesture=0
    private var released=false
    private var anchorX=0f;private var anchorY=0f
    private var startTime=0L
    init{
        isFocusable=true
        contentDescription="Reading page. Tap the centre for controls."
        setOnClickListener{reader.toggle()}
    }
    fun zoomMatrix():Matrix=Matrix().apply{
        setScale(zoom.scale,zoom.scale)
        postTranslate(width*(.5f-zoom.x*zoom.scale),height*(.5f-zoom.y*zoom.scale))
    }
    private fun adjust(z:Float,x:Float,y:Float){
        val s=z.coerceIn(1f,5f);val low=.5f/s
        zoom=Zoom(s,x.coerceIn(low,1f-low),y.coerceIn(low,1f-low))
        detail=null;invalidate()
    }
    private var resize=1f
    private val hint=Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;textSize=16*d}
    private fun sizeTarget()=(reader.book.style.size*resize).roundToInt().coerceIn(13,34)
    private val pinch=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(det:ScaleGestureDetector):Boolean {
            val s=sheet?:return true
            val factor=det.scaleFactor
            if(!factor.isFinite() || factor<=0f)return true
            if(s.area==null){
                val size=reader.book.style.size.toFloat()
                resize=(resize*factor).coerceIn(13f/size,34f/size)
                invalidate();return true
            }
            val total=zoom.scale*resize*factor
            resize=if(s.mode==FIT)total.coerceIn(s.minWidth/s.fitWidth,1f/s.fitWidth) else 1f
            val z=(total/resize).coerceIn(1f,5f)
            val k=1f/zoom.scale-1f/z
            adjust(z,zoom.x+(det.focusX/width-.5f)*k,zoom.y+(det.focusY/height-.5f)*k)
            return true
        }
    }).apply{isQuickScaleEnabled=false}
    fun stepZoom(delta:Float){
        adjust(zoom.scale+delta,zoom.x,zoom.y)
        reader.zoomChanged()
    }
    fun resetZoom(){adjust(1f,.5f,.5f);reader.zoomChanged()}
    private val hold=Runnable{
        if(!moved && !multi && !reader.controls && sheet!=null){
            held=true
            val current=sheet!!
            val id=gesture
            reader.textFor(current){s->
                if(id!=gesture || multi || moved || (!held && !released) || sheet?.pos!=s.pos || !reader.host.foreground)return@textFor
                val w=nearest(s,downX,downY)
                if(w==null){if(s.boxes.isEmpty())reader.host.msg("No selectable text. Type a word under Search → Dictionary.");return@textFor}
                initial=w;selection=w.start to w.end;selecting=true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);invalidate()
                if(released){selecting=false;reader.selectionMenu()}
            }
        }
    }
    private fun nearest(s:Sheet,touchX:Float,touchY:Float):Word?{
        val z=zoom.scale
        val x=if(z>1f)(touchX-width*.5f)/z+width*zoom.x else touchX
        val y=if(z>1f)(touchY-height*.5f)/z+height*zoom.y else touchY
        val p=s.boxes.minByOrNull{w->val r=w.rect
            abs(x.coerceIn(r.left,r.right)-x)+abs(y-r.centerY())*1.8f}?:return null
        return p.takeIf{abs(it.rect.centerY()-y)<max(26*d,it.rect.height()*1.3f)}
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        val page=sheet?:return true
        if(motion!=null)return true
        pinch.onTouchEvent(e)
        val x=e.x;val y=e.y
        when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{
                gesture++;released=false
                resize=1f;downX=x;downY=y;lastX=x;lastY=y;startTime=e.eventTime
                moved=false;multi=false;held=false;selecting=false;initial=null
                postDelayed(hold,410)
            }
            MotionEvent.ACTION_POINTER_DOWN->{
                removeCallbacks(hold);multi=true;held=false;selecting=false;selection=null;turnDir=0;invalidate()
            }
            MotionEvent.ACTION_MOVE->{
                if(multi)return true
                if(selecting){
                    val a=initial!!;val b=nearest(page,x,y)?:return true
                    selection=min(a.start,b.start) to max(a.end,b.end);invalidate();return true
                }
                val dx=x-downX;val dy=y-downY
                if(!moved && hypot(dx,dy)>8*d){moved=true;removeCallbacks(hold)}
                if(!moved)return true
                if(zoom.scale>1f){
                    adjust(zoom.scale,zoom.x-(x-lastX)/(width*zoom.scale),zoom.y-(y-lastY)/(height*zoom.scale))
                }else if(!reader.controls && abs(dx)>abs(dy)*.55f){
                    if(turnDir==0){turnDir=if(dx<0)1 else -1;fromTop=downY<height*.45f}
                    fraction=(-dx*turnDir/width).coerceIn(0f,1f)
                    lift=(if(fromTop)y else height-y).coerceIn(0f,height*.44f)
                    invalidate()
                }
                lastX=x;lastY=y
            }
            MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP->{
                removeCallbacks(hold)
                val cancel=e.actionMasked==MotionEvent.ACTION_CANCEL
                val wasHeld=held
                released=held && !cancel && !multi && !moved && !selecting
                held=false
                if(selecting){
                    selecting=false
                    if(!cancel)reader.selectionMenu()else{selection=null;invalidate()}
                }else if(multi){
                    val newSize=sizeTarget()
                    val target=page.fitWidth*resize
                    val changed=abs(resize-1f)>.001f
                    resize=1f;invalidate()
                    if(!cancel && changed && page.area==null)reader.resizeText(newSize)
                    else if(!cancel && changed && page.mode==FIT){
                        val setting=if(target<=page.minWidth+.001f)-1 else (target*100).roundToInt().coerceIn(1,100)
                        reader.setFit(setting,zoom.scale>1f)
                    }else reader.zoomChanged()
                }else if(moved && zoom.scale>1f)reader.zoomChanged()
                else if(turnDir!=0){
                    val commit=!cancel && (fraction>.23f || (fraction>.065f && e.eventTime-startTime<330))
                    val dir=turnDir
                    if(commit && neighbor(dir)==null){turnDir=0;reader.turn(dir)}else settle(dir,commit)
                }else if(!moved && !wasHeld && !cancel){
                    if(zoom.scale>1f){
                        if(e.eventTime-tapTime<295){removeCallbacks(delayedTap);resetZoom();tapTime=0L}
                        else{tapTime=e.eventTime;postDelayed(delayedTap,300)}
                    }else if(reader.controls || x in width*.30f..width*.70f)performClick()
                    else reader.turn(if(x<width/2f)-1 else 1)
                }
            }
        }
        return true
    }
    private var tapTime=0L
    private val delayedTap=Runnable{performClick()}
    fun neighbor(dir:Int)=if(dir==1)next else prev
    fun turning()=motion!=null || turnDir!=0
    fun clearMotion(){
        motion?.removeAllListeners();motion?.cancel();motion=null;turnDir=0;fraction=0f
        gesture++;held=false;released=false;selecting=false
        removeCallbacks(hold);removeCallbacks(delayedTap)
    }
    fun auto(dir:Int){
        if(motion!=null)return
        turnDir=dir;fromTop=false;lift=height*.19f;fraction=.001f
        settle(dir,true)
    }
    private fun settle(dir:Int,commit:Boolean){
        val target=neighbor(dir)
        if(target==null || !reader.book.style.curl){
            turnDir=0;fraction=0f
            if(commit && target!=null)reader.finishTurn(target,dir) else reader.watchPage()
            invalidate();return
        }
        val start=fraction;val end=if(commit)1f else 0f
        motion=ValueAnimator.ofFloat(start,end).apply{
            duration=(95+170*abs(start-end)).toLong()
            interpolator=DecelerateInterpolator(1.1f)
            addUpdateListener{fraction=it.animatedValue as Float;invalidate()}
            addListener(object:AnimatorListenerAdapter(){
                override fun onAnimationEnd(anim:Animator){
                    motion=null;turnDir=0;fraction=0f
                    if(commit)reader.finishTurn(target,dir) else reader.watchPage()
                    invalidate()
                }
            })
            start()
        }
    }
    private fun page(c:Canvas,s:Sheet,detail:Bitmap?=null){
        if(detail==null)c.drawBitmap(s.bitmap,0f,0f,img)
        for(m in reader.book.marks)if(m.end>=0 && m.loc.page==s.pos.page)mark(c,s,s.body.resolve(m.loc).offset,if(m.loc.legacy)s.body.remap(m.end) else m.end,0x77ffc130)
        if(s===sheet){
            query?.let{mark(c,s,it.first,it.second,0x7774c2f3)}
            selection?.let{mark(c,s,it.first,it.second,0x887ad3a2.toInt())}
        }
    }
    private fun mark(c:Canvas,s:Sheet,a:Int,b:Int,tint:Int){
        color.shader=null;color.color=tint
        for(w in s.boxes)if(w.start<b && w.end>a)c.drawRoundRect(w.rect,3f,3f,color)
    }
    override fun onDraw(c:Canvas){
        val a=sheet?:return
        if(multi && abs(resize-1f)>.001f){
            c.save()
            if(a.area!=null){
                c.concat(zoomMatrix())
                c.scale(resize,resize,width/2f,height/2f)
            }
            page(c,a);c.restore()
            val label=if(a.area==null)"Text  "+sizeTarget() else
                if(resize*a.fitWidth<=a.minWidth+.001f)"Full page" else
                    (100*resize*a.fitWidth*zoom.scale).roundToInt().toString()+"% width"
            hint.color=forest
            c.drawRoundRect(width*.5f-68*d,20*d,width*.5f+68*d,62*d,22*d,22*d,hint)
            hint.color=cream;c.drawText(label,width*.5f,47*d,hint)
            return
        }
        val b=neighbor(turnDir)
        if(zoom.scale>1f){
            val fine=detail
            if(fine!=null)c.drawBitmap(fine,0f,0f,img)
            c.save();c.concat(zoomMatrix());page(c,a,fine);c.restore();return
        }
        if(turnDir==0 || fraction<.001f || b==null || !reader.book.style.curl){page(c,a);return}
        page(c,b)
        val w=width.toFloat();val h=height.toFloat()
        val f=fraction
        val cx=if(turnDir==1)w else 0f;val cy=if(fromTop)0f else h
        val dx=turnDir*2*w*f
        val dy=(if(fromTop)-1 else 1)*lift*sin(Math.PI*f).toFloat()*.55f
        val len=hypot(dx,dy).coerceAtLeast(.1f)
        val nx=dx/len;val ny=dy/len
        val mx=cx-dx*.5f;val my=cy-dy*.5f
        val radius=w+h
        val clip=Path()
        fun point(x:Float,y:Float,start:Boolean=false){
            val tx=mx+x*nx-y*ny;val ty=my+x*ny+y*nx
            if(start)clip.moveTo(tx,ty)else clip.lineTo(tx,ty)
        }
        point(0f,-radius,true);point(0f,radius);point(-2*radius,radius);point(-2*radius,-radius);clip.close()
        val shadow=55*d*min(1f,6*f)
        color.color=Color.WHITE
        color.shader=LinearGradient(mx,my,mx+nx*shadow,my+ny*shadow,0x48342212,0,Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,color)
        c.save();c.clipPath(clip);page(c,a)
        val m=Matrix()
        val k=2f*(nx*mx+ny*my)
        m.setValues(floatArrayOf(1f-2*nx*nx,-2*nx*ny,k*nx,-2*nx*ny,1f-2*ny*ny,k*ny,0f,0f,1f))
        val back=Path();back.addRect(0f,0f,w,h,Path.Direction.CW);back.transform(m)
        c.save();c.translate(-nx*6*d,-ny*6*d);color.shader=null;color.color=0x253b2618;c.drawPath(back,color);c.restore()
        c.clipPath(back)
        c.drawColor(papers[reader.book.style.theme])
        img.alpha=24;c.drawBitmap(a.bitmap,m,img);img.alpha=255
        val roll=min(95*d,len*.48f).coerceAtLeast(1f)
        color.color=Color.WHITE
        color.shader=LinearGradient(mx,my,mx-nx*roll,my-ny*roll,intArrayOf(0x22ffffff,0x593b2915,0x16392713,0x07ffffff,0x00ffffff),floatArrayOf(0f,.08f,.46f,.85f,1f),Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,color);color.shader=null;c.restore()
    }
}
