package com.lovelyreader.video.ranking

import java.io.DataInputStream
import java.io.InputStream
import java.util.PriorityQueue
import org.json.JSONObject

internal data class ChartPage(val rows:List<JSONObject>,val total:Int)

/** APK-only, versioned acceleration for the immutable local catalogue. Network
 * feeds always use their own index and never share offsets with bundled data. */
internal class RankingLookup(
    private val table: () -> InputStream,
    private val rows: () -> InputStream
) {
    private data class Ref(val offset:Long,val size:Int,val id:String,val preferred:Boolean,val score:Double)
    private val order=compareByDescending<Ref> { it.preferred }.thenByDescending { it.score }.thenBy { it.id }

    fun page(fingerprint:String,count:Int,request:RankingRequest,offset:Int):ChartPage {
        require(offset in 0..count && request.limit in 1..50 && request.language==null)
        val span=offset+request.limit
        val heap=PriorityQueue(order.reversed())
        var total=0
        DataInputStream(table().buffered(65536)).use { input ->
            require(input.readUTF()=="camp1:$fingerprint" && input.readInt()==count)
            fun dictionary()=input.readUTF().split('|')
            fun bit(id:String?,options:List<String>):Long {
                if(id==null) return 0L
                val index=options.indexOf(id)
                require(index in 0..63)
                return 1L shl index
            }
            val country=bit(request.region,dictionary())
            val genres=dictionary()
            val genre=bit(request.genre,genres)
            val preferred=genres.filter { rankingPreferredGenrePriority(listOf(it))>0 }.fold(0L) {
                bits,name -> bits or bit(name,genres)
            }
            val media=dictionary().indexOf(request.mediaType.name)
            val boards=dictionary()
            val board=boards.indexOf(request.boardId)
            require(board>=0 && media>=0)
            repeat(count) {
                val start=input.readLong()
                val length=input.readInt()
                val id=input.readUTF()
                val type=input.readUnsignedByte()
                val year=input.readInt()
                val countries=input.readLong()
                val labels=input.readLong()
                var value=Double.NaN
                var votes=0
                for (i in boards.indices) {
                    val score=input.readDouble()
                    val weight=input.readInt()
                    if(i==board) { value=score; votes=weight }
                }
                if(!value.isFinite() || (request.mediaType!=RankingMediaType.ALL && media!=type)
                    || (request.year!=null && year!=request.year) || countries and country != country
                    || labels and genre != genre) return@repeat
                total++
                val ref=Ref(start,length,id,labels and preferred != 0L,rankingBayesianScore(value,votes))
                if(heap.size<span) heap.add(ref) else if(order.compare(ref,heap.peek())<0) {
                    heap.poll()
                    heap.add(ref)
                }
            }
        }
        require(offset<=total)
        val page=heap.sortedWith(order).drop(offset)
        if(page.isEmpty()) return ChartPage(emptyList(),total)
        // One sequential pass through the compressed APK, in byte order. Validate
        // identities before returning any rows and restore score order afterwards.
        val found=HashMap<Long,JSONObject>()
        DataInputStream(rows().buffered(65536)).use { source ->
            var current=0L
            for(ref in page.sortedBy { it.offset }) {
                require(ref.offset>=current && ref.size in 1..1048576)
                while (current<ref.offset) {
                    val skipped=source.skip(ref.offset-current)
                    check(skipped>0)
                    current+=skipped
                }
                val raw=ByteArray(ref.size)
                source.readFully(raw)
                current+=ref.size
                val row=JSONObject(raw.toString(Charsets.UTF_8))
                check(row.getString("canonicalId")==ref.id && rankingBoardSortScore(row,request.boardId)==ref.score)
                found[ref.offset]=row.put("rankingScore",ref.score)
            }
        }
        return ChartPage(page.map { found.getValue(it.offset) },total)
    }
}
