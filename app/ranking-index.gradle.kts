import groovy.json.JsonSlurper
import java.io.DataOutputStream

// Generate a lookup table from the exact catalogue going into this APK. Scores stay
// raw here. The ranking engine still owns the Bayesian formula and genre priority.
val catalog = file("src/main/assets/ranking")
val generated = layout.buildDirectory.dir("generated/campCatalog")
val buildRankingLookup by tasks.registering {
    val index = catalog.resolve("catalog-index.json")
    val items = catalog.resolve("items.ndjson")
    val posters = catalog.resolve("posters")
    inputs.files(index, items)
    inputs.dir(posters)
    outputs.dir(generated)
    doLast {
        val out = generated.get().dir("ranking").asFile.apply { mkdirs() }
        val parser = JsonSlurper()
        val header = parser.parseText(index.readText()) as Map<*, *>
        val caps = header["capabilities"] as Map<*, *>
        fun ids(key:String) = (caps[key] as List<*>).map { (it as Map<*, *>)["id"].toString() }
        val regions = ids("regions")
        val genres = ids("genres")
        val media = (caps["mediaTypes"] as List<*>).map { it.toString() }
        val boards = ids("boards")
        val existing = posters.listFiles().orEmpty().map { it.name }.toSet()
        val unsafe = Regex("[^a-zA-Z0-9._-]")
        val table = out.resolve("lookup.bin")
        val showcase = out.resolve("showcase.ndjson")
        // A future catalogue with more dimensions can use the original stream.
        if (regions.size > 64 || genres.size > 64 || media.size > 255 || !items.isFile) {
            table.writeBytes(byteArrayOf())
            showcase.writeText("")
            return@doLast
        }
        fun bits(values:Any?, dictionary:List<String>): Long {
            var mask=0L
            for (v in (values as? List<*>).orEmpty()) {
                val bit=dictionary.indexOf(v)
                if(bit>=0) mask=mask or (1L shl bit)
            }
            return mask
        }
        var position=0L
        var count=0
        val lf=items.inputStream().buffered().use { bytes ->
            var prev=-1
            var b=bytes.read()
            while (b>=0 && b!=10) { prev=b; b=bytes.read() }
            if (prev==13) 2L else 1L
        }
        DataOutputStream(table.outputStream().buffered()).use { data ->
            data.writeUTF("camp1:" + header["catalogFingerprint"])
            data.writeInt((header["itemCount"] as Number).toInt())
            for(dictionary in listOf(regions,genres,media,boards)) data.writeUTF(dictionary.joinToString("|"))
            showcase.bufferedWriter().use { gallery ->
                items.forEachLine(Charsets.UTF_8) { raw ->
                    val start=position
                    val length=raw.toByteArray(Charsets.UTF_8).size
                    position += length + lf
                    if(raw.isNotBlank()) {
                        val row=parser.parseText(raw) as Map<*, *>
                        val id=row["canonicalId"].toString()
                        val ratings=(row["sourceRatings"] as? List<*>).orEmpty().filterIsInstance<Map<*,*>>()
                        data.writeLong(start)
                        data.writeInt(length)
                        data.writeUTF(id)
                        data.writeByte(media.indexOf(row["mediaType"]))
                        data.writeInt((row["releaseYear"] as? Number)?.toInt() ?: -1)
                        data.writeLong(bits(row["countries"],regions))
                        data.writeLong(bits(row["genres"],genres))
                        for (board in boards) {
                            val votes = if (board=="aggregate") ratings else ratings.filter { it["sourceId"]==board.removePrefix("source-") }
                            val score = if (board=="aggregate") row["aggregateScore"] else votes.firstOrNull { it["value"]!=null }?.get("value")
                            data.writeDouble((score as? Number)?.toDouble() ?: Double.NaN)
                            data.writeInt(votes.maxOfOrNull { (it["voteCount"] as? Number)?.toInt() ?: 0 } ?: 0)
                        }
                        if ((unsafe.replace(id,"_")+".img") in existing) gallery.appendLine(raw)
                        count++
                    }
                }
            }
        }
        check(count==(header["itemCount"] as Number).toInt() && position-items.length() in 0L..lf) {
            "Catalogue index and rows differ. Rebuild them together."
        }
    }
}
tasks.matching { it.name=="preBuild" || (it.name.startsWith("merge") && it.name.endsWith("Assets")) }
    .configureEach { dependsOn(buildRankingLookup) }
