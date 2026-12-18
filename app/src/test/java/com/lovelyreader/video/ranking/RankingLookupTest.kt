package com.lovelyreader.video.ranking

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RankingLookupTest {
    private val rows=listOf(
        row("b","剧情","CN",2026,10.0,32000),
        row("a","动作","CN",2026,8.0,20000),
        row("c","动作","US",2024,9.0,3),
        row("d","动作","CN",2026,8.0,20000)
    )
    private fun row(id:String,genre:String,region:String,year:Int,score:Double,votes:Int)=JSONObject()
        .put("canonicalId",id).put("displayTitle","测试作品$id").put("releaseYear",year)
        .put("genres",JSONArray().put(genre)).put("countries",JSONArray().put(region))
        .put("aggregateScore",score).put("sourceRatings",JSONArray().put(
            JSONObject().put("sourceId","imdb").put("value",score).put("voteCount",votes)))

    private val request=RankingRequest("aggregate","year",RankingMediaType.ALL,null,null,null,null,limit=2)
    private fun buildLookup():RankingLookup {
        val lookup=ByteArrayOutputStream()
        val source=ByteArrayOutputStream()
        DataOutputStream(lookup).use { out->
            out.writeUTF("camp1:fixture")
            out.writeInt(rows.size)
            listOf("CN|US","动作|剧情","ALL|MOVIE|SERIES","aggregate|source-imdb").forEach(out::writeUTF)
            rows.forEach { row->
                val bytes=row.toString().toByteArray()
                out.writeLong(source.size().toLong())
                out.writeInt(bytes.size)
                source.write(bytes)
                source.write("\r\n".toByteArray())
                out.writeUTF(row.getString("canonicalId"))
                out.writeByte(1)
                out.writeInt(row.getInt("releaseYear"))
                out.writeLong(if(row.getJSONArray("countries").getString(0)=="CN")1L else 2L)
                out.writeLong(if(row.getJSONArray("genres").getString(0)=="动作")1L else 2L)
                for(board in listOf("aggregate","source-imdb")) {
                    out.writeDouble(rankingBoardScore(row,board)!!)
                    out.writeInt(row.getJSONArray("sourceRatings").getJSONObject(0).getInt("voteCount"))
                }
            }
        }
        return RankingLookup({lookup.toByteArray().inputStream()},{source.toByteArray().inputStream()})
    }

    @Test fun indexed_order_matches_existing_score_genre_and_identity_rules_across_pages() {
        val engine=buildLookup()
        val expected=rows.sortedWith(compareByDescending<JSONObject> {
            rankingPreferredGenrePriority(listOf(it.getJSONArray("genres").getString(0)))
        }.thenByDescending { rankingBoardSortScore(it,"aggregate") }.thenBy {it.getString("canonicalId")})
        val first=engine.page("fixture",rows.size,request,0)
        val second=engine.page("fixture",rows.size,request,2)
        assertEquals(4,first.total)
        assertEquals(expected.map { it.getString("canonicalId") }, (first.rows+second.rows).map {it.getString("canonicalId")})
        assertEquals(expected.map { rankingBoardSortScore(it,"aggregate") },(first.rows+second.rows).map{it.getDouble("rankingScore")})
    }

    @Test fun combined_filters_cannot_mix_sources_or_return_adjacent_rows() {
        val engine=buildLookup()
        val limited=request.copy(boardId="source-imdb",region="US",genre="动作",year=2024,mediaType=RankingMediaType.MOVIE)
        assertEquals("测试作品c",engine.page("fixture",4,limited,0).rows.single().getString("displayTitle"))
        assertTrue(engine.page("fixture",4,limited.copy(year=2026),0).rows.isEmpty())
        assertTrue(engine.page("fixture",4,limited.copy(mediaType=RankingMediaType.SERIES),0).rows.isEmpty())
    }

    @Test fun obsolete_offsets_are_rejected_before_reading_a_page() {
        assertThrows(IllegalArgumentException::class.java){buildLookup().page("other",4,request,0)}
        assertThrows(IllegalArgumentException::class.java){buildLookup().page("fixture",4,request,5)}
    }
}
