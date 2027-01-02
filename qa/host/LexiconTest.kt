import app.fnreader.app.*
import java.io.File
fun main(args:Array<String>){
    var files=0
    val lex=Lexicon{files++;File(args[0],it).inputStream()}
    check(files==0)
    fun entry(s:String)=checkNotNull(lex.lookup(s)){s}
    val verdict=entry("“Verdict,”")
    check(verdict.word=="verdict" && verdict.pronunciation.isNotBlank())
    check(verdict.meanings.first().definition.contains("jury") && verdict.meanings.first().synonyms.isNotEmpty())
    check(files<=5)
    val before=files
    repeat(5){entry("VERDICT")}
    check(files==before)
    for((a,b) in listOf("‘incentive!’" to "incentive","rivers" to "river","children" to "child","mice" to "mouse","went" to "go","sprinted" to "sprint","sailor’s" to "sailor","ice\n cream" to "ice cream","take off" to "take off")){
        check(entry(a).word==b){"$a returned "+entry(a).word}
    }
    check(entry("didn’t").meanings.first().part=="contraction")
    check(entry("with").meanings.first().synonyms.isEmpty())
    check(entry("the").meanings.first().part=="determiner")
    check(entry("irretrievably").meanings.first().example.isNotBlank())
    check(entry("quiet").total>3 && lex.lookup("quiet",12)!!.meanings.size==12)
    check(lex.lookup("   ")==null && lex.lookup("zzzzqwerty")==null && lex.lookup("x".repeat(161))==null)
    println("PASS punctuation, IPA, synonyms, inflections, phrases, examples, limits, cache and missing entries")
}
