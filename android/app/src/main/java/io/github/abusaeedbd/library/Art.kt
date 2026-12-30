package io.github.abusaeedbd.library

// The cover pictures, on a 100 x 100 field. Made from the website's drawings.
class Op(val path: String, val color: Long, val stroke: Float = 0f)

val ART: Map<String, List<Op>> = mapOf(
    "novel" to listOf(
        Op("M 83,34 A 17,17 0 0,1 66,51 A 17,17 0 0,1 49,34 A 17,17 0 0,1 66,17 A 17,17 0 0,1 83,34 Z", 0xFFF4B65AL),
        Op("M 0,74 Q 22,44 45,66 T 100,56 L 100,100 L 0,100 Z", 0x30000000L),
        Op("M 0,86 Q 30,64 58,80 T 100,74 L 100,100 L 0,100 Z", 0xFFFFF6E9L),
        Op("M 27,72 L 27,54 l 9,-7 l 9,7 l 0,20 z", 0xFFF4B65AL)
    ),
    "poetry" to listOf(
        Op("M 22,84 C 24,48 44,20 82,14 C 80,46 62,68 34,72 Z", 0xFFFFF6E9L),
        Op("M 16,92 C 30,64 48,44 70,27", 0x30000000L, 4.0f),
        Op("M 44,88 l 38,0", 0xFFF4B65AL, 5.0f)
    ),
    "story" to listOf(
        Op("M 36,20 l 28,0 l 12,34 L 24,54 z", 0xFFF4B65AL),
        Op("M 47,54 l 6,0 l 0,26 l -6,0 z", 0xFFFFF6E9L),
        Op("M 32,80 l 36,0 l 0,8 L 32,88 z", 0xFFFFF6E9L),
        Op("M 24,54 l 52,0 l 14,34 L 10,88 z", 0x22FFFFFFL)
    ),
    "history" to listOf(
        Op("M 14,34 L 50,12 l 36,22 l 0,6 L 14,40 z", 0xFFFFF6E9L),
        Op("M 22,46 l 11,0 l 0,32 L 22,78 z M 44.5,46 l 11,0 l 0,32 l -11,0 z M 67,46 l 11,0 l 0,32 L 67,78 z", 0xFFF4B65AL),
        Op("M 14,82 l 72,0 l 0,8 L 14,90 z", 0xFFFFF6E9L)
    ),
    "life" to listOf(
        Op("M 90,50 A 40,40 0 0,1 50,90 A 40,40 0 0,1 10,50 A 40,40 0 0,1 50,10 A 40,40 0 0,1 90,50 Z", 0x30000000L),
        Op("M 65,40 A 15,15 0 0,1 50,55 A 15,15 0 0,1 35,40 A 15,15 0 0,1 50,25 A 15,15 0 0,1 65,40 Z", 0xFFF4B65AL),
        Op("M 20,84 c 4,-20 16,-26 30,-26 s 26,6 30,26 z", 0xFFFFF6E9L)
    ),
    "faith" to listOf(
        Op("M 50,8.2 l 10.8,16.2 l 18.9,-3.6 l -3.6,18.9 l 16.2,10.8 l -16.2,10.8 l 3.6,18.9 l -18.9,-3.6 l -10.8,16.2 l -10.8,-16.2 l -18.9,3.6 l 3.6,-18.9 L 7.7,50.5 l 16.2,-10.8 l -3.6,-18.9 l 18.9,3.6 z", 0xFFFFF6E9L),
        Op("M 58,34 a 18,18 0 1,0 8,30 a 22,22 0 0,1 -8,-30 z", 0xFFF4B65AL)
    ),
    "science" to listOf(
        Op("M 72,50 A 22,22 0 0,1 50,72 A 22,22 0 0,1 28,50 A 22,22 0 0,1 50,28 A 22,22 0 0,1 72,50 Z", 0xFFF4B65AL),
        Op("M 32,42 q 18,10 38,-4 M 30,56 q 22,10 40,0", 0x30000000L, 4.0f),
        Op("M 91.3464753146,34.9511136937 A 44,13 -20 0,1 54.4462618632,62.2160040702 A 44,13 -20 0,1 8.65352468542,65.0488863063 A 44,13 -20 0,1 45.5537381368,37.7839959298 A 44,13 -20 0,1 91.3464753146,34.9511136937 Z", 0xFFFFF6E9L, 5.0f),
        Op("M 20,22 A 4,4 0 0,1 16,26 A 4,4 0 0,1 12,22 A 4,4 0 0,1 16,18 A 4,4 0 0,1 20,22 Z", 0xFFFFF6E9L),
        Op("M 89,80 A 5,5 0 0,1 84,85 A 5,5 0 0,1 79,80 A 5,5 0 0,1 84,75 A 5,5 0 0,1 89,80 Z", 0xFFFFF6E9L)
    ),
    "growth" to listOf(
        Op("M 6,88 L 40,34 l 16,24 l 10,-14 l 28,44 z", 0xFFFFF6E9L),
        Op("M 40,34 l 9,14 l -9,6 l -9,-6 z", 0x30000000L),
        Op("M 40,34 L 40,10", 0xFFFFF6E9L, 3.0f),
        Op("M 41,10 l 20,7 l -20,8 z", 0xFFF4B65AL)
    ),
    "child" to listOf(
        Op("M 56,8 L 84,38 L 52,62 L 30,32 z", 0xFFFFF6E9L),
        Op("M 56,8 L 52,62 M 30,32 l 54,6", 0x30000000L, 3.0f),
        Op("M 52,62 q -14,6 -8,16 t -14,14", 0xFFFFF6E9L, 3.0f),
        Op("M 40,72 l 12,3 l -8,8 z M 28,86 l 11,4 l -9,6 z", 0xFFF4B65AL)
    ),
    "crime" to listOf(
        Op("M 69,42 A 27,27 0 0,1 42,69 A 27,27 0 0,1 15,42 A 27,27 0 0,1 42,15 A 27,27 0 0,1 69,42 Z", 0x33FFFFFFL),
        Op("M 69,42 A 27,27 0 0,1 42,69 A 27,27 0 0,1 15,42 A 27,27 0 0,1 42,15 A 27,27 0 0,1 69,42 Z", 0xFFFFF6E9L, 8.0f),
        Op("M 63,63 L 87,88", 0xFFF4B65AL, 12.0f),
        Op("M 30,36 q 8,-10 18,-6", 0xFFFFF6E9L, 4.0f)
    ),
    "other" to listOf(
        Op("M 50,92 L 50,42", 0xFFFFF6E9L, 5.0f),
        Op("M 50,50 C 20,52 14,34 14,18 c 22,0 36,10 36,32 z", 0xFFFFF6E9L),
        Op("M 50,66 c 0,-22 14,-32 36,-32 c 0,18 -8,32 -36,32 z", 0xFFF4B65AL)
    )
)

private val KINDS = listOf(
    "crime" to "crime|thriller|mystery|detective|গোয়েন্দা|রহস্য|থ্রিলার|অপরাধ",
    "story" to "short stor|stories|গল্প",
    "poetry" to "poe|কবিতা|কাব্য|ছড়া",
    "history" to "histor|politic|ইতিহাস|রাজনীতি|মুক্তিযুদ্ধ",
    "life" to "biograph|memoir|autobio|জীবনী|স্মৃতিকথা",
    "faith" to "relig|islam|quran|hadith|faith|spirit|ধর্ম|ইসলাম|কুরআন|হাদিস",
    "science" to "scien|tech|math|physic|computer|space|বিজ্ঞান|প্রযুক্তি|গণিত",
    "growth" to "self|business|career|motivat|money|health|উন্নয়ন|ব্যবসা|অনুপ্রেরণা|স্বাস্থ্য",
    "child" to "child|kid|comic|manga|শিশু|কিশোর|কমিক",
    "novel" to "novel|fiction|romance|classic|literature|উপন্যাস|সাহিত্য|চিরায়ত"
).map { (k, v) -> k to v.split("|").map(::plain) }

fun kindOf(category: String?): String {
    val c = plain(category)
    return KINDS.firstOrNull { (_, words) -> words.any { it in c } }?.first ?: "other"
}
