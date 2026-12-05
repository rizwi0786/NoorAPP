package app.noor.domain.dhikr

/**
 * The tasbih said after each prayer: 33, 33 and 34 (Sahih Muslim 2726 mentions these counts).
 * The short meanings are display renderings; like all NOOR religious wording they should be
 * checked by the content reviewer before a public release.
 */
data class Dhikr(val arabic: String, val transliteration: String, val english: String, val urdu: String, val target: Int) {
    fun meaning(lang: String): String? = when (lang) { "ur" -> urdu; "ar" -> null; else -> english }
}

object Tasbih {
    val cycle: List<Dhikr> = listOf(
        Dhikr("سُبْحَانَ اللَّهِ", "Subhan Allah", "Glory be to Allah", "اللہ پاک ہے", 33),
        Dhikr("الْحَمْدُ لِلَّهِ", "Alhamdulillah", "All praise is for Allah", "تمام تعریفیں اللہ کے لیے ہیں", 33),
        Dhikr("اللَّهُ أَكْبَرُ", "Allahu Akbar", "Allah is the Greatest", "اللہ سب سے بڑا ہے", 34),
    )

    /** Count and phrase after one more tap: at the target the next phrase starts from zero. */
    fun next(phrase: Int, count: Int): Pair<Int, Int> {
        val p = phrase.coerceIn(0, cycle.lastIndex)
        return if (count + 1 >= cycle[p].target) ((p + 1) % cycle.size) to 0 else p to (count + 1)
    }
}
