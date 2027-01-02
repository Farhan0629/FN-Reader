package app.fnreader.app

import android.app.Dialog
import android.content.*
import android.graphics.*
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.*
import android.view.inputmethod.*
import android.widget.*
import java.util.Locale

/** The same definition card is used by selection, typed searches and saved words. */
class DefinitionCard(private val ctx:Context,private val night:Boolean) {
    private val display=Typeface.createFromAsset(ctx.assets,"fonts/fraunces.ttf")
    private val body=Typeface.createFromAsset(ctx.assets,"fonts/lora.ttf")
    private val bold=Typeface.createFromAsset(ctx.assets,"fonts/bold.ttf")
    private val normal=Typeface.createFromAsset(ctx.assets,"fonts/dm-sans.ttf")
    private val text=if(night)vellum else ink
    private val accent=if(night)leafGold else bronze
    private val heading=if(night)cream else forest
    private val subtle=if(night)0xffd5cbb2.toInt() else muted
    private fun line(s:String,n:Int,c:Int,face:Typeface)=TextView(ctx).apply{
        text=s;textSize=n.toFloat();typeface=face;setTextColor(c)
        includeFontPadding=true;setLineSpacing(0f,1.07f)
    }
    private fun action(s:String,click:()->Unit)=line(s,14,heading,bold).apply{
        gravity=Gravity.CENTER;minHeight=ctx.dp(46);pad(6,7);touch(click)
    }
    fun build(term:String,result:DictionaryEntry?,saved:Boolean,onSave:(Boolean)->Unit,
              onSpeak:()->Unit,onMore:()->Unit,onTranslate:()->Unit,onWiki:()->Unit):LinearLayout{
        val box=ctx.row(true)
        val word=result?.word?:term
        box.put(line("ENGLISH   ·   OFFLINE",11,accent,bold).apply{letterSpacing=.12f},top=3)
        box.put(line(word,29,heading,display),top=3)
        val sound=ctx.row()
        val ipa=result?.pronunciation.orEmpty()
        val caption=when{
            !term.equals(word,true)->"From “$term”"
            ipa.isEmpty()->if(result==null)"Selected text" else "English"
            else->"US"
        }
        sound.put(line(if(ipa.isBlank())caption else "$caption    /$ipa/",15,subtle,Typeface.DEFAULT),0,WRAP,1f)
        sound.put(action("Listen",onSpeak),WRAP,WRAP,left=6)
        box.put(sound)
        if(result==null){
            box.put(line("No entry in the offline dictionary. Try the base word or select a shorter phrase.",16,text,body),top=6)
        }else{
            for((index,sense) in result.meanings.withIndex()){
                if(index>0)box.put(View(ctx).apply{setBackgroundColor(0x558e763f)},MATCH,1,top=14)
                box.put(line(if(result.total>1)"${index+1}   "+sense.part.uppercase() else sense.part.uppercase(),11,accent,bold).apply{letterSpacing=.10f},top=10)
                box.put(line(sense.definition,17,text,body),top=4)
                if(sense.example.isNotBlank())box.put(line("“${sense.example}”",15,subtle,body).apply{paint.textSkewX=-.20f},top=7)
                if(sense.synonyms.isNotEmpty())box.put(line("Similar   "+sense.synonyms.joinToString("  ·  "),14,heading,normal),top=6)
            }
            if(result.total>result.meanings.size && result.meanings.size<128)box.put(action("More meanings",onMore),top=6)
        }
        var kept=saved
        val save=line(if(kept)"Saved  ✓" else "Save word",16,cream,display).apply{
            gravity=Gravity.CENTER;minHeight=ctx.dp(48);pad(8,9)
            background=Binding(ctx,Finish.BUTTON)
            touch{
                kept=!kept;onSave(kept)
                text=if(kept)"Saved  ✓" else "Save word"
            }
        }
        box.put(save,top=18)
        val external=ctx.row()
        external.put(action("Translate  ↗",onTranslate),0,WRAP,1f)
        external.put(action("Wikipedia  ↗",onWiki),0,WRAP,1f)
        box.put(external,top=6)
        box.put(line("These links share the term with another app. Wikipedia needs internet.",12,subtle,normal))
        return box
    }
}

private class Pronounce(private val host:MainActivity){
    private var engine:TextToSpeech?=null
    private var closed=false
    fun close(){
        closed=true
        engine?.stop();engine?.shutdown();engine=null
    }
    fun speak(term:String){
        if(closed)return
        fun play(){
            if(closed || !host.foreground)return
            val ok=runCatching{
                val t=engine?:return@runCatching false
                val voice=t.voices.orEmpty().filter{
                    it.locale.language=="en" && !it.isNetworkConnectionRequired &&
                        "notInstalled" !in it.features.orEmpty()
                }.maxByOrNull{it.quality+(if(it.locale.country=="US")1000 else 0)}
                    ?:return@runCatching false
                t.setVoice(voice)==TextToSpeech.SUCCESS &&
                    t.speak(term,TextToSpeech.QUEUE_FLUSH,null,"lookup")==TextToSpeech.SUCCESS
            }.getOrDefault(false)
            if(!ok)host.msg("Install an offline English voice in Android text-to-speech settings.")
        }
        if(engine!=null){play();return}
        try{
            engine=TextToSpeech(host.applicationContext){status->
                host.window.decorView.post{
                    if(!closed && status==TextToSpeech.SUCCESS)play()
                    else if(!closed)host.msg("No English speech engine is available.")
                }
            }
        }catch(_:Exception){host.msg("Speech is unavailable on this device.")}
    }
}

class Lookup(private val host:MainActivity,private val night:Boolean,private val resume:()->Unit){
    private val prefs by lazy{host.getSharedPreferences("saved_dictionary_words",0)}
    private var dialog:Dialog?=null
    private var revision=0
    private var audio:Pronounce?=null
    private val fg=if(night)vellum else forest
    private val sub=if(night)0xffd5cbb2.toInt() else muted
    private fun launch(intent:Intent):Boolean=try{host.startActivity(intent);true}
        catch(_:ActivityNotFoundException){false}catch(_:SecurityException){false}
    private fun translate(term:String){
        val translate=Intent("android.intent.action.TRANSLATE").putExtra(Intent.EXTRA_TEXT,term)
        if(launch(translate))return
        val action=Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT,term).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY,true)
        if(!launch(Intent.createChooser(action,"Choose a translation app")))
            host.msg("No compatible translation app is installed.")
    }
    fun close(){dialog?.dismiss();audio?.close();audio=null;revision++}
    fun show(initial:String="")=with(host){
        close()
        val card=DefinitionCard(host,night)
        val sound=Pronounce(host)
        audio=sound
        val dlg=sheet("Look Up",night){d,v->
            val input=EditText(host).apply{
                hint="English word or phrase";setSingleLine()
                setTextColor(fg);setHintTextColor(sub);textSize=16f
                imeOptions=EditorInfo.IME_ACTION_SEARCH
                filters=arrayOf(android.text.InputFilter.LengthFilter(160))
            }
            val edit=row()
            val result=row(true)
            val saved=row(true)
            val back=label("Search another word  ·  Saved words",14,fg,bold,true)
            fun request(raw:String,count:Int=2){
                val q=lookupText(raw)
                if(q.isEmpty()){input.error="Enter a word";return}
                val stamp=++revision
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken,0)
                input.clearFocus()
                edit.visibility=View.GONE;saved.visibility=View.GONE
                result.removeAllViews();result.put(label("Looking up “$q”…",15,sub))
                back.visibility=View.VISIBLE
                worker.execute{
                    val found=runCatching{dictionary.lookup(q,count)}
                    host.runOnUiThread{
                        if(stamp!=revision || !d.isShowing || host.isDestroyed)return@runOnUiThread
                        result.removeAllViews()
                        if(found.isFailure){
                            result.put(label("The offline dictionary could not be opened.",15,fg))
                            return@runOnUiThread
                        }
                        val entry=found.getOrNull()
                        val word=entry?.word?:q
                        val key=word.lowercase(Locale.ROOT)
                        result.put(card.build(q,entry,prefs.contains(key),{keep->
                            val editor=prefs.edit()
                            if(keep)editor.putString(key,word) else editor.remove(key)
                            editor.apply()
                        },{sound.speak(word)},{request(q,count+5)},{translate(q)},{
                            val url=Uri.parse("https://en.wikipedia.org/wiki/Special:Search").buildUpon().appendQueryParameter("search",q).build()
                            if(!launch(Intent(Intent.ACTION_VIEW,url)))msg("No browser is available.")
                        }))
                        result.announceForAccessibility(entry?.word?:"No offline entry for $q")
                    }
                }
            }
            fun listWords(){
                revision++
                edit.visibility=View.VISIBLE;back.visibility=View.GONE
                saved.visibility=View.VISIBLE;result.removeAllViews();saved.removeAllViews()
                input.setText("")
                val words=prefs.all.values.filterIsInstance<String>().sortedBy{it.lowercase(Locale.ROOT)}
                saved.put(label("Saved words  ·  "+words.size,17,fg,display),top=16)
                if(words.isEmpty())saved.put(label("Words you save while reading will appear here.",14,sub),top=8)
                var start=0
                val more=label("Show more",14,fg,bold,true)
                fun appendWords(){
                    saved.removeView(more)
                    for(w in words.drop(start).take(30))saved.put(label(w,16,fg,display).apply{
                        minHeight=dp(46);pad(4,8);touch{request(w)}
                    })
                    start+=30
                    if(start<words.size)saved.put(more,MATCH,48)
                }
                more.touch{appendWords()};appendWords()
            }
            input.setOnEditorActionListener{_,_,_->request(input.text.toString());true}
            edit.put(input,0,WRAP,1f);edit.put(glyph("Search",fg){request(input.text.toString())},48,48)
            v.put(edit);v.put(result);v.put(saved)
            back.touch{listWords()};v.put(back,MATCH,48,top=5)
            if(initial.isBlank())listWords() else request(initial)
        }
        dlg.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog=dlg
        dlg.setOnDismissListener{
            sound.close()
            if(dialog===dlg){revision++;dialog=null;audio=null;resume()}
        }
    }
}
