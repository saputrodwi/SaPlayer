package com.saplayer.app.domain

import java.text.Normalizer
import java.util.Locale

/** One entry in the A-Z index rail: the letter shown and the list position it jumps to. */
data class AlphabetSection(
    val letter: String,
    val itemIndex: Int,
)

/**
 * Builds the fast-scroll alphabet index for library lists. Letters are ordered A-Z with `#`
 * for names that start with a number, symbol, or non-Latin character. Accented Latin letters
 * fold to their base letter so `É` indexes under `E`.
 */
object AlphabetIndexRules {

    const val OTHER = "#"

    private val ORDER: List<String> = buildList {
        for (letter in 'A'..'Z') add(letter.toString())
        add(OTHER)
    }

    fun letterFor(label: String?): String {
        val first = label?.trim()?.firstOrNull() ?: return OTHER
        val decomposed = Normalizer.normalize(first.toString(), Normalizer.Form.NFD)
        val base = decomposed.firstOrNull { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            ?: first
        val upper = base.toString().uppercase(Locale.ROOT).firstOrNull() ?: return OTHER
        return if (upper in 'A'..'Z') upper.toString() else OTHER
    }

    fun build(labels: List<String?>): List<AlphabetSection> {
        val firstIndex = LinkedHashMap<String, Int>()
        labels.forEachIndexed { index, label ->
            val letter = letterFor(label)
            if (letter !in firstIndex) firstIndex[letter] = index
        }
        return ORDER.mapNotNull { letter ->
            firstIndex[letter]?.let { AlphabetSection(letter = letter, itemIndex = it) }
        }
    }
}
