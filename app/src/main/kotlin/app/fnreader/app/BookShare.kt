package app.fnreader.app

import android.content.*
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.FileNotFoundException

/** Linked books keep their provider URI. Only private offline copies need an app URI. */
object BookShare {
    private fun filename(e:Entry):String{
        val name=e.title.replace(Regex("""[\p{Cntrl}\\/:*?"<>|]""")," ").trim(' ','.')
            .replace(Regex("""(?i)\.(epub|pdf)$"""),"").take(60).trim().ifEmpty{"Book"}
        return name+(if(e.epub)".epub" else ".pdf")
    }
    fun uri(ctx:Context,e:Entry):Uri{
        if(!e.local)return Uri.parse(e.uri).also{require(it.scheme=="content" && it.authority!=ctx.packageName+".books")}
        return Uri.Builder().scheme("content").authority(ctx.packageName+".books")
            .appendPath(e.id).appendPath(filename(e)).build()
    }
    fun intent(ctx:Context,e:Entry):Intent {
        val address=uri(ctx,e)
        return Intent(Intent.ACTION_SEND).apply{
            type=if(e.epub)"application/epub+zip" else "application/pdf"
            putExtra(Intent.EXTRA_STREAM,address)
            clipData=ClipData.newRawUri(filename(e),address)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

/** This non-exported provider serves only saved offline files, by exact URI.
 * Neither a caller-supplied name nor a path segment is used as a filesystem path. */
class BookShareProvider:ContentProvider(){
    override fun onCreate()=true
    private fun book(uri:Uri):Entry? {
        val ctx=context?:return null
        val id=uri.pathSegments.firstOrNull()?:return null
        if(!id.matches(Regex("sample|[a-f0-9-]{36}")))return null
        return Entry.all(ctx).firstOrNull{it.local && it.id==id && BookShare.uri(ctx,it)==uri && it.file(ctx).isFile}
    }
    override fun getType(uri:Uri):String?=when{
        uri.lastPathSegment?.endsWith(".pdf")==true->"application/pdf"
        uri.lastPathSegment?.endsWith(".epub")==true->"application/epub+zip"
        else->null
    }
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
        if(mode!="r")throw FileNotFoundException("Books are read-only")
        val e=book(uri)?:throw FileNotFoundException("Book unavailable")
        return ParcelFileDescriptor.open(e.file(requireNotNull(context)),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor?{
        val e=book(uri)?:return null
        val supported=listOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE,"mime_type")
        val cols=(projection?.filter{it in supported}?:supported).toTypedArray()
        return MatrixCursor(cols,1).apply{
            val row=newRow()
            for(col in cols)row.add(when(col){
                OpenableColumns.DISPLAY_NAME->uri.lastPathSegment
                OpenableColumns.SIZE->e.file(requireNotNull(context)).length()
                else->this@BookShareProvider.getType(uri)
            })
        }
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
