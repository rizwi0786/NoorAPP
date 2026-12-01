package app.noor.domain.names

/**
 * Al-Asma' al-Husna — the 99 Names of Allah.
 *
 * "إِنَّ لِلَّهِ تِسْعَةً وَتِسْعِينَ اسْمًا، مِائَةً إِلَّا وَاحِدًا، مَنْ أَحْصَاهَا دَخَلَ الْجَنَّةَ"
 * (Sahih al-Bukhari 2736, Sahih Muslim 2677). The enumerated list and its order follow the narration
 * in Jami' at-Tirmidhi 3507, the list most widely memorised.
 *
 * Meanings are short renderings for display; like all NOOR religious content they should be checked
 * by the content reviewer before a public release.
 */
data class AllahName(
    val number: Int,
    val arabic: String,
    val transliteration: String,
    val english: String,
    val urdu: String,
) {
    /** Meaning in "en" / "ur"; null for Arabic (the name itself is shown). */
    fun meaning(lang: String): String? = when (lang) {
        "ur" -> urdu
        "ar" -> null
        else -> english
    }
}

object AsmaUlHusna {
    val all: List<AllahName> = listOf(
        n("الرَّحْمَٰنُ", "Ar-Rahman", "The Most Gracious", "نہایت مہربان"),
        n("الرَّحِيمُ", "Ar-Rahim", "The Most Merciful", "بے حد رحم فرمانے والا"),
        n("الْمَلِكُ", "Al-Malik", "The King, the Sovereign", "حقیقی بادشاہ"),
        n("الْقُدُّوسُ", "Al-Quddus", "The Most Holy", "ہر عیب سے پاک"),
        n("السَّلَامُ", "As-Salam", "The Source of Peace", "سلامتی دینے والا"),
        n("الْمُؤْمِنُ", "Al-Mu'min", "The Giver of Faith and Security", "امن و ایمان دینے والا"),
        n("الْمُهَيْمِنُ", "Al-Muhaymin", "The Guardian over all", "سب کا نگہبان"),
        n("الْعَزِيزُ", "Al-'Aziz", "The Almighty", "سب پر غالب"),
        n("الْجَبَّارُ", "Al-Jabbar", "The Compeller", "زبردست، بگڑی بنانے والا"),
        n("الْمُتَكَبِّرُ", "Al-Mutakabbir", "The Supreme in Greatness", "بڑائی والا"),
        n("الْخَالِقُ", "Al-Khaliq", "The Creator", "پیدا کرنے والا"),
        n("الْبَارِئُ", "Al-Bari'", "The Maker", "ٹھیک ٹھیک بنانے والا"),
        n("الْمُصَوِّرُ", "Al-Musawwir", "The Fashioner of Forms", "صورت گری کرنے والا"),
        n("الْغَفَّارُ", "Al-Ghaffar", "The Ever-Forgiving", "بار بار بخشنے والا"),
        n("الْقَهَّارُ", "Al-Qahhar", "The Subduer", "سب کو اپنے قابو میں رکھنے والا"),
        n("الْوَهَّابُ", "Al-Wahhab", "The Bestower", "بے حساب عطا کرنے والا"),
        n("الرَّزَّاقُ", "Ar-Razzaq", "The Provider", "رزق دینے والا"),
        n("الْفَتَّاحُ", "Al-Fattah", "The Opener", "رحمت کے دروازے کھولنے والا"),
        n("الْعَلِيمُ", "Al-'Alim", "The All-Knowing", "سب کچھ جاننے والا"),
        n("الْقَابِضُ", "Al-Qabid", "The Withholder", "روزی تنگ کرنے والا"),
        n("الْبَاسِطُ", "Al-Basit", "The Extender", "روزی کشادہ کرنے والا"),
        n("الْخَافِضُ", "Al-Khafid", "The Abaser", "پست کرنے والا"),
        n("الرَّافِعُ", "Ar-Rafi'", "The Exalter", "بلند کرنے والا"),
        n("الْمُعِزُّ", "Al-Mu'izz", "The Giver of Honour", "عزت دینے والا"),
        n("الْمُذِلُّ", "Al-Mudhill", "The Giver of Dishonour", "ذلت دینے والا"),
        n("السَّمِيعُ", "As-Sami'", "The All-Hearing", "سب کچھ سننے والا"),
        n("الْبَصِيرُ", "Al-Basir", "The All-Seeing", "سب کچھ دیکھنے والا"),
        n("الْحَكَمُ", "Al-Hakam", "The Judge", "فیصلہ فرمانے والا"),
        n("الْعَدْلُ", "Al-'Adl", "The Utterly Just", "سراپا عدل"),
        n("اللَّطِيفُ", "Al-Latif", "The Subtle, the Kind", "باریک بین، لطف فرمانے والا"),
        n("الْخَبِيرُ", "Al-Khabir", "The All-Aware", "ہر بات سے باخبر"),
        n("الْحَلِيمُ", "Al-Halim", "The Forbearing", "بڑا بردبار"),
        n("الْعَظِيمُ", "Al-'Azim", "The Magnificent", "بڑی عظمت والا"),
        n("الْغَفُورُ", "Al-Ghafur", "The All-Forgiving", "بہت بخشنے والا"),
        n("الشَّكُورُ", "Ash-Shakur", "The Most Appreciative", "قدر دان"),
        n("الْعَلِيُّ", "Al-'Aliyy", "The Most High", "سب سے بلند"),
        n("الْكَبِيرُ", "Al-Kabir", "The Most Great", "سب سے بڑا"),
        n("الْحَفِيظُ", "Al-Hafiz", "The Preserver", "حفاظت فرمانے والا"),
        n("الْمُقِيتُ", "Al-Muqit", "The Sustainer", "سب کو روزی پہنچانے والا"),
        n("الْحَسِيبُ", "Al-Hasib", "The Reckoner", "حساب لینے والا، کافی"),
        n("الْجَلِيلُ", "Al-Jalil", "The Majestic", "بڑے جلال والا"),
        n("الْكَرِيمُ", "Al-Karim", "The Most Generous", "بڑا کرم فرمانے والا"),
        n("الرَّقِيبُ", "Ar-Raqib", "The Watchful", "نگرانی فرمانے والا"),
        n("الْمُجِيبُ", "Al-Mujib", "The Responsive", "دعائیں قبول فرمانے والا"),
        n("الْوَاسِعُ", "Al-Wasi'", "The All-Encompassing", "وسعت والا"),
        n("الْحَكِيمُ", "Al-Hakim", "The All-Wise", "حکمت والا"),
        n("الْوَدُودُ", "Al-Wadud", "The Most Loving", "بہت محبت فرمانے والا"),
        n("الْمَجِيدُ", "Al-Majid", "The Most Glorious", "بڑی شان والا"),
        n("الْبَاعِثُ", "Al-Ba'ith", "The Resurrector", "مردوں کو زندہ کر کے اٹھانے والا"),
        n("الشَّهِيدُ", "Ash-Shahid", "The Witness", "ہر چیز پر گواہ"),
        n("الْحَقُّ", "Al-Haqq", "The Truth", "سچا، برحق"),
        n("الْوَكِيلُ", "Al-Wakil", "The Trustee", "کارساز"),
        n("الْقَوِيُّ", "Al-Qawiyy", "The Most Strong", "بڑی قوت والا"),
        n("الْمَتِينُ", "Al-Matin", "The Firm", "نہایت مضبوط"),
        n("الْوَلِيُّ", "Al-Waliyy", "The Protecting Friend", "دوست و مددگار"),
        n("الْحَمِيدُ", "Al-Hamid", "The Praiseworthy", "تعریف کے لائق"),
        n("الْمُحْصِي", "Al-Muhsi", "The Accounter", "ہر چیز کو شمار رکھنے والا"),
        n("الْمُبْدِئُ", "Al-Mubdi'", "The Originator", "پہلی بار پیدا کرنے والا"),
        n("الْمُعِيدُ", "Al-Mu'id", "The Restorer", "دوبارہ پیدا کرنے والا"),
        n("الْمُحْيِي", "Al-Muhyi", "The Giver of Life", "زندگی دینے والا"),
        n("الْمُمِيتُ", "Al-Mumit", "The Bringer of Death", "موت دینے والا"),
        n("الْحَيُّ", "Al-Hayy", "The Ever-Living", "ہمیشہ زندہ"),
        n("الْقَيُّومُ", "Al-Qayyum", "The Self-Subsisting Sustainer", "سب کو قائم رکھنے والا"),
        n("الْوَاجِدُ", "Al-Wajid", "The Finder, who lacks nothing", "جو چاہے پا لینے والا"),
        n("الْمَاجِدُ", "Al-Majid", "The Noble", "بزرگی والا"),
        n("الْوَاحِدُ", "Al-Wahid", "The One", "ایک"),
        n("الْأَحَدُ", "Al-Ahad", "The Unique", "یکتا"),
        n("الصَّمَدُ", "As-Samad", "The Eternal Refuge", "بے نیاز، سب کا سہارا"),
        n("الْقَادِرُ", "Al-Qadir", "The All-Capable", "قدرت والا"),
        n("الْمُقْتَدِرُ", "Al-Muqtadir", "The All-Powerful", "کامل قدرت والا"),
        n("الْمُقَدِّمُ", "Al-Muqaddim", "The Expediter", "آگے کرنے والا"),
        n("الْمُؤَخِّرُ", "Al-Mu'akhkhir", "The Delayer", "پیچھے کرنے والا"),
        n("الْأَوَّلُ", "Al-Awwal", "The First", "سب سے پہلا"),
        n("الْآخِرُ", "Al-Akhir", "The Last", "سب سے آخر"),
        n("الظَّاهِرُ", "Az-Zahir", "The Manifest", "ظاہر"),
        n("الْبَاطِنُ", "Al-Batin", "The Hidden", "پوشیدہ"),
        n("الْوَالِي", "Al-Wali", "The Governor", "سب کا والی و مالک"),
        n("الْمُتَعَالِي", "Al-Muta'ali", "The Most Exalted", "سب سے برتر"),
        n("الْبَرُّ", "Al-Barr", "The Source of All Goodness", "بڑا احسان فرمانے والا"),
        n("التَّوَّابُ", "At-Tawwab", "The Ever-Accepting of Repentance", "توبہ قبول فرمانے والا"),
        n("الْمُنْتَقِمُ", "Al-Muntaqim", "The Avenger", "بدلہ لینے والا"),
        n("الْعَفُوُّ", "Al-'Afuww", "The Pardoner", "بہت معاف فرمانے والا"),
        n("الرَّءُوفُ", "Ar-Ra'uf", "The Most Kind", "نہایت شفیق"),
        n("مَالِكُ الْمُلْكِ", "Malik al-Mulk", "Owner of All Sovereignty", "ساری بادشاہی کا مالک"),
        n("ذُو الْجَلَالِ وَالْإِكْرَامِ", "Dhu al-Jalali wa al-Ikram", "Lord of Majesty and Generosity", "جلال اور اکرام والا"),
        n("الْمُقْسِطُ", "Al-Muqsit", "The Equitable", "انصاف فرمانے والا"),
        n("الْجَامِعُ", "Al-Jami'", "The Gatherer", "سب کو جمع کرنے والا"),
        n("الْغَنِيُّ", "Al-Ghaniyy", "The Self-Sufficient", "بے پروا، غنی"),
        n("الْمُغْنِي", "Al-Mughni", "The Enricher", "غنی کر دینے والا"),
        n("الْمَانِعُ", "Al-Mani'", "The Preventer", "روک دینے والا"),
        n("الضَّارُّ", "Ad-Darr", "The Distresser", "ضرر پہنچانے والا"),
        n("النَّافِعُ", "An-Nafi'", "The Bringer of Benefit", "نفع پہنچانے والا"),
        n("النُّورُ", "An-Nur", "The Light", "نور"),
        n("الْهَادِي", "Al-Hadi", "The Guide", "ہدایت دینے والا"),
        n("الْبَدِيعُ", "Al-Badi'", "The Incomparable Originator", "بے مثال پیدا کرنے والا"),
        n("الْبَاقِي", "Al-Baqi", "The Everlasting", "ہمیشہ باقی رہنے والا"),
        n("الْوَارِثُ", "Al-Warith", "The Inheritor of All", "سب کا وارث"),
        n("الرَّشِيدُ", "Ar-Rashid", "The Guide to the Right Path", "سیدھی راہ دکھانے والا"),
        n("الصَّبُورُ", "As-Sabur", "The Most Patient", "بڑا صبر فرمانے والا"),
    ).mapIndexed { i, x -> x.copy(number = i + 1) }


    private fun n(ar: String, tr: String, en: String, ur: String) = AllahName(0, ar, tr, en, ur)

    /** A new Name every [minutesPerName] minutes (default: every hour), cycling through all 99 in order. */
    fun forEpochMinute(epochMinute: Long, minutesPerName: Int = 60): AllahName =
        all[((epochMinute / minutesPerName) % all.size).toInt()]

    /** The Name for a calendar day (epoch day), used for "Name of Allah for today". */
    fun forEpochDay(epochDay: Long): AllahName = all[Math.floorMod(epochDay, all.size.toLong()).toInt()]
}
