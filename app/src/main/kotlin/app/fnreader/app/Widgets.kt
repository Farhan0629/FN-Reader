package app.fnreader.app

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.*
import android.view.*
import android.widget.*
import kotlin.math.*

const val MATCH=-1
const val WRAP=-2
fun Context.dp(n:Int)=(resources.displayMetrics.density*n).roundToInt()
fun View.pad(x:Int,y:Int=x,r:Int=x,b:Int=y){setPadding(context.dp(x),context.dp(y),context.dp(r),context.dp(b))}
fun rounded(ctx:Context,color:Int,r:Int)=GradientDrawable().apply{setColor(color);cornerRadius=ctx.dp(r).toFloat()}
fun View.touch(action:()->Unit){
    val shape=background
    background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x30898a7b),shape,rounded(context,Color.WHITE,12))
    isFocusable=true
    setOnClickListener{action()}
}
fun Context.row(vertical:Boolean=false)=LinearLayout(this).apply{orientation=if(vertical)1 else 0;gravity=Gravity.CENTER_VERTICAL}
fun LinearLayout.put(v:View,w:Int=MATCH,h:Int=WRAP,weight:Float=0f,top:Int=0,left:Int=0){
    addView(v,LinearLayout.LayoutParams(if(w>0)context.dp(w)else w,if(h>0)context.dp(h)else h,weight).apply{topMargin=context.dp(top);leftMargin=context.dp(left)})
}
fun LinearLayout.gap(h:Int)=put(Space(context),if(orientation==0)h else 1,if(orientation==0)1 else h)
fun LinearLayout.fillGap()=put(Space(context),0,0,1f)
fun MainActivity.label(s:String,z:Int=15,color:Int=ink,face:Typeface=normal,center:Boolean=false)=TextView(this).apply{
    text=s;textSize=z.toFloat();setTextColor(color);typeface=face;includeFontPadding=false
    gravity=if(center) Gravity.CENTER else Gravity.CENTER_VERTICAL
}
fun MainActivity.btn(s:String,action:()->Unit)=label(s,16,cream,display,true).apply{background=Binding(context,Finish.BUTTON);pad(13,10);touch(action)}
fun MainActivity.small(s:String,action:()->Unit)=label(s,14,forest,bold,true).apply{pad(10,10);touch(action)}
fun MainActivity.tag(s:String)=label(s.uppercase(),11,rust,bold).apply{letterSpacing=.12f}

class Glyph(ctx:Context,val kind:String,val col:Int):View(ctx){
    val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=col;strokeWidth=1.8f;style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    override fun onDraw(c:Canvas){
        val d=context.resources.displayMetrics.density;c.translate(width/2f-12*d,height/2f-12*d);c.scale(d,d)
        fun l(x:Int,y:Int,a:Int,b:Int)=c.drawLine(x.toFloat(),y.toFloat(),a.toFloat(),b.toFloat(),pen)
        when(kind){
            "Complete"->{
                c.drawCircle(12f,12f,9f,pen)
                l(8,12,11,15);l(11,15,16,9)
            }
            "Undo"->{
                l(8,4,3,9);l(3,9,8,14);l(3,9,15,9)
                c.drawArc(10f,9f,20f,19f,-90f,180f,false,pen)
                l(15,19,10,19)
            }
            "Share"->{
                l(8,11,16,6);l(8,13,16,18)
                c.drawCircle(5.5f,12f,2.7f,pen);c.drawCircle(18.5f,5f,2.7f,pen);c.drawCircle(18.5f,19f,2.7f,pen)
            }
            "Search"->{c.drawCircle(10.5f,10.5f,6.7f,pen);l(16,16,21,21)}
            "Open book"->{l(12,4,12,20);l(4,12,20,12)}
            "Home"->{
                pen.strokeWidth=1.65f
                l(2,10,12,2);l(12,2,22,10);l(5,9,5,21);l(19,9,19,21)
                l(5,21,10,21);l(14,21,19,21);l(10,21,10,14);l(14,21,14,14);l(10,14,14,14)
            }
            "Library"->{
                pen.strokeWidth=1.55f
                for(x in listOf(2f,7f)){
                    c.drawRoundRect(x,4f,x+4f,21f,.65f,.65f,pen)
                    c.drawLine(x,8f,x+4f,8f,pen)
                    c.drawLine(x,18f,x+4f,18f,pen)
                }
                c.rotate(-16f,18f,21f)
                c.drawRoundRect(17f,5f,21f,21f,.65f,.65f,pen)
                l(17,16,21,16);l(17,18,21,18)
            }
            "Back"->{l(4,12,20,12);l(4,12,11,5);l(4,12,11,19)}
            "Close"->{l(5,5,19,19);l(5,19,19,5)}
            "Contents"->{for(y in listOf(5,12,19)){l(3,y,4,y);l(9,y,21,y)}}
            "Bookmark","Saved"->{
                if(kind=="Saved")pen.style=Paint.Style.FILL
                val p=Path();p.moveTo(6f,3f);p.lineTo(18f,3f);p.lineTo(18f,21f);p.lineTo(12f,17f);p.lineTo(6f,21f);p.close();c.drawPath(p,pen)
            }
            "More"->{pen.style=Paint.Style.FILL;for(y in listOf(5f,12f,19f))c.drawCircle(12f,y,1.8f,pen)}
            "Next"->{l(4,12,20,12);l(14,6,20,12);l(14,18,20,12)}
        }
    }
}
fun MainActivity.glyph(s:String,col:Int=forest,action:()->Unit)=Glyph(this,s,col).apply{contentDescription=s;touch(action)}
fun MainActivity.sheet(title:String,night:Boolean=false,create:(Dialog,LinearLayout)->Unit):Dialog{
    val dialog=Dialog(this,android.R.style.Theme_Material_Light_Dialog_NoActionBar)
    val finish=if(night)Finish.NIGHT else Finish.PARCHMENT
    val fg=if(night)cream else forest
    val body=row(true)
    body.pad(21,12,21,25)
    val bar=row()
    bar.put(label(title,23,fg,display),0,WRAP,1f)
    bar.put(glyph("Close",fg){dialog.dismiss()},44,44)
    body.put(bar);body.put(Ornament(this,tint=if(night)leafGold else bronze),MATCH,17);body.gap(5)
    create(dialog,body)
    val scroll=ScrollView(this).apply{addView(body);isFillViewport=false;background=Binding(context,finish)}
    dialog.setContentView(scroll)
    val win=dialog.window!!
    win.setBackgroundDrawable(ColorDrawable(0))
    win.setGravity(Gravity.BOTTOM)
    win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    win.setDimAmount(.46f)
    dialog.show()
    win.setLayout(min(resources.displayMetrics.widthPixels-dp(12),dp(560)),WRAP)
    return dialog
}
fun MainActivity.ask(title:String,detail:String,yes:String,act:()->Unit){
    sheet(title){dialog,box->
        box.put(label(detail,15,muted).apply{setLineSpacing(0f,1.15f)})
        box.put(btn(yes){dialog.dismiss();act()},MATCH,48,top=21)
        box.put(small("Cancel"){dialog.dismiss()},MATCH,44,top=3)
    }
}
