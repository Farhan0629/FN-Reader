package app.fnreader.app

import android.app.*
import android.os.*
import android.graphics.*
import android.view.*
import android.widget.*
import android.content.*
import android.text.*
import android.view.inputmethod.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

@Suppress("DEPRECATION")
class Reader(val host:MainActivity,val book:Entry,val source:Source){
    val container=FrameLayout(host)
    private val engine=Pages(host,source,book)
    private val leaf=LeafView(this)
    private val spin=ProgressBar(host)
    private val overlay=host.row(true)
    private val backChip=host.small("Back"){goBack()}
    private val ui=Handler(Looper.getMainLooper())
    private var origin:Spot?=null
    private var lastSpec:Spec?=null
    private var anchor=book.loc
    @Volatile private var generation=0
    @Volatile private var dead=false
    private var lookup:Lookup?=null
    private fun define(text:String=""){
        if(dead)return
        lookup?.close()
        lookup=Lookup(host,night){if(!dead)immersive()}.also{it.show(text)}
    }
    private var pending=false
    private var pendingZoom=0
    private var warned=false
    private var match:Pair<Int,Int>?=null
    var controls=false
        private set
    val d get()=host.resources.displayMetrics.density
    val night get()=book.style.theme==NIGHT
    val fg get()=if(night)vellum else forest
    val bg get()=if(night)0xff1a2926.toInt() else cream
    val sub get()=if(night)0xffd5cbb2.toInt() else muted
    private val token=bookToken(book.uri.ifBlank{book.id})
    private var ribbon:View?=null
    private val clearRibbon=Runnable{ ribbon?.let{container.removeView(it)};ribbon=null }
    private val readPage=Runnable{credit()}
    private var watchDay=0L
    private var watched:String?=null
    private fun eligible():String?{
        if(dead||pending||controls||!host.foreground||!host.hasWindowFocus()||
            !leaf.isShown||leaf.windowVisibility!=View.VISIBLE||leaf.turning())return null
        val s=leaf.sheet?:return null
        return readingKey(token,s.pos.page,book.epub,s.pos.offset)
    }
    fun watchPage(){
        ui.removeCallbacks(readPage)
        watched=eligible()?:return
        watchDay=localDay()
        if(!host.streaks.counted(watched!!,watchDay))ui.postDelayed(readPage,DWELL_MS)
    }
    private fun credit(){
        val key=eligible()?:return
        if(key!=watched||watchDay!=localDay()){watchPage();return}
        val reward=host.streaks.visit(key,watchDay)?:return
        if(!host.streaks.celebrate)return
        val line=host.streaks.message(reward)
        if(reward.special!=null){
            host.sheet("Daily goal reached",night){dialog,body->
                body.put(host.artwork().award(reward,line,true,true))
                body.put(host.btn("Keep reading"){dialog.dismiss()},MATCH,49,top=12)
            }
        }else{
            clearRibbon.run()
            val card=host.artwork().award(reward,line,false,false)
            val banner=ScrollView(host).apply{addView(card)}
            card.touch{clearRibbon.run();host.streakSheet(night)}
            card.contentDescription="${reward.dayLabel} of reading. $line. Tap for progress."
            val width=min(host.dp(402),container.width-host.dp(20))
            banner.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(container.height*2/3,View.MeasureSpec.AT_MOST))
            container.addView(banner,FrameLayout.LayoutParams(width,banner.measuredHeight,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply{topMargin=host.dp(12)})
            ribbon=banner
            banner.translationY=-banner.measuredHeight.toFloat()
            banner.animate().translationY(0f).setDuration(340).start()
            card.announceForAccessibility(card.contentDescription)
            ui.postDelayed(clearRibbon,5500)
        }
    }
    fun refreshDay(){
        if(controls)toolbar()
        clearRibbon.run()
        watchPage()
    }
    private fun spec()=Spec(leaf.width,leaf.height,d,book.style)
    fun start()=with(host){
        container.setBackgroundColor(papers[book.style.theme])
        container.addView(leaf,MATCH,MATCH)
        container.addView(spin,FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER))
        overlay.visibility=View.GONE
        container.addView(overlay,MATCH,MATCH)
        backChip.visibility=View.GONE
        backChip.background=Binding(host,Finish.PARCHMENT)
        container.addView(backChip,FrameLayout.LayoutParams(WRAP,dp(44),Gravity.BOTTOM or Gravity.START).apply{leftMargin=dp(14);bottomMargin=dp(34)})
        leaf.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->
            if(!dead && leaf.width>dp(100)&&leaf.height>dp(130) && (lastSpec?.w!=leaf.width || lastSpec?.h!=leaf.height)){
                load(anchor,lastSpec==null)
                if(controls)toolbar()
            }
        }
        immersive();brightness()
        if(!getSharedPreferences("prefs",0).getBoolean("tips",false)){
            getSharedPreferences("prefs",0).edit().putBoolean("tips",true).apply()
            msg("Tap the centre for controls. Tap either side to turn.")
        }
    }
    fun immersive(){
        host.window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        host.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    private fun brightness(){host.window.attributes=host.window.attributes.apply{screenBrightness=if(book.style.brightness==0)-1f else max(.025f,book.style.brightness/100f)}}
    fun save(){if(!dead){book.zoom=leaf.zoom;book.save(host)}}
    fun dispose(){
        if(dead)return
        save();dead=true;lookup?.close();generation++;ui.removeCallbacksAndMessages(null);leaf.clearMotion()
        host.worker.execute{source.close()}
    }
    private fun load(spot:Spot,keepZoom:Boolean=false){
        if(dead || spot.page !in 0 until source.total || leaf.width<2)return
        anchor=spot
        leaf.clearMotion()
        val sp=spec();lastSpec=sp;val g=++generation
        pending=true;watchPage();leaf.next=null;leaf.prev=null
        ui.postDelayed({if(pending&&g==generation)spin.visibility=View.VISIBLE},220)
        val need=book.marks.any{it.end>=0 && it.loc.page==spot.page}||match!=null
        host.worker.execute{
            if(g!=generation)return@execute
            val result=runCatching{engine.render(sp,spot,need)}
            ui.post{
                if(g!=generation)return@post
                pending=false;spin.visibility=View.GONE
                val target=result.getOrNull()
                if(target==null){
                    android.util.Log.e("FNReader","Page rendering failed",result.exceptionOrNull())
                    if(sp.style.mode==BOOK && !book.epub){book.style=book.style.copy(mode=FIT);host.msg("Using Fit for this page.");load(spot)}
                    else{host.msg("This page could not be displayed.");if(!controls)toggle()}
                    return@post
                }
                if(!keepZoom || target.area==null)leaf.zoom=Zoom()
                if(spot.offset<0 || spot.y<0)anchor=target.pos else anchor=target.body.resolve(spot)
                present(target)
                if(leaf.zoom.scale>1f)zoomChanged()
            }
        }
    }
    // Resolve 1.4 offsets only after this page has been extracted, on the UI thread.
    private fun updateMarks(s:Sheet){
        if(s.body.oldOffsets==null)return
        for(i in book.marks.indices){
            val m=book.marks[i]
            if(m.loc.page==s.pos.page && m.loc.legacy)
                book.marks[i]=m.copy(loc=s.body.resolve(m.loc),end=s.body.remap(m.end))
        }
    }
    private fun present(target:Sheet){
        updateMarks(target)
        leaf.sheet=target;leaf.detail=null;leaf.selection=null;leaf.query=match;match=null
        book.loc=target.pos
        leaf.contentDescription=book.title+", "+book.label()+". Tap the centre for controls."
        leaf.invalidate();save();watchPage()
        if(controls)toolbar()
        if(target.fallback && !warned){warned=true;host.msg("Keeping this page in Fit to preserve the layout.")}
        prepare(1);prepare(-1)
    }
    private fun prepare(dir:Int){
        val s=leaf.sheet?:return
        if(leaf.neighbor(dir)!=null)return
        val where=(if(dir>0)s.after else s.before)?:return
        val g=generation;val sp=lastSpec?:return
        val need=book.marks.any{it.loc.page==where.page && it.end>=0}
        host.worker.execute{
            if(g!=generation)return@execute
            val t=runCatching{engine.render(sp,where,need)}.getOrNull()?:return@execute
            ui.post{
                if(g==generation && leaf.sheet===s){
                    if(dir==1)leaf.next=t else leaf.prev=t
                    leaf.invalidate()
                }
            }
        }
    }
    fun turn(dir:Int){
        if(pending||dead)return
        if(controls){toggle();return}
        val current=leaf.sheet?:return
        val pos=if(dir>0)current.after else current.before
        if(pos==null){host.msg(if(dir>0)"End of book" else "First page");return}
        if(leaf.neighbor(dir)!=null)leaf.auto(dir)else load(pos)
    }
    fun finishTurn(t:Sheet,dir:Int){
        if(dead || pending)return
        generation++
        if(dir==1){leaf.prev=leaf.sheet;leaf.next=null}else{leaf.next=leaf.sheet;leaf.prev=null}
        anchor=t.pos;leaf.zoom=Zoom();present(t)
    }
    fun zoomChanged(){
        val n=++pendingZoom;save()
        val s=leaf.sheet?:return
        val sp=lastSpec?:return
        if(leaf.zoom.scale<=1f || s.area==null)return
        val matrix=leaf.zoomMatrix()
        host.worker.execute{
            val detail=runCatching{engine.zoomed(s,sp,matrix)}.getOrNull()
            ui.post{if(!dead && n==pendingZoom && leaf.sheet===s){leaf.detail=detail;leaf.invalidate()}}
        }
    }
    fun textFor(s:Sheet,done:(Sheet)->Unit){
        if(s.area==null || s.boxes.isNotEmpty()){done(s);return}
        host.worker.execute{
            val result=runCatching{engine.attachText(s)}.getOrDefault(s)
            ui.post{
                if(!dead && leaf.sheet===s){
                    updateMarks(result);leaf.sheet=result;done(result)
                    prepare(1);prepare(-1)
                }
            }
        }
    }
    fun selectionMenu()=with(host){
        val s=leaf.sheet?:return@with
        val sel=leaf.selection?:return@with
        val excerpt=s.body.text.substring(sel.first,sel.second)
        val note=book.marks.firstOrNull{it.loc.page==book.loc.page && it.end>sel.first && it.loc.offset<sel.second}
        val dialog=sheet("Selected text",night){dialog,v->
            v.put(label(excerpt.take(320),17,fg,display),top=5)
            val term=lookupText(excerpt)
            if(term.isNotEmpty() && term.length<=160){
                v.put(btn("Look Up"){dialog.dismiss();define(term)},MATCH,48,top=14)
            }
            v.put(btn(if(note==null)"Highlight" else "Remove highlight"){
                if(note!=null)book.marks.remove(note)
                else book.marks.add(Mark(Spot(book.loc.page,sel.first,if(s.mode==BOOK)0f else book.loc.y),excerpt.take(180),sel.second))
                save();dialog.dismiss()
            },MATCH,48,top=6)
            v.put(label("Copy",15,fg,bold,true).apply{touch{
                (getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("Text",excerpt))
                dialog.dismiss()
            }},MATCH,48)
        }
        dialog.setOnDismissListener{leaf.selection=null;leaf.invalidate();immersive()}
    }
    fun back():Boolean{
        if(controls){toggle();return true}
        if(leaf.zoom.scale>1f){leaf.resetZoom();return true}
        if(origin!=null){goBack();return true}
        return false
    }
    private fun jump(loc:Spot,hit:Pair<Int,Int>?=null){
        if(loc.page !in 0 until book.total)return
        if(origin==null)origin=book.loc
        backChip.text="↶   Back to "+(origin!!.page+1)
        if(controls)toggle()
        backChip.visibility=View.VISIBLE
        backChip.setOnLongClickListener{origin=null;backChip.visibility=View.GONE;true}
        ui.removeCallbacks(hideChip);ui.postDelayed(hideChip,7000)
        match=hit
        load(loc)
    }
    private val hideChip=Runnable{backChip.visibility=View.GONE}
    private fun goBack(){
        val old=origin?:return
        origin=null;backChip.visibility=View.GONE;if(controls)toggle();load(old)
    }
    fun toggle(){
        controls=!controls
        clearRibbon.run()
        watchPage()
        if(controls){toolbar();backChip.visibility=View.GONE}
        overlay.visibility=if(controls)View.VISIBLE else View.GONE
        immersive()
    }
    fun resizeText(size:Int){
        change(book.style.copy(size=size.coerceIn(13,34)))
    }
    fun setFit(value:Int,keepZoom:Boolean=false){
        val st=book.style
        if(!keepZoom && leaf.zoom.scale>1f)leaf.resetZoom()
        change(if(leaf.width>leaf.height)st.copy(wideFit=value) else st.copy(tallFit=value),keepZoom)
    }
    private fun choiceFace()=Binding(host,if(night)Finish.GILT else Finish.BUTTON)
    private fun toolbar():Unit=with(host){
        overlay.removeAllViews()
        val wide=leaf.width>leaf.height
        val top=row();top.background=Binding(host,Finish.HEADER)
        top.pad(5,if(wide)1 else 10,5,if(wide)2 else 8)
        top.put(glyph("Home",leafGold){shelf(false)}.apply{tooltipText="Home"},46,46)
        val heading=row(true).apply{pad(4,0);gravity=Gravity.CENTER}
        heading.put(label(book.title,if(wide)16 else 18,cream,display).apply{
            maxLines=1;ellipsize=TextUtils.TruncateAt.END
        })
        if(!wide && book.author.isNotBlank())heading.put(label(book.author,12,leafGold,normal).apply{
            maxLines=1;ellipsize=TextUtils.TruncateAt.END
        },top=2)
        top.put(heading,0,WRAP,1f)
        top.put(glyph("Share",leafGold){share(book)}.apply{tooltipText="Share book"},46,46)
        top.put(glyph("Library",leafGold){shelf(true)}.apply{tooltipText="My Library"},46,46)
        overlay.put(top)
        val space=FrameLayout(host).apply{setOnClickListener{toggle()}}
        if(origin!=null)space.addView(label("↶  Back to "+(origin!!.page+1),14,forest,bold,true).apply{
            background=Binding(host,Finish.PARCHMENT);pad(16,10);touch{goBack()}
        },FrameLayout.LayoutParams(WRAP,dp(44),Gravity.TOP or Gravity.START).apply{leftMargin=dp(12);topMargin=dp(10)})
        val stats=streaks.stats()
        val summary=if(stats.earned)"${stats.streak}-day streak" else "${stats.pages} / 10 today"
        space.addView(label(summary,13,leafGold,bold,true).apply{
            background=Binding(host,Finish.KEY);pad(12,6)
            contentDescription="Reading streak, $summary";touch{streakSheet(night)}
        },FrameLayout.LayoutParams(WRAP,dp(44),Gravity.TOP or Gravity.END).apply{rightMargin=dp(12);topMargin=dp(10)})
        overlay.put(space,MATCH,0,1f)
        val panel=row(true);panel.background=Binding(host,if(night)Finish.DARK_PANEL else Finish.PANEL);panel.pad(12,if(wide)6 else 13,12,if(wide)1 else 6)
        val tools=row()
        val combined=wide && leaf.width>=dp(620) && !book.epub
        if(combined)panel.put(tools)
        if(!book.epub){
            val modes=row()
            for((i,name)in listOf("Original","Fit","Book").withIndex()){
                val active=book.style.mode==i
                val b=label(name,16,if(active)bg else fg,display,true)
                if(active)b.background=choiceFace()
                b.touch{
                    if(active && leaf.zoom.scale>1f)leaf.resetZoom()
                    else if(!active)change(book.style.copy(mode=i))
                    toggle()
                }
                modes.put(b,0,if(wide)40 else 44,1f)
            }
            if(combined)tools.put(modes,0,WRAP,1f)else panel.put(modes)
        }
        val st=book.style
        val text=book.epub || (st.mode==BOOK && leaf.sheet?.fallback!=true)
        if(text || st.mode!=ORIGINAL){
            val quick=row()
            fun key(title:String,weight:Float=1f,active:Boolean=false,act:()->Unit){
                val t=label(title,if(title.length<3)18 else 13,if(active)bg else fg,bold,true)
                if(active)t.background=choiceFace()
                t.touch(act);quick.put(t,0,42,weight)
            }
            if(text){
                key("A−"){resizeText(st.size-1)}
                key("Text size  ·  "+st.size,2.4f){stylePanel()}
                key("A+"){resizeText(st.size+1)}
            }else{
                val setting=if(wide)st.wideFit else st.tallFit
                val fraction=leaf.sheet?.fitWidth?:1f
                val min=leaf.sheet?.minWidth?:.01f
                fun step(delta:Int){
                    if(leaf.zoom.scale>1f || (fraction>=.999f && delta>0)){
                        leaf.stepZoom(delta/50f)
                        return
                    }
                    val width=(fraction*100).roundToInt()+delta
                    setFit(if(width<=min*100)-1 else width.coerceIn(1,100))
                }
                key("−",.68f){step(-10)}
                key("Full page",1.36f,setting<0){setFit(-1)}
                key("Auto",1f,setting==0){setFit(0)}
                key("Width",1.08f,setting==100){setFit(100)}
                key("+",.68f){step(10)}
            }
            if(combined)tools.put(quick,0,WRAP,1.22f,left=12)else panel.put(quick,top=if(book.epub)0 else 5)
        }
        val position=row()
        val page=label(book.label(),13,fg,bold,true).apply{
            pad(8,6);tooltipText=if(book.epub)"Go to section" else "Go to PDF page"
            touch{goTo()}
        }
        val seek=SeekBar(host).apply{
            max=book.total-1;progress=book.loc.page
            progressTintList=android.content.res.ColorStateList.valueOf(if(night)gold else rust)
            thumbTintList=progressTintList
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(v:SeekBar,n:Int,user:Boolean){page.text=book.label(n)}
                override fun onStartTrackingTouch(v:SeekBar){}
                override fun onStopTrackingTouch(v:SeekBar){if(v.progress!=book.loc.page)jump(Spot(v.progress))}
            })
        }
        position.put(seek,0,46,1f);position.put(page,WRAP,46)
        panel.put(position,top=3)
        overlay.put(panel)
        val menu=row().apply{
            setBackgroundColor(hideGreen)
            pad(6,if(wide)0 else 5,6,if(wide)1 else 9)
        }
        val saved=book.marks.firstOrNull{it.end== -1 && it.loc==book.loc}
        fun action(name:String,act:()->Unit){
            val col=row(true).apply{gravity=Gravity.CENTER}
            val v=if(name=="Style")label("Aa",22,leafGold,display,true)else Glyph(host,name,leafGold)
            col.contentDescription=name
            col.put(v,38,if(wide)27 else 31)
            col.put(label(name,12,cream,normal,true).apply{maxLines=1},top=1)
            col.touch(act);menu.put(col,0,if(wide)50 else 56,1f)
        }
        action("Contents"){contents()}
        action("Search"){search()}
        action(if(saved==null)"Bookmark"else "Saved"){
            if(saved!=null){book.marks.remove(saved);msg("Bookmark removed")}
            else{
                val s=leaf.sheet
                val label=if(s?.mode==BOOK)s.body.text.drop(book.loc.offset).take(64)else book.label()
                book.marks.add(Mark(book.loc,label));msg("Bookmark saved in Contents")
            }
            save();toolbar()
        }
        action("Style"){stylePanel()}
        overlay.put(menu)
    }
    private fun goTo()=with(host){
        sheet(if(book.epub)"Go to section" else "Go to PDF page",night){dialog,v->
            val e=EditText(host).apply{inputType=InputType.TYPE_CLASS_NUMBER;hint="1 to "+book.total;setTextColor(fg);setHintTextColor(sub)}
            fun go(){
                val n=e.text.toString().toIntOrNull()?:0
                if(n !in 1..book.total){e.error="Enter a number from 1 to "+book.total;return}
                dialog.dismiss();jump(Spot(n-1))
            }
            e.setOnEditorActionListener{_,_,_->go();true}
            v.put(e);v.put(btn("Go"){go()},MATCH,48,top=14)
        }
    }
    private fun change(st:Style,keepZoom:Boolean=false){
        val was=book.style;book.style=st
        brightness();container.setBackgroundColor(papers[st.theme])
        if(was.copy(curl=st.curl,brightness=st.brightness)!=st)load(anchor,keepZoom)else save()
        if(controls)toolbar()
    }

    private fun stylePanel()=with(host){
        var st=book.style
        val original=st
        if(controls)toggle()
        val dialog=sheet(if(book.epub || st.mode==BOOK)"Text & reading style" else "Reading style",night){dlg,v->
            fun choices(names:List<String>,now:Int,callback:(Int)->Unit){
                val group=row()
                val buttons=ArrayList<TextView>()
                fun paint(selected:Int){
                    for((i,b) in buttons.withIndex()){
                        b.setTextColor(if(i==selected)bg else fg)
                        b.background=if(i==selected)choiceFace() else null
                    }
                }
                for((i,n) in names.withIndex()){
                    val b=label(n,14,fg,bold,true)
                    buttons.add(b);b.touch{paint(i);callback(i)};group.put(b,0,40,1f)
                }
                paint(now);v.put(group,top=7)
            }
            fun line(name:String,from:Int,to:Int,now:Int,step:Int=1,callback:(Int)->Unit){
                val group=row()
                val title=label(name,14,fg,bold)
                val value=label(now.toString(),13,sub,normal,true)
                fun display(n:Int){value.text=if(n==0 && name=="Brightness")"Auto"else n.toString()}
                display(now)
                val bar=SeekBar(host).apply{
                    max=(to-from)/step;progress=(now-from)/step
                    progressTintList=android.content.res.ColorStateList.valueOf(if(night)gold else rust)
                    thumbTintList=progressTintList
                    setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                        override fun onStartTrackingTouch(v:SeekBar){}
                        override fun onStopTrackingTouch(v:SeekBar){callback(from+v.progress*step)}
                        override fun onProgressChanged(v:SeekBar,n:Int,user:Boolean){
                            display(from+n*step);if(name=="Brightness" && user)callback(from+n*step)
                        }
                    })
                }
                group.put(title,96);group.put(bar,0,42,1f);group.put(value,40);v.put(group,top=3)
            }
            fun applyStyle(next:Style){st=next;change(st)}
            if(book.epub || st.mode==BOOK){
                choices(listOf("Serif","Sans serif"),if(st.serif)0 else 1){applyStyle(st.copy(serif=it==0))}
                line("Type size",13,34,st.size){applyStyle(st.copy(size=it))}
                line("Margins",10,44,st.margin){applyStyle(st.copy(margin=it))}
                line("Spacing",115,190,st.spacing,5){applyStyle(st.copy(spacing=it))}
                choices(listOf("Left aligned","Justified"),if(st.justify)1 else 0){applyStyle(st.copy(justify=it==1))}
                v.put(label("Landscape layout",14,fg,bold),top=12)
                choices(listOf("One column","Two when wide"),if(st.spread)1 else 0){applyStyle(st.copy(spread=it==1))}
            }
            choices(listOf("Paper","White","Night"),st.theme){applyStyle(st.copy(theme=it))}
            line("Brightness",0,100,st.brightness){applyStyle(st.copy(brightness=it))}
            if(!book.epub && st.mode==FIT){
                line("Trim edges",-24,12,st.crop){applyStyle(st.copy(crop=it))}
                v.put(label("Zero trims automatically. Move left to restore margins. Use Book for adjustable text.",13,sub).apply{pad(1,4)},top=2)
            }else if(!book.epub && st.mode==ORIGINAL)v.put(label("Use Fit to trim margins or Book to resize text.",13,sub),top=6)
            choices(listOf("Page curl","Instant"),if(st.curl)0 else 1){applyStyle(st.copy(curl=it==0))}
            choices(listOf("Show progress","Hide progress"),if(st.footer)0 else 1){applyStyle(st.copy(footer=it==0))}
            v.put(btn("Done"){dlg.dismiss()},MATCH,46,top=14)
        }
        dialog.setOnDismissListener{if(st!=original)save();immersive()}
    }
    private fun contents()=with(host){
        val alive=AtomicBoolean(true)
        val window=sheet("Contents",night){dlg,v->
            v.put(completionAction(book,night){dlg.dismiss()})
            val list=row(true)
            val tabs=row()
            var requested=false
            fun empty(s:String){list.put(label(s,15,sub).apply{pad(4,16)})}
            fun tab(which:Int){
                requested=which==0
                list.removeAllViews()
                for(i in 0 until tabs.childCount){
                    val btn=tabs.getChildAt(i) as TextView
                    btn.background=if(i==which)choiceFace() else null
                    btn.setTextColor(if(i==which)bg else fg)
                }
                if(requested){
                    empty("Looking for chapters…")
                    worker.execute{
                        val ch=runCatching{source.chapters()}.getOrDefault(emptyList())
                        ui.post{
                            if(!dead && requested && alive.get()){
                                list.removeAllViews()
                                if(ch.isEmpty())empty("There’s no contents list in this file. Tap the page number to jump anywhere.")
                                for(item in ch){
                                    val button=label(item.name+"   ·   "+(item.pos.page+1),16,fg,display).apply{pad(5,13);touch{dlg.dismiss();jump(item.pos)}}
                                    list.put(button)
                                }
                            }
                        }
                    }
                }else{
                    val marks=book.marks.filter{(it.end<0)==(which==1)}.sortedBy{it.loc.page}
                    if(marks.isEmpty())empty(if(which==1)"Tap Bookmark on any page to save your place." else "Hold a word, drag across a passage and choose Highlight.")
                    for(m in marks){
                        val line=row()
                        val text=row(true)
                        text.put(label(book.label(m.loc.page),12,sub,bold))
                        if(m.label!=book.label(m.loc.page))text.put(label(m.label,15,fg).apply{maxLines=3},top=3)
                        text.pad(4,10)
                        text.touch{dlg.dismiss();jump(m.loc)}
                        line.put(text,0,WRAP,1f)
                        line.put(glyph("Close",sub){book.marks.remove(m);save();leaf.invalidate();tab(which);toolbar()},42,42)
                        list.put(line)
                    }
                }
            }
            for((i,s)in listOf("Chapters","Bookmarks","Highlights").withIndex()){
                tabs.put(label(s,13,fg,bold,true).apply{touch{tab(i)}},0,40,1f)
            }
            v.put(tabs);v.put(list,top=8);tab(if(book.marks.isEmpty())0 else if(book.marks.any{it.end<0})1 else 2)
        }
        window.setOnDismissListener{alive.set(false);immersive()}
    }
    private fun search()=with(host){
        var task=AtomicBoolean(false)
        val dialog=sheet("Search this book",night){dlg,v->
            val group=row()
            val input=EditText(host).apply{
                setSingleLine();hint="Word or phrase";setTextColor(fg);setHintTextColor(sub)
                imeOptions=EditorInfo.IME_ACTION_SEARCH
            }
            val status=label("Search uses the text in your file. Image-only pages are skipped.",14,sub)
            val hits=row(true)
            fun begin(){
                val q=input.text.toString().trim()
                if(q.isBlank())return
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken,0)
                task.set(false);val run=AtomicBoolean(true);task=run
                hits.removeAllViews();status.text="Searching…"
                worker.execute{
                    var count=0
                    for(i in 0 until source.total){
                        if(!run.get()||dead)break
                        val text=runCatching{source.text(i).text}.getOrNull()?:continue
                        var at=text.indexOf(q,0,true)
                        while(at>=0 && count<100 && run.get()){
                            val a=at;val b=at+q.length
                            val snippet=text.substring(max(0,a-40),min(text.length,b+54)).replace('\n',' ')
                            count++;val n=count
                            ui.post{
                                if(run.get()&&!dead){
                                    status.text="Searching…  "+n+" found"
                                    val result=row(true);result.pad(3,12)
                                    result.put(label(book.label(i),12,sub,bold))
                                    result.put(label(snippet,15,fg),top=4)
                                    result.touch{dlg.dismiss();jump(Spot(i,a),a to b)}
                                    hits.put(result)
                                }
                            }
                            at=text.indexOf(q,b,true)
                        }
                        if(count>=100)break
                    }
                    ui.post{
                        if(run.get())status.text=when(count){
                            0->"No matches in readable text."
                            1->"1 match"
                            100->"First 100 matches. Try a longer phrase to narrow the search."
                            else->"$count matches"
                        }
                    }
                }
            }
            input.setOnEditorActionListener{_,_,_->begin();true}
            group.put(input,0,WRAP,1f);group.put(glyph("Search",fg){begin()},48,48)
            v.put(group)
            v.put(label("Dictionary  ·  Saved words",15,fg,bold,true).apply{
                touch{
                    val text=lookupText(input.text.toString())
                    if(text.length>160)input.error="Select a shorter phrase"
                    else {dlg.dismiss();define(text)}
                }
            },MATCH,46,top=4)
            v.put(status,top=10);v.put(hits)
        }
        dialog.setOnDismissListener{task.set(false);immersive()}
    }
}
