package com.montajpro.core.quran

import com.montajpro.core.templates.Said

/**
 * A reciter whose murattal the Islamic Network audio server publishes ayah by ayah. The recitations
 * belong to their reciters; the server's terms allow downloading them for personal and educational
 * use. None of these reciters' first-ayah files holds the basmala, which is a file of its own.
 */
data class Reciter(
    /** The server's name for the recitation; also the folder it is kept in on the device. */
    val id: String,
    val name: Said,
    /** The bitrate asked for, in kbit/s. */
    val bitrate: Int,
) {
    /** @param number the ayah's place among all 6236, see [ayahNumber]. */
    fun url(number: Int): String = "https://cdn.islamic.network/quran/audio/$bitrate/$id/$number.mp3"

    /** A rough size of the whole recitation: about thirty hours at this bitrate. */
    val approximateBytes: Long get() = bitrate * 1000L / 8 * RECITATION_SECONDS

    private companion object {
        const val RECITATION_SECONDS = 30L * 3600
    }
}

val RECITERS: List<Reciter> = listOf(
    Reciter("ar.alafasy", Said("مشاري العفاسي", "Mishary Alafasy"), 128),
    Reciter("ar.husary", Said("محمود خليل الحصري", "Mahmoud Al-Husary"), 128),
    Reciter("ar.minshawi", Said("محمد صديق المنشاوي", "Al-Minshawi"), 128),
    Reciter("ar.abdulbasitmurattal", Said("عبد الباسط عبد الصمد", "Abdul Basit"), 192),
    Reciter("ar.abdurrahmaansudais", Said("عبد الرحمن السديس", "Abdurrahman As-Sudais"), 192),
    Reciter("ar.saoodshuraym", Said("سعود الشريم", "Saud Ash-Shuraym"), 64),
    Reciter("ar.mahermuaiqly", Said("ماهر المعيقلي", "Maher Al-Muaiqly"), 128),
    Reciter("ar.ahmedajamy", Said("أحمد العجمي", "Ahmed Al-Ajamy"), 128),
    Reciter("ar.hudhaify", Said("علي الحذيفي", "Ali Al-Hudhaify"), 128),
    Reciter("ar.muhammadayyoub", Said("محمد أيوب", "Muhammad Ayyoub"), 128),
    Reciter("ar.muhammadjibreel", Said("محمد جبريل", "Muhammad Jibreel"), 128),
    Reciter("ar.shaatree", Said("أبو بكر الشاطري", "Abu Bakr Ash-Shatri"), 128),
)

fun reciterById(id: String): Reciter = RECITERS.firstOrNull { it.id == id } ?: RECITERS.first()
