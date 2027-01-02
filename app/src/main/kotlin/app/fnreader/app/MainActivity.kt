package app.fnreader.app

import android.app.*
import android.os.*
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.net.Uri
import android.provider.OpenableColumns
import android.text.*
import android.view.*
import android.widget.*
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.*
import java.util.concurrent.Executors
import kotlin.math.*

@Suppress("DEPRECATION")
class MainActivity:Activity() {
    val normal by lazy{Typeface.createFromAsset(assets,"fonts/dm-sans.ttf")}
    val display by lazy{Typeface.createFromAsset(assets,"fonts/fraunces.ttf")}
    val bold by lazy{Typeface.createFromAsset(assets,"fonts/bold.ttf")}
    val dictionary by lazy { Lexicon { name -> assets.open("lexicon/$name") } }
    val worker=Executors.newSingleThreadExecutor()
    private val jackets by lazy{JacketCache(applicationContext,worker)}
    private val books by lazy{Entry.all(this)}
    private var reading:Reader?=null
    private var active:Entry?=null
    private var loading=false
    @Volatile private var request=0
    private var library=false
    private var shelfAnchor=ShelfSpot()
    private var relink:String?=null
    private var sortAZ=false
    private val selection=Intent.FLAG_GRANT_READ_URI_PERMISSION
    fun msg(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        PDFBoxResourceLoader.init(applicationContext)
        sortAZ=getSharedPreferences("prefs",0).getBoolean("alpha",false)
        relink=state?.getString("relink")
        library=state?.getBoolean("library")?:false
        shelfAnchor=ShelfSpot(state?.getInt("anchor")?:0,state?.getFloat("fraction")?:0f)
        val saved=books.find{it.id==state?.getString("active")}
        shelf()
        if(saved!=null)open(saved)else if(state==null)receive(intent)
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);if(intent.action!=Intent.ACTION_MAIN){shelf();receive(intent)}}
    private fun receive(i:Intent){
        val uri=when(i.action){
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            else->null
        }
        if(uri!=null)importBook(uri)
    }
    override fun onSaveInstanceState(out:Bundle){super.onSaveInstanceState(out);out.putString("active",active?.id);out.putString("relink",relink)
        out.putBoolean("library",library);out.putInt("anchor",shelfAnchor.first);out.putFloat("fraction",shelfAnchor.fraction)
    }
    override fun onConfigurationChanged(newConfig:Configuration){super.onConfigurationChanged(newConfig);if(!loading && reading==null)shelf()}
    val streaks by lazy { Streaks(applicationContext) }
    var foreground=false
        private set
    private val dateHandler=Handler(Looper.getMainLooper())
    private var shownDay=localDay()
    private val dateWatch=object:Runnable{
        override fun run(){
            val now=localDay()
            if(shownDay!=now){
                shownDay=now
                if(!loading && reading==null && !library)shelf(false)
                reading?.refreshDay()
            }
            val z=java.time.ZonedDateTime.now()
            val next=z.toLocalDate().plusDays(1).atStartOfDay(z.zone)
            dateHandler.postDelayed(this,java.time.Duration.between(z,next).toMillis().coerceIn(250L,60000L))
        }
    }
    override fun onResume(){
        super.onResume();foreground=true
        dateWatch.run();reading?.watchPage()
    }
    override fun onPause(){
        foreground=false;dateHandler.removeCallbacks(dateWatch)
        reading?.watchPage();reading?.save();super.onPause()
    }
    override fun onDestroy(){request++;reading?.dispose();worker.shutdown();super.onDestroy()}
    override fun onWindowFocusChanged(focus:Boolean){super.onWindowFocusChanged(focus);if(focus)reading?.immersive();reading?.watchPage()}
    override fun onBackPressed(){
        val r=reading
        if(r!=null){if(!r.back())shelf()}else if(loading)shelf()else if(library)shelf(false)else super.onBackPressed()
    }
    override fun dispatchKeyEvent(e:KeyEvent):Boolean{
        if(reading!=null && e.action==KeyEvent.ACTION_DOWN && e.keyCode in listOf(21,22,92,93)){
            reading?.turn(if(e.keyCode==21 || e.keyCode==92)-1 else 1);return true
        }
        return super.dispatchKeyEvent(e)
    }
    private fun pick(existing:Entry?=null){
        relink=existing?.id
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type="*/*"
            putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("application/pdf","application/epub+zip","application/x-epub+zip","application/octet-stream","application/zip"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE,existing==null)
            addFlags(selection or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try{startActivityForResult(i,77)}catch(e:Exception){msg("Open a PDF or EPUB from your file manager.")}
    }
    override fun onActivityResult(code:Int,result:Int,data:Intent?){
        super.onActivityResult(code,result,data)
        val old=books.find{it.id==relink};relink=null
        if(code!=77 || result!=RESULT_OK || data==null)return
        val clip=data.clipData
        val uris=if(clip!=null)(0 until clip.itemCount).mapNotNull{clip.getItemAt(it).uri}.distinct()
                 else listOfNotNull(data.data)
        if(uris.size>1 && old==null)importMany(uris)
        else uris.firstOrNull()?.let{importBook(it,old)}
    }
    private fun inspectBook(uri:Uri):Entry{
        val name=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
            if(it.moveToFirst())it.getString(0) else null
        }?:"Book"
        val head=ByteArray(1024)
        val len=contentResolver.openInputStream(uri)!!.use{it.read(head)}
        val pdf=len>0 && String(head,0,len,Charsets.ISO_8859_1).contains("%PDF-")
        val epub=!pdf && len>=2 && head[0]==80.toByte() && head[1]==75.toByte()
        require(pdf||epub)
        return Entry(uri=uri.toString(),title=name.substringBeforeLast('.').replace('_',' ').trim().take(180).ifBlank{"Book"},epub=epub)
    }
    private fun saveCover(e:Entry,src:Source){
        runCatching{
            val bmp=src.cover()?:return
            e.cover(this).outputStream().use{bmp.compress(Bitmap.CompressFormat.JPEG,87,it)}
        }
    }
    private fun trimCovers(){
        val cached=cacheDir.listFiles()?.filter{it.name.startsWith("cover-")}?.sortedByDescending{it.lastModified()}.orEmpty()
        var used=0L
        for(f in cached){used+=f.length();if(used>32L*1024*1024)f.delete()}
    }
    // Process the selection serially, closing each renderer before opening the next.
    // A batch never replaces the book already being read. Private copying stays opt-in.
    private fun importMany(uris:List<Uri>){
        val known=books.mapTo(hashSetOf()){it.uri}
        val files=uris.filter{it.toString() !in known}
        if(files.isEmpty()){shelf(true);msg("These books are already in your library.");return}
        val token=busy("Adding "+files.size+" books…")
        val first=(books.firstOrNull()?.used?.minus(1)?:System.currentTimeMillis())
        worker.execute{
            var added=0
            for((i,uri) in files.withIndex()){
                if(request!=token)break
                if(uri.scheme!="content" || uri.authority==packageName+".books")continue
                var granted=false
                val e=runCatching{
                    val item=inspectBook(uri)
                    contentResolver.takePersistableUriPermission(uri,selection)
                    granted=true
                    val src=if(item.epub)EpubSource(this,item)else PdfSource(this,item)
                    src.use{
                        require(it.total>0)
                        item.total=it.total;item.used=first-i
                        if(it.title.isNotBlank())item.title=it.title
                        if(it.author.isNotBlank())item.author=it.author
                        saveCover(item,it)
                    }
                    item
                }.getOrNull()
                if(e==null || request!=token){
                    if(granted)runCatching{contentResolver.releasePersistableUriPermission(uri,selection)}
                    e?.cover(this)?.delete()
                    continue
                }
                added++
                runOnUiThread{
                    if(request==token){books.add(e);e.save(this)}
                    else{
                        e.cover(this).delete()
                        if(books.none{it.uri==e.uri})runCatching{contentResolver.releasePersistableUriPermission(uri,selection)}
                    }
                }
            }
            trimCovers()
            runOnUiThread{
                if(request!=token)return@runOnUiThread
                books.sortByDescending{it.used}
                shelfAnchor=ShelfSpot();shelf(true)
                val skip=files.size-added
                msg(if(skip==0)"Added "+added+" to My Library."
                    else "Added "+added+". Couldn’t link "+skip+". Try opening those files individually.")
            }
        }
    }
    private fun importBook(uri:Uri,old:Entry?=null){
        if(uri.authority==packageName+".books"){msg("This book is already in your library.");return}
        if(uri.scheme!="content"){msg("Choose a file from Downloads.");return}
        val existing=books.firstOrNull{it.uri==uri.toString()}
        val persistent=runCatching{contentResolver.takePersistableUriPermission(uri,selection);true}.getOrDefault(false)
        if(existing!=null && (existing.local||persistent)){open(existing);return}
        val token=busy("Checking file…")
        worker.execute{
            val result=runCatching{
                val e=inspectBook(uri)
                if(old!=null)require(old.epub==e.epub)
                val linked=existing?:old
                if(linked!=null){
                    e.style=linked.style;e.loc=linked.loc;e.zoom=linked.zoom;e.marks.addAll(linked.marks)
                    e.completed=linked.completed
                }
                e
            }
            runOnUiThread{
                if(request!=token)return@runOnUiThread
                shelf()
                val e=result.getOrNull()
                if(e==null)msg("Choose a readable PDF or EPUB file.")
                else if(persistent)open(e,existing?:old)
                else copyOffer(e,existing?:old)
            }
        }
    }
    private fun copyOffer(e:Entry,old:Entry?=null){
        ask("Keep an offline copy?","This file provider allows temporary access. FN Reader can save a private copy of “"+e.title+"” so you can reopen it later.","Save copy and open"){
            val token=busy("Saving book…")
            worker.execute{
                val ok=runCatching {
                    contentResolver.openInputStream(Uri.parse(e.uri))!!.use{input->e.file(this).outputStream().use{input.copyTo(it)}}
                }.isSuccess
                runOnUiThread{
                    if(request!=token || !ok){e.file(this).delete();if(request==token){shelf();msg("Could not save this file.")}}
                    else {e.local=true;open(e,old)}
                }
            }
        }
    }
    private fun demo(){
        val e=Entry("sample","sample","The Last Ferry",false,"N. Sen",true)
        books.find{it.id==e.id}?.let{open(it);return}
        assets.open("ferry.pdf").use{input->e.file(this).outputStream().use{input.copyTo(it)}}
        open(e)
    }
    private fun busy(title:String):Int{
        val id=++request;loading=true
        val v=row(true).apply{gravity=Gravity.CENTER;background=Binding(this@MainActivity,Finish.HIDE);pad(24)}
        v.put(Ornament(this,true),124,53)
        v.put(ProgressBar(this).apply{indeterminateTintList=android.content.res.ColorStateList.valueOf(leafGold)},28,28,top=22)
        v.put(label(title,18,cream,display,true),top=20)
        setContentView(v)
        return id
    }
    private fun open(e:Entry,old:Entry?=null){
        val token=busy("Opening "+e.title)
        worker.execute {
            val result=runCatching{if(e.epub)EpubSource(this,e)else PdfSource(this,e)}
            val src=result.getOrNull()
            runOnUiThread {
                if(request!=token || isDestroyed){src?.close();return@runOnUiThread}
                if(src==null || src.total<=0){
                    src?.close();shelf()
                    if(books.contains(e))ask("Can’t open this book","The file may have moved or access may have expired. Locate the same book to keep your saved position.","Locate file"){pick(e)}
                    else if(!e.local && result.exceptionOrNull() is FileNotFoundException)copyOffer(e,old)
                    else if(!e.local && result.exceptionOrNull() is IllegalArgumentException)copyOffer(e,old)
                    else {
                        if(e.local)e.file(this).delete()
                        msg("This file could not be read. Use an unprotected PDF or EPUB.")
                    }
                    return@runOnUiThread
                }
                loading=false;active=e;e.total=src.total
                e.used=max(System.currentTimeMillis(),(books.firstOrNull()?.used?:0L)+1)
                library=false
                if(!sortAZ)shelfAnchor=ShelfSpot()
                if(src.title.isNotBlank())e.title=src.title
                if(src.author.isNotBlank())e.author=src.author
                e.loc=e.loc.copy(page=e.loc.page.coerceIn(0,src.total-1))
                if(old!=null && old!==e)forget(old,old.uri!=e.uri)
                books.remove(e);books.add(0,e);e.save(this)
                jackets.clear()
                reading=Reader(this,e,src).also{setContentView(it.container);it.start()}
                if(!e.cover(this).exists())worker.execute{saveCover(e,src);trimCovers()}
            }
        }
    }
    private fun forget(e:Entry,release:Boolean=true){
        books.remove(e);getSharedPreferences("shelf",0).edit().remove(e.id).apply()
        if(e.local)e.file(this).delete()
        if(release && !e.local)runCatching{contentResolver.releasePersistableUriPermission(Uri.parse(e.uri),selection)}
        e.cover(this).delete()
    }
    fun share(e:Entry){
        val token=request
        worker.execute{
            val send=runCatching{
                val action=BookShare.intent(this,e)
                val uri=BookShare.uri(this,e)
                val file=contentResolver.openFileDescriptor(uri,"r")?:throw FileNotFoundException()
                file.close()
                action
            }.getOrNull()
            runOnUiThread {
                if(request!=token || isFinishing || isDestroyed)return@runOnUiThread
                if(send==null){
                    msg("Can’t access this book. Reopen the original file and try again.")
                    return@runOnUiThread
                }
                try{
                    val chooser=Intent.createChooser(send,"Share book").apply{
                        putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,arrayOf(componentName))
                    }
                    startActivity(chooser)
                }catch(t:ActivityNotFoundException){msg("No sharing app is available.")}
                catch(t:SecurityException){msg("This file provider doesn’t allow sharing.")}
            }
        }
    }
    fun completionAction(e:Entry,night:Boolean=false,done:()->Unit):View{
        val title=if(e.completed)"Mark as incomplete" else "Mark as completed"
        return row().apply{
            gravity=Gravity.CENTER
            contentDescription=title
            put(Glyph(this@MainActivity,if(e.completed)"Undo" else "Complete",if(night)leafGold else bronze),26,28)
            put(label(title,15,if(night)vellum else forest,bold,true).apply{pad(0,12)},WRAP,WRAP,left=7)
            minimumHeight=dp(48)
            touch{
                e.completed=!e.completed
                e.save(this@MainActivity)
                done()
                msg(if(e.completed)"Book marked as completed" else "Book marked as incomplete")
            }
        }
    }
    private fun manage(e:Entry){
        sheet(e.title){d,v->
            v.put(label(e.label()+(if(e.local)"   ·   Offline copy" else "   ·   Linked file"),14,muted))
            v.put(btn("Resume"){d.dismiss();open(e)},MATCH,48,top=19)
            v.put(completionAction(e){d.dismiss();shelf()},top=5)
            v.put(small("Share book"){d.dismiss();share(e)},MATCH,48,top=5)
            v.put(small("Remove from library"){d.dismiss()
                val detail=if(e.local)"This removes the private copy, saved position and marks. The source file stays untouched."
                    else "Your original file stays on your phone. The saved position and marks will be removed."
                ask("Remove this book?",detail,"Remove"){forget(e);shelf()}
            },MATCH,48,top=5)
        }
    }
    fun shelf(showLibrary:Boolean=library){
        library=showLibrary
        ++request;loading=false;reading?.dispose();reading=null;active=null
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes=window.attributes.apply{screenBrightness=-1f}
        window.statusBarColor=hideGreen;window.navigationBarColor=hideGreen
        val view=Bookcase(this,jackets,display,normal,bold,{pick()},{findBook()},{demo()},
            {open(it)},{manage(it)},{shelf(it)},{share(it)})
        view.progress={streakRibbon(this,streaks.stats(),bold){streakSheet()}}
        val cfg=resources.configuration
        setContentView(view.build(books.toList(),sortAZ,cfg.screenWidthDp,cfg.screenHeightDp,library,shelfAnchor){shelfAnchor=it})
    }
    private fun findBook(){
        sheet("My Library"){d,v->
            val options=row()
            options.put(label(if(books.size==1)"1 book" else books.size.toString()+" books",14,muted),0,WRAP,1f)
            if(books.size>=2)options.put(small(if(sortAZ)"Sort by recent" else "Sort A to Z"){
                sortAZ=!sortAZ;shelfAnchor=ShelfSpot()
                getSharedPreferences("prefs",0).edit().putBoolean("alpha",sortAZ).apply()
                d.dismiss();shelf(true)
            },WRAP,46)
            v.put(options)
            val ordered=if(sortAZ)books.sortedBy{it.title.lowercase()}else books
            val input=EditText(this).apply{hint="Title or author";typeface=normal;setTextColor(ink);setHintTextColor(muted);setSingleLine()}
            v.put(input)
            val results=row(true);v.put(results)
            fun refresh(){
                results.removeAllViews()
                val query=input.text.toString().trim()
                val hits=ordered.asSequence().filter{it.title.contains(query,true)||it.author.contains(query,true)}.iterator()
                fun more(){
                    var remaining=32
                    while(remaining-- > 0 && hits.hasNext()){
                        val e=hits.next()
                        val item=row().apply{
                            pad(3,14)
                            put(label(e.title,17,forest,this@MainActivity.display),0,WRAP,1f)
                            if(e.completed)put(Glyph(this@MainActivity,"Complete",bronze).apply{
                                contentDescription="Completed"
                            },26,26,left=6)
                            touch{d.dismiss();open(e)}
                            setOnLongClickListener{d.dismiss();manage(e);true}
                        }
                        results.put(item)
                    }
                    if(hits.hasNext()){
                        results.put(small("Show more"){
                            results.removeViewAt(results.childCount-1)
                            more()
                        },MATCH,48)
                    }
                }
                more()
                if(results.childCount==0)results.put(label("No matching books.",14,muted),top=16)
            }
            input.addTextChangedListener(object:TextWatcher{
                override fun afterTextChanged(s:Editable?){refresh()}
                override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
                override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
            });refresh()
        }
    }
}
