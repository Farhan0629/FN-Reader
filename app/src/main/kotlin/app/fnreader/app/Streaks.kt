package app.fnreader.app

import android.content.Context
import java.security.MessageDigest

class Streaks(context:Context) {
    private val prefs=context.getSharedPreferences("reading_days",0)
    private val ledger=ReadingDays(prefs.getLong("day",localDay()),
        prefs.getStringSet("pages",null).orEmpty(),
        prefs.getString("history","").orEmpty().split(',').mapNotNull{it.toLongOrNull()})
    private val messages by lazy {
        context.assets.open("letters.txt").bufferedReader().useLines{input->
            input.map{it.trim()}.filter{it.isNotEmpty()}.distinct().toList()
        }
    }
    var celebrate:Boolean
        get()=prefs.getBoolean("celebrate",true)
        set(value){prefs.edit().putBoolean("celebrate",value).apply()}
    fun message(s:DayStats)=s.message(messages)
    fun stats()=ledger.stats(localDay())
    fun counted(key:String,day:Long)=ledger.date>day || (ledger.date==day&&ledger.has(key))
    fun visit(key:String,day:Long):DayStats?{
        if(counted(key,day))return null
        val award=ledger.visit(day,key)
        val edit=prefs.edit().putLong("day",ledger.date).putStringSet("pages",ledger.keys.toSet())
        if(award)edit.putString("history",ledger.history.joinToString(","))
        edit.apply()
        return if(award)ledger.stats(day) else null
    }
}

// A stable file reference also covers removing and re-importing the same URI.
fun bookToken(uri:String):String = android.util.Base64.encodeToString(
    MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()),android.util.Base64.NO_WRAP)
