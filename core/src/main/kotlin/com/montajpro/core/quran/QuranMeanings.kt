package com.montajpro.core.quran

/**
 * A book of the meanings of the ayat, in one language, that can be written small under each ayah.
 * These are explanations and translations of the meaning, never the Quran itself.
 */
data class MeaningBook(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    /** Whether the language is written from right to left. */
    val rtl: Boolean,
)

val MEANING_BOOKS: List<MeaningBook> = listOf(
    MeaningBook("ar.muyassar", "التفسير الميسر", "Al-Muyassar (Arabic)", rtl = true),
    MeaningBook("ar.jalalayn", "تفسير الجلالين", "Al-Jalalayn (Arabic)", rtl = true),
    MeaningBook("en.sahih", "الإنجليزية: صحيح إنترناشيونال", "English: Saheeh International", rtl = false),
    MeaningBook("fr.hamidullah", "الفرنسية: حميد الله", "French: Hamidullah", rtl = false),
    MeaningBook("ur.jalandhry", "الأردية: جالندهري", "Urdu: Jalandhry", rtl = true),
    MeaningBook("id.indonesian", "الإندونيسية: وزارة الشؤون الدينية", "Indonesian: Ministry of Religious Affairs", rtl = false),
    MeaningBook("tr.diyanet", "التركية: ديانت", "Turkish: Diyanet", rtl = false),
)

fun meaningBook(id: String?): MeaningBook? = MEANING_BOOKS.firstOrNull { it.id == id }

/** The ayat of [from]..[to] that [all] holds a meaning for, keeping only non-blank ones. */
fun meaningsOf(all: Map<Int, String>, from: Int, to: Int): Map<Int, String> =
    all.filterKeys { it in from..to }.filterValues { it.isNotBlank() }.mapValues { it.value.trim() }
