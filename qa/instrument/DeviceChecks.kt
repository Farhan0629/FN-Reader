package app.fnreader.checks

import android.app.*
import android.os.Bundle
import app.fnreader.app.*
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

/** Run against an installed, equally signed FN Reader test build. Uses private temporary files. */
class DeviceChecks: Instrumentation(){
    override fun onCreate(args:Bundle?){super.onCreate(args);start()}
    override fun onStart(){
        val ctx=targetContext
        PDFBoxResourceLoader.init(ctx)
        val results=StringBuilder()
        fun log(t:String){results.appendLine(t);android.util.Log.i("ReaderCheck",t)}
        fun test(name:String, action:()->Unit){
            try{action();log("PASS "+name)}catch(t:Throwable){log("FAIL "+name+" "+t.stackTraceToString().take(1500))}
        }
        // Only the generated test books are rendered here. Never export a user's files.
        fun preview(name:String,sheet:Sheet){
            runCatching {
                val dir=ctx.externalCacheDir ?: return
                java.io.File(dir,"qa-"+name+".png").outputStream().use{
                    sheet.bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
                }
            }
        }
        fun sample(name:String):Entry{
            val epub=name.endsWith("epub")
            val b=Entry(epub=epub,title=name,local=true)
            val a=if(name=="ferry.pdf")ctx.assets else context.assets
            a.open(name).use{input->b.file(ctx).outputStream().use{input.copyTo(it)}}
            return b
        }
        test("Streak persistence and daily reward in a separate test store"){
            val name="days-test-"+java.util.UUID.randomUUID()
            val sandbox=object:android.content.ContextWrapper(ctx){
                override fun getSharedPreferences(pref:String,mode:Int)=ctx.getSharedPreferences(name,mode)
            }
            try{
                val day=localDay()
                val tracker=Streaks(sandbox)
                repeat(9){check(tracker.visit("p$it",day)==null)}
                tracker.celebrate=false
                val again=Streaks(sandbox)
                check(!again.celebrate && again.stats().pages==9)
                check(again.visit("p1",day)==null)
                val reward=checkNotNull(again.visit("p9",day))
                check(reward.streak==1 && reward.pages==10 && again.message(reward).isNotBlank())
                val restored=Streaks(sandbox)
                check(restored.stats()==reward && restored.visit("p9",day)==null)
                check(restored.visit("p10",day)==null && restored.stats().streak==1)
            }finally{ctx.deleteSharedPreferences(name)}
        }
        val spec=Spec(405,805,1f,Style())
        val book=spec.copy(style=Style(mode=BOOK,size=24))
        val e=sample("ferry.pdf")
        test("Original PDF, Book, text, contents, page anchors and font change"){
            PdfSource(ctx,e).use{pdf->
                e.total=pdf.total
                check(pdf.total==4)
                val p=Pages(ctx,pdf,e)
                val a=p.render(spec.copy(style=Style(mode=ORIGINAL)),Spot(1))
                check(a.mode==ORIGINAL && a.pos.page==1)
                val text=pdf.text(1)
                log("PDF text "+text.text.take(110)+" with "+text.words.size+" groups")
                check(text.text.contains("ferry",true)&&text.words.isNotEmpty())
                check(pdf.chapters().size==3)
                var s=p.render(book,Spot(1))
                check(s.mode==BOOK && s.boxes.isNotEmpty())
                var views=1
                while(s.after?.page==1){
                    val next=p.render(book,s.after!!)
                    check(next.pos.offset>s.pos.offset && next.before==s.pos)
                    check(e.label(next.pos.page)=="PDF 2 / 4")
                    check(p.render(book.copy(style=Style(mode=BOOK,size=16)),next.pos).pos.page==1)
                    s=next;views++;check(views<20)
                }
                check(views>1 && s.after?.page==2)
                log("Source page 2 spanned "+views+" screens")
                check(p.render(book,Spot(1,-1,-1f)).pos==s.pos)
            }
        }
        test("Shelf layouts, open, search, add and manage"){checkLibrary(e)}
        test("Share PDF by read-only grant, no shelf details or unrelated files"){
            val resolver=ctx.contentResolver
            e.title="Ferry"
            try{
                e.save(ctx)
                val intent=BookShare.intent(ctx,e)
                val uri=BookShare.uri(ctx,e)
                check(intent.action==android.content.Intent.ACTION_SEND && intent.type=="application/pdf")
                check(intent.clipData?.getItemAt(0)?.uri==uri)
                check(intent.flags==android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                check(resolver.getType(uri)=="application/pdf")
                resolver.query(uri,null,null,null,null)!!.use{
                    check(it.moveToFirst() && it.getString(0)=="Ferry.pdf")
                    check(it.getLong(1)==e.file(ctx).length())
                }
                check(resolver.openInputStream(uri)!!.use{it.readBytes()}.contentEquals(e.file(ctx).readBytes()))
                check(runCatching{resolver.openFileDescriptor(uri,"w")?.close()}.isFailure)
                check(runCatching{resolver.openInputStream(uri.buildUpon().appendPath("anything").build())?.close()}.isFailure)
                val linked=Entry(uri="content://example/document/4",epub=true)
                check(BookShare.intent(ctx,linked).type=="application/epub+zip")
                check(BookShare.uri(ctx,linked).toString()==linked.uri)
            }finally{ctx.getSharedPreferences("shelf",0).edit().remove(e.id).commit()}
        }
        e.file(ctx).delete()
        val tall=sample("Range.pdf")
        test("Tall Fit page, empty scan fallback, no duplicate or missing source pages"){
            PdfSource(ctx,tall).use{pdf->
                tall.total=pdf.total
                val p=Pages(ctx,pdf,tall)
                check(p.render(book,Spot(0)).fallback)
                var s=p.render(spec,Spot(1))
                var tries=0
                while(s.after?.page==1){
                    val next=p.render(spec,s.after!!)
                    check(next.pos.y>s.pos.y && next.before==s.pos)
                    s=next;tries++;check(tries<12)
                }
                check(tries>0 && s.after?.page==2)
                check(p.render(spec,Spot(1,-1,-1f)).pos==s.pos)
            }
        }
        tall.file(ctx).delete()
        val opening=sample("Opening.pdf")
        test("Chapter graphic, text offsets and PDF zoom range"){
            PdfSource(ctx,opening).use{pdf->
                opening.total=pdf.total
                val engine=Pages(ctx,pdf,opening)
                val text=pdf.text(0)
                check(text.text.startsWith("Once") && text.text==pdf.text(1).text)
                check(pdf.header(0,text)!=null && pdf.header(1,pdf.text(1))==null)
                val first=engine.render(book,Spot(0))
                preview("book",first)
                val control=engine.render(book,Spot(1))
                check(first.boxes.first().rect.top>control.boxes.first().rect.top+40)
                fun green(s:Sheet):Int{
                    var pixels=0
                    for(y in 57..146 step 2)for(x in 130..275 step 2){
                        val rgb=s.bitmap.getPixel(x,y)
                        if(android.graphics.Color.green(rgb)>android.graphics.Color.red(rgb)+18)pixels++
                    }
                    return pixels
                }
                check(green(first)>30 && green(control)==0)
                val next=engine.render(book,first.after!!)
                check(next.pos.offset==first.end && next.before==first.pos && green(next)==0)
                val landscape=Spec(850,380,1f,Style())
                val auto=engine.render(landscape,Spot(0))
                val whole=engine.render(landscape.copy(style=Style(wideFit=-1)),Spot(0))
                val wide=engine.render(landscape.copy(style=Style(wideFit=100)),Spot(0))
                preview("auto",auto);preview("full",whole)
                check(whole.fitWidth<auto.fitWidth && auto.fitWidth<wide.fitWidth)
                check(whole.after?.page==1 && wide.after?.page==0)
                check(engine.render(spec.copy(style=Style(wideFit=-1)),Spot(0)).fitWidth==1f)
                log("Fit widths "+listOf(whole.fitWidth,auto.fitWidth,wide.fitWidth))
            }
        }
        opening.file(ctx).delete()
        test("Read 1.0 settings"){
            val old=org.json.JSONArray("[2,0,20,24,150,true,true,true,0,0]")
            check(Style.read(old)==Style(mode=BOOK,size=20))
        }
        val drawn=sample("Figures.pdf")
        test("Book view keeps drawings, paragraphs and offsets at every text size"){
            PdfSource(ctx,drawn).use{pdf->
                drawn.total=pdf.total
                val text=pdf.text(0)
                check(text.simple && text.text.split('\n').size==3){"paragraphs: "+text.text}
                val found=pdf.figures(0,text,false)
                check(found.size==3){"drawings: "+found}
                check(found.map{it.at}==listOf(text.text.indexOf("Paragraph 2"),text.text.indexOf("Paragraph 3"),text.text.length))
                val engine=Pages(ctx,pdf,drawn)
                for(size in intArrayOf(14,19,26,34))for(theme in intArrayOf(PAPER,NIGHT,WHITE)){
                    val look=spec.copy(style=Style(mode=BOOK,size=size,theme=theme))
                    var s=engine.render(look,Spot(0))
                    var screens=0
                    var green=0
                    while(true){
                        check(s.mode==BOOK && s.pos.page==0)
                        for(box in s.boxes)check(text.text.substring(box.start,box.end).none{it.isWhitespace()})
                        for(y in 0 until look.h step 4)for(x in 0 until look.w step 4){
                            val c=s.bitmap.getPixel(x,y)
                            if(android.graphics.Color.green(c)>android.graphics.Color.red(c)+40)green++
                        }
                        preview("figures-"+size+"-"+theme+"-"+screens,s)
                        screens++;check(screens<30)
                        val where=s.after?:break
                        val next=engine.render(look,where)
                        check(next.pos.offset>s.pos.offset){"no progress at "+next.pos}
                        check(engine.render(look,next.before!!).pos==s.pos){"back turn at "+next.pos}
                        check(engine.render(look,next.pos).pos==next.pos){"reopen at "+next.pos}
                        s=next
                    }
                    check(green>100){"drawing missing at size "+size+" theme "+theme}
                }
            }
        }
        drawn.file(ctx).delete()
        val ep=sample("River.epub")
        test("EPUB parsing, chapter order, metadata, reflow, previous page"){
            EpubSource(ctx,ep).use{source->
                ep.total=source.total
                check(source.total==2 && source.title=="River Notes")
                check(source.chapters().first().name=="First light")
                check(source.text(1).text.contains("Evening"))
                val engine=Pages(ctx,source,ep)
                val a=engine.render(book,Spot(0))
                val b=engine.render(book,a.after!!)
                check(b.pos.offset>0 && b.before==a.pos && b.pos.page==0)
                check(source.text(0).headings.isNotEmpty() && source.text(0).emphasis.isNotEmpty())
                val small=engine.render(spec.copy(style=Style(size=14,serif=false,spacing=130)),Spot())
                check(small.end>a.end)
                val wide=Spec(840,375,1f,Style(size=18,justify=true,theme=NIGHT))
                val spread=engine.render(wide,Spot())
                preview("epub",spread)
                check(spread.boxes.any{it.rect.left>430 && it.rect.top<35})
                val after=engine.render(wide,spread.after!!)
                check(after.pos.offset==spread.end && after.before==spread.pos)
                val rotated=engine.render(book,after.pos)
                check(rotated.pos.offset<=after.pos.offset && after.pos.offset<rotated.end)
                val single=engine.render(wide.copy(style=wide.style.copy(spread=false)),Spot())
                check(single.boxes.any{it.rect.left<420 && it.rect.right>420} ||
                    single.boxes.any{it.rect.left>420 && it.rect.left<434})
            }
        }
        ep.file(ctx).delete()
        test("Save and restore bookmark, highlight, style and position"){
            val saved=Entry(title="local-test")
            try{
                saved.loc=Spot(2,108,.26f);saved.total=10;saved.style=Style(mode=BOOK,theme=NIGHT,wideFit=43,tallFit=-1,justify=true,spread=false)
                saved.marks.add(Mark(saved.loc,"test",112));saved.marks.add(Mark(saved.loc,"place"))
                saved.save(ctx)
                val re=Entry.all(ctx).first{it.id==saved.id}
                check(re.loc==saved.loc && re.style==saved.style && re.marks==saved.marks)
                check(re.label()=="PDF 3 / 10")
            }finally{ctx.getSharedPreferences("shelf",0).edit().remove(saved.id).commit()}
        }
        finish(if(results.contains("FAIL"))Activity.RESULT_CANCELED else Activity.RESULT_OK,Bundle().apply{putString("stream",results.toString())})
    }
}
