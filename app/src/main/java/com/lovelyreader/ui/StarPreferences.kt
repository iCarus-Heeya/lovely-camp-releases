package com.lovelyreader.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.lovelyreader.domain.Book
import com.lovelyreader.ui.video.*
import java.io.File
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class StarPreferences(private val context: Context) {
    val prefs = context.getSharedPreferences("star_journal_v1", Context.MODE_PRIVATE)
    var scene by mutableIntStateOf(prefs.getInt("scene", 0).coerceIn(0, 2))
        private set
    var still by mutableStateOf(prefs.getBoolean("still",false))
        private set
    var lastBook by mutableStateOf(prefs.getString("lastBook",null))
        private set
    var edition by mutableIntStateOf(0)
        private set

    fun changeScene() {
        scene = (scene+1)%3
        prefs.edit().putInt("scene",scene).apply()
    }
    fun toggleMotion() {
        still = !still
        prefs.edit().putBoolean("still",still).apply()
    }
    fun rememberBook(id: String?) {
        lastBook = id
        prefs.edit().putString("lastBook",id).apply()
    }
    fun style(book: Book): Int {
        @Suppress("UNUSED_VARIABLE") val revision = edition
        return prefs.getInt("jacket:" + book.id,-1)
    }
    fun setStyle(book: Book, choice: Int) {
        prefs.edit().putInt("jacket:" + book.id,choice).apply()
        edition++
    }
    fun cover(book: Book) = AtomicFile(File(context.filesDir,"star-jackets/" + stableKey(book.id) + ".jpg"))
    fun forget(book: Book) {
        if (lastBook == book.id) rememberBook(null)
        cover(book).delete()
        prefs.edit().remove("jacket:" + book.id).apply()
        edition++
    }
    suspend fun writeJacket(book: Book, uri: Uri) {
        withContext(Dispatchers.IO) {
            require(uri.scheme == "content")
            val data = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBounded(8*1024*1024) }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data,0,data.size,opts)
            require(opts.outWidth > 0 && opts.outHeight > 0)
            opts.inJustDecodeBounds = false
            while (max(opts.outWidth, opts.outHeight)/opts.inSampleSize.coerceAtLeast(1) > 1280) {
                opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1)*2
            }
            val image = requireNotNull(BitmapFactory.decodeByteArray(data,0,data.size,opts))
            val dest = cover(book)
            dest.baseFile.parentFile?.mkdirs()
            val out = dest.startWrite()
            try {
                check(image.compress(Bitmap.CompressFormat.JPEG,90,out))
                dest.finishWrite(out)
            } catch (e: Exception) {
                dest.failWrite(out)
                throw e
            } finally { image.recycle() }
        }
        setStyle(book,6)
    }
}

internal fun Context.fileTitle(uri: Uri, fallback: String): String = contentResolver.query(
    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null,null,null
)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: fallback

internal fun Context.tip(msg: String) = Toast.makeText(this,msg,Toast.LENGTH_SHORT).show()

@Composable
internal fun PersonalJacket(book: Book, prefs: StarPreferences) {
    val image by produceState<ImageBitmap?>(null, book.id, prefs.edition) {
        value = withContext(Dispatchers.IO) {
            runCatching { prefs.cover(book).openRead().use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
    val bitmap = image
    if (bitmap == null) Foil(book.title,book.author,modifier=Modifier.fillMaxSize())
    else Image(bitmap,book.title,Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
}

@Composable
internal fun ManageBook(book: Book, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val prefs = LocalStars.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var choice by remember(book) { mutableIntStateOf(prefs.style(book)) }
    var remove by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            saving = true
            try {
                prefs.writeJacket(book,uri)
                onDismiss()
            } catch (_: Exception) { ctx.tip("图片无法读取，请选择 8 MB 以内的图片") }
            finally { saving=false }
        }
    }
    if (remove) AlertDialog(onDismissRequest={remove=false},title={Text("从书架移除《${book.title}》？")},
        text={Text("这本书的阅读进度、书签和离线正文也会移除。设备上的原文件会保留。")},
        confirmButton={TextButton(onClick=onRemove){Text("确认移除")}},
        dismissButton={TextButton(onClick={remove=false}){Text("取消")}})
    else AlertDialog(containerColor=Rice,onDismissRequest={if(!saving) onDismiss()},
        title={Word(book.title,21,Pine,lines=2)}, text={
            Column(Modifier.verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally) {
                Word(book.author,14,Jade)
                Spacer(Modifier.height(12.dp))
                Binding(book,Modifier.size(104.dp,150.dp),choice)
                Row(Modifier.fillMaxWidth().padding(vertical=14.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    repeat(6) { i ->
                        Box(Modifier.weight(1f).aspectRatio(.67f).border(if (choice==i) 2.dp else 0.dp,
                            if(choice==i) Jade else Color.Transparent).padding(3.dp).clickable { choice=i }) {
                            Foil(book.title,book.author,i,modifier=Modifier.fillMaxSize(),title=false)
                        }
                    }
                }
                Row {
                    TextButton(onClick={choice=-1}){Text("默认装帧")}
                    TextButton(enabled=!saving,onClick={upload.launch(arrayOf("image/*"))}){Text("用自己的图片")}
                }
                TextButton(enabled=!saving,onClick={remove=true}){Text("移出书架",color=Color(0xFF9D4640))}
            }
        },confirmButton={TextButton(enabled=!saving,onClick={prefs.setStyle(book,choice);onDismiss()}){Text("保存封面")}},
        dismissButton={TextButton(enabled=!saving,onClick=onDismiss){Text("取消")}})
}