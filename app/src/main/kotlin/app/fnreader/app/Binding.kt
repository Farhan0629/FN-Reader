package app.fnreader.app

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.*

val hideGreen=0xff0d2723.toInt()
val leafGold=0xffdfbd7a.toInt()
val vellum=0xfff6ebd2.toInt()
val bronze=0xff98672e.toInt()
val foil=0xffba9559.toInt()

// The texture is generated once. All of the gold tooling is resolution independent.
private val grain by lazy {
    val r=java.util.Random(8123)
    val dots=IntArray(160*160) {
        val k=r.nextInt(37)-18
        if(k>0)Color.argb(k/2,248,228,177) else Color.argb(-k*2,8,4,0)
    }
    Bitmap.createBitmap(dots,160,160,Bitmap.Config.ARGB_8888)
}

enum class Finish { HIDE, HEADER, PARCHMENT, NIGHT, BUTTON, GILT, KEY, PANEL, DARK_PANEL }

class Binding(context:Context,val kind:Finish):Drawable(){
    private val d=context.resources.displayMetrics.density
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val speckle=BitmapShader(grain,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
    private var light:Shader?=null
    override fun onBoundsChange(bounds:Rect){
        val w=bounds.width().toFloat().coerceAtLeast(1f)
        val h=bounds.height().toFloat().coerceAtLeast(1f)
        val c=when(kind){
            Finish.PARCHMENT,Finish.PANEL->intArrayOf(0xfffbf3df.toInt(),cream,0xfff2e6cd.toInt())
            Finish.NIGHT,Finish.DARK_PANEL->intArrayOf(0xff243632.toInt(),0xff1d2926.toInt(),0xff17221f.toInt())
            Finish.GILT->intArrayOf(0xffbc8d48.toInt(),0xfff4d99d.toInt(),0xffdab372.toInt(),0xffedcb8d.toInt(),0xffbc8c43.toInt())
            Finish.KEY,Finish.BUTTON->intArrayOf(0xff264b40.toInt(),0xff193b33.toInt(),0xff102e29.toInt())
            else->intArrayOf(0xff21483e.toInt(),0xff13362f.toInt(),hideGreen)
        }
        light=if(kind==Finish.HIDE || kind==Finish.HEADER)
            RadialGradient(w*.5f,h*.22f,max(w*.86f,h*.85f),c,null,Shader.TileMode.CLAMP)
        else LinearGradient(0f,0f,if(kind==Finish.GILT)w else 0f,h,c,null,Shader.TileMode.CLAMP)
    }
    override fun draw(canvas:Canvas){
        val w=bounds.width().toFloat();val h=bounds.height().toFloat()
        canvas.save();canvas.translate(bounds.left.toFloat(),bounds.top.toFloat())
        val r=when(kind){
            Finish.BUTTON,Finish.KEY,Finish.GILT->6*d
            Finish.NIGHT,Finish.PARCHMENT->11*d
            else->0f
        }
        pen.style=Paint.Style.FILL;pen.alpha=255;pen.shader=light
        canvas.drawRoundRect(0f,0f,w,h,r,r,pen)
        pen.shader=speckle
        pen.alpha=when(kind){
            Finish.HIDE,Finish.HEADER->245
            Finish.BUTTON,Finish.KEY->160
            else->66
        }
        canvas.drawRoundRect(0f,0f,w,h,r,r,pen)
        pen.shader=null;pen.style=Paint.Style.STROKE
        fun border(inset:Float,col:Int,weight:Float){
            val a=inset*d
            pen.color=col;pen.strokeWidth=weight*d
            canvas.drawRoundRect(a,a,w-a,h-a,(r-a).coerceAtLeast(1f),(r-a).coerceAtLeast(1f),pen)
        }
        when(kind){
            Finish.GILT,Finish.BUTTON,Finish.KEY->{
                border(.6f,if(kind==Finish.GILT)0xffffe1a0.toInt() else foil,1f)
                if(kind!=Finish.KEY)border(3.1f,if(kind==Finish.GILT)0xff8c632b.toInt() else 0x75e3c27c,.64f)
            }
            Finish.PARCHMENT,Finish.NIGHT->{
                border(.7f,foil,1f);border(4f,0x779d7538,.7f)
            }
            Finish.PANEL,Finish.DARK_PANEL,Finish.HEADER->{
                val y=if(kind==Finish.HEADER)h-d else d
                val dir=if(kind==Finish.HEADER)-1 else 1
                pen.color=foil;pen.strokeWidth=d
                canvas.drawLine(0f,y,w,y,pen);pen.strokeWidth=.4f*d
                canvas.drawLine(0f,y+dir*2.5f*d,w,y+dir*2.5f*d,pen)
            }
            Finish.HIDE->{
                border(6f,0x88b49359.toInt(),.64f)
                border(9f,0x46cead70,.44f)
                pen.strokeWidth=.8f*d;pen.color=foil
                for(i in 0..3){
                    canvas.save()
                    val right=(i and 1)>0;val bottom=i>1
                    canvas.translate(if(right)w else 0f,if(bottom)h else 0f)
                    canvas.scale(if(right)-d else d,if(bottom)-d else d)
                    pen.strokeWidth=.8f
                    val corner=Path().apply{
                        moveTo(6f,39f);quadTo(7f,14f,32f,12f)
                        moveTo(39f,6f);quadTo(14f,7f,12f,32f)
                        moveTo(11f,11f);quadTo(21f,12f,17f,17f);quadTo(12f,21f,11f,11f)
                    }
                    canvas.drawPath(corner,pen);canvas.drawCircle(9f,9f,1.7f,pen)
                    canvas.restore()
                }
            }
        }
        canvas.restore()
    }
    override fun setAlpha(alpha:Int){}
    override fun setColorFilter(filter:ColorFilter?){}
    @Deprecated("Deprecated in Java")
    override fun getOpacity()=PixelFormat.TRANSLUCENT
}

// An engraved open book with laurel branches. Also used as a cover stamp.
fun bookStamp(c:Canvas,x:Float,y:Float,scale:Float,tint:Int){
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=tint;style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    c.save();c.translate(x,y);c.scale(scale,scale)
    for(side in listOf(-1f,1f)){
        c.save();c.scale(side,1f)
        p.strokeWidth=1.24f
        val page=Path().apply{
            moveTo(0f,10f);lineTo(0f,-3f);quadTo(5f,-8f,15f,-8f)
            lineTo(15f,5f);quadTo(6f,5f,0f,10f)
            moveTo(2f,11f);quadTo(8f,7f,18f,8f);lineTo(18f,-5f)
        }
        c.drawPath(page,p)
        p.strokeWidth=.8f
        for(i in 0..2)c.drawPath(Path().apply{
            moveTo(3f,-2f+i*3);quadTo(7f,-4f+i*3,12f,-4.5f+i*3)
        },p)
        c.drawPath(Path().apply{moveTo(11f,13f);quadTo(33f,14f,42f,-4f)},p)
        for(i in 0..4){
            val t=.25f+i*.16f
            val a=11f+44*t-13*t*t;val b=13f+2*t-19*t*t
            c.save();c.translate(a,b);c.rotate(atan2(2f-38*t,44-26*t)*57.29578f)
            p.style=Paint.Style.FILL
            for(j in listOf(-1,1)){
                c.save();c.rotate(j*37f)
                c.drawPath(Path().apply{moveTo(0f,0f);quadTo(3f,-2.6f,6.7f,0f);quadTo(3f,1.7f,0f,0f)},p)
                c.restore()
            }
            p.style=Paint.Style.STROKE;c.restore()
        }
        for(i in 1..3){
            val angle=i*.225f
            val len=if(i==2)21f else 18f
            c.drawLine(12*sin(angle),6f-12*cos(angle),len*sin(angle),6f-len*cos(angle),p)
        }
        c.restore()
    }
    p.style=Paint.Style.FILL
    c.drawPath(Path().apply{
        moveTo(0f,-19f);lineTo(1f,-13f);lineTo(3f,-12f);lineTo(1f,-11f)
        lineTo(0f,-7f);lineTo(-1f,-11f);lineTo(-3f,-12f);lineTo(-1f,-13f);close()
    },p)
    c.restore()
}

class Ornament(ctx:Context,val crest:Boolean=false,val tint:Int=leafGold,val progress:Float?=null):View(ctx){
    private val d=resources.displayMetrics.density
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c:Canvas){
        val mid=width*.5f;val y=height*.5f
        if(crest){bookStamp(c,mid,y+d,min(width/100f,height/37f),tint);return}
        p.color=tint
        fun diamond(x:Float,r:Float){
            c.save();c.rotate(45f,x,y);c.drawRect(x-r,y-r,x+r,y+r,p);c.restore()
        }
        if(progress!=null){
            val at=3*d+(width-6*d)*progress.coerceIn(0f,1f)
            p.strokeWidth=2*d;p.alpha=55;c.drawLine(0f,y,width.toFloat(),y,p)
            p.color=tint;c.drawLine(0f,y,at,y,p);diamond(at,2.8f*d)
        }else{
            diamond(mid,2.5f*d);p.strokeWidth=.7f*d
            for(dir in listOf(-1,1)){
                diamond(mid+dir*9*d,1.2f*d)
                p.alpha=164;c.drawLine(mid+dir*14*d,y,mid+dir*mid,y,p);p.color=tint
            }
        }
    }
}
