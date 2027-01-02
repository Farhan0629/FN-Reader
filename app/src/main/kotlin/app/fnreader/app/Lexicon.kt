package app.fnreader.app

import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream

data class Meaning(val part:String,val definition:String,val example:String,val synonyms:List<String>)
data class DictionaryEntry(val word:String,val pronunciation:String,val meanings:List<Meaning>,val total:Int)
private val whitespace=Regex("\\s+")
fun lookupText(text:String):String = text.trim{!it.isLetterOrDigit()}.replace(whitespace," ")

// Each block is a small independently compressed slice of the alphabet or
// meaning table. Keep a bounded working set, and only open assets on demand.
class Lexicon(private val open:(String)->InputStream){
    private val bounds by lazy{open("index.txt").bufferedReader().use{it.readLines()}}
    private val cache=object:LinkedHashMap<String,List<String>>(16,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,List<String>>?)=size>12
    }
    private fun block(name:String)=cache.getOrPut(name){
        GZIPInputStream(open(name+".bin")).bufferedReader().use{it.readLines()}
    }
    private fun head(key:String):List<String>?{
        val i=bounds.binarySearch(key).let{if(it<0)-it-2 else it}
        if(i<0)return null
        val lines=block("w"+i)
        val at=lines.binarySearch{it.substringBefore('\t').compareTo(key)}
        return lines.getOrNull(at)?.split('\t')
    }
    private fun variants(s:String):Set<String>{
        val out=linkedSetOf(s)
        if(s.endsWith("'s")){
            val poss=s.dropLast(2)
            out.add(poss)
            if(poss.endsWith("s"))out.add(poss.dropLast(1))
        }
        if('-' in s){out.add(s.replace('-',' '));out.add(s.replace("-",""))}
        if(' ' in s)out.add(s.replace(' ','-'))
        val plain=Normalizer.normalize(s,Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"")
        if(plain!=s)out.add(plain)
        if(s.length>3){
            if(s.endsWith("ies") || s.endsWith("ied"))out.add(s.dropLast(3)+"y")
            if(s.endsWith("ves")){out.add(s.dropLast(3)+"f");out.add(s.dropLast(3)+"fe")}
            if(s.endsWith("s") && !s.endsWith("ss"))out.add(s.dropLast(1))
            if(s.endsWith("es"))out.add(s.dropLast(2))
            for(suffix in listOf("ing","ed","er","est"))if(s.endsWith(suffix)){
                val base=s.dropLast(suffix.length)
                if(base.length<2)continue
                if(base.last()==base[base.length-2])out.add(base.dropLast(1))
                if(base.endsWith('i'))out.add(base.dropLast(1)+"y")
                out.add(base+"e");out.add(base)
            }
        }
        return out
    }
    @Synchronized fun lookup(text:String,limit:Int=3):DictionaryEntry? {
        if(text.length>160)return null
        val q=lookupText(text).lowercase(Locale.ROOT).replace('’','\'').replace('‑','-').replace('‐','-')
        if(q.isEmpty())return null
        for(key in variants(q)){
            val h=head(key)?:continue
            val entry=if(h[2].isNotEmpty())h else h[3].split('|').firstNotNullOfOrNull{root->
                head(root)?.takeIf{it[2].isNotEmpty()}
            }?:continue
            val indexes=entry[2].split(',')
            val meanings=indexes.take(limit.coerceIn(1,128)).map{v->
                val id=v.toInt()
                val parts=block("s"+id/256)[id%256].split('\t')
                val pos=when(parts[0]){"v"->"verb";"a"->"adjective";"r"->"adverb";"n"->"noun";else->parts[0]}
                Meaning(pos,parts[1],parts[2],parts[3].split('|').filterNot{it.isBlank() || it.equals(entry[0],true)}.take(5))
            }
            return DictionaryEntry(entry[0],entry[1],meanings,indexes.size)
        }
        return null
    }
}
