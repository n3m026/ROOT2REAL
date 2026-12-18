package io.github.luffy016.rtr

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What the learner submitted, per question type. */
sealed interface Response {
    data class Text(val value: String) : Response                   // recall
    data class Blanks(val values: Map<String, String>) : Response   // cloze
    data class Choices(val ids: Set<String>) : Response             // mcq
    data class Bool(val value: Boolean) : Response                  // truefalse
    data class Pairs(val leftToRight: Map<String, String>) : Response // match
    data class Order(val items: List<String>) : Response            // order
}

/** score is 0..1; correct only when everything is right (spec §11.2). */
data class Evaluation(val correct: Boolean, val score: Double, val canonical: String)

/** Exact matching after the RTR §11.3 normalization pipeline. No fuzzy matching (VALIDATION §5.3). */
object Answers {
    data class Rules(
        val collapseWhitespace: Boolean = true,
        val caseSensitive: Boolean = false,
        val ignoreDiacritics: Boolean = false,
        val ignorePunctuation: Boolean = false,
        val ignoreWords: List<String> = emptyList(),
    ) {
        fun with(n: Normalization?) = if (n == null) this else Rules(
            n.collapseWhitespace ?: collapseWhitespace, n.caseSensitive ?: caseSensitive,
            n.ignoreDiacritics ?: ignoreDiacritics, n.ignorePunctuation ?: ignorePunctuation, n.ignoreWords ?: ignoreWords,
        )
    }

    private val WS = Regex("""\s+""")
    private val MARKS = Regex("""\p{Mn}+""")
    private val PUNCT = Regex("""\p{P}+""")

    fun normalize(input: String, r: Rules): String {
        var s = Unicode.nfc(input).trim()
        if (r.collapseWhitespace) s = s.replace(WS, " ")
        if (!r.caseSensitive) s = s.lowercase().uppercase().lowercase() // round trip approximates Unicode case folding (ß→ss)
        if (r.ignoreDiacritics) s = Unicode.nfc(Unicode.nfd(s).replace(MARKS, ""))
        if (r.ignorePunctuation) s = s.replace(PUNCT, "").trim().replace(WS, " ")
        if (r.ignoreWords.isNotEmpty()) {
            val drop = r.ignoreWords.map { normalize(it, r.copy(ignoreWords = emptyList())) }.toSet()
            s = s.split(' ').filter { it !in drop }.joinToString(" ")
        }
        return s
    }

    private val NUMBER = Regex("""^[+-]?[0-9]+([.,][0-9]+)?$""")

    /** VALIDATION §5.2: digits, optional sign, one decimal separator; no thousands separators or units. */
    fun parseNumber(input: String, decimalComma: Boolean): Double? {
        val t = input.trim()
        if (!NUMBER.matches(t) || (',' in t && !decimalComma)) return null
        return t.replace(',', '.').toDoubleOrNull()
    }

    fun evaluate(q: Question, reverse: Boolean, response: Response, base: Rules, decimalComma: Boolean): Evaluation {
        val answer = if (reverse) q.reverse!!.answer else q.answer
        return when (q.type) {
            "recall" -> {
                val text = (response as Response.Text).value
                Evaluation(matchesFree(answer, text, base, decimalComma), 0.0, canonicalFree(answer)).withScore()
            }
            "cloze" -> {
                val blanks = answer["blanks"]!!.jsonObject
                val given = (response as Response.Blanks).values
                val hits = blanks.count { (id, a) -> matchesFree(a.jsonObject, given[id].orEmpty(), base, decimalComma) }
                Evaluation(hits == blanks.size, hits.toDouble() / blanks.size, blanks.entries.joinToString(", ") { "${it.key}: ${canonicalFree(it.value.jsonObject)}" })
            }
            "mcq" -> {
                val correct = answer["correct"]!!.jsonArray.map { it.jsonPrimitive.content }.toSet()
                val texts = answer["options"]!!.jsonArray.associate { it.jsonObject["id"]!!.jsonPrimitive.content to it.jsonObject["text"]!!.jsonPrimitive.content }
                Evaluation((response as Response.Choices).ids == correct, 0.0, correct.joinToString(", ") { texts[it] ?: it }).withScore()
            }
            "truefalse" -> {
                val v = answer["value"]!!.jsonPrimitive.content.toBoolean()
                Evaluation((response as Response.Bool).value == v, 0.0, if (v) "True" else "False").withScore()
            }
            "match" -> {
                val pairs = answer["pairs"]!!.jsonArray.map { it.jsonObject["left"]!!.jsonPrimitive.content to it.jsonObject["right"]!!.jsonPrimitive.content }
                val given = (response as Response.Pairs).leftToRight
                val hits = pairs.count { (l, r) -> given[l] == r }
                Evaluation(hits == pairs.size, hits.toDouble() / pairs.size, pairs.joinToString("; ") { "${it.first} → ${it.second}" })
            }
            "order" -> {
                val items = answer["items"]!!.jsonArray.map { it.jsonPrimitive.content }
                val given = (response as Response.Order).items
                Evaluation(given == items, items.indices.count { given.getOrNull(it) == items[it] }.toDouble() / items.size, items.joinToString(" → "))
            }
            else -> error("Self-graded or unknown type ${q.type} has no automatic evaluation")
        }
    }

    private fun Evaluation.withScore() = copy(score = if (correct) 1.0 else 0.0)

    fun canonicalFree(a: JsonObject) = a["accepted"]!!.jsonArray.first().jsonPrimitive.content

    private fun matchesFree(a: JsonObject, input: String, base: Rules, decimalComma: Boolean): Boolean {
        val accepted = a["accepted"]!!.jsonArray.map { it.jsonPrimitive.content }
        if ((a["match"] as? JsonPrimitive)?.content == "numeric") {
            val tol = (a["tolerance"] as? JsonPrimitive)?.content?.toDouble() ?: 0.0
            val v = parseNumber(input, decimalComma) ?: return false
            return accepted.any { acc -> parseNumber(acc, true)?.let { kotlin.math.abs(v - it) <= tol + 1e-9 } == true }
        }
        val rules = base.with(a["normalization"]?.let { kotlinx.serialization.json.Json.decodeFromJsonElement(Normalization.serializer(), it) })
        val n = normalize(input, rules)
        return n.isNotEmpty() && accepted.any { normalize(it, rules) == n }
    }

    /** Options for a match question's right column: rights + distractors. */
    fun matchRights(q: Question): List<String> =
        q.answer["pairs"]!!.jsonArray.map { it.jsonObject["right"]!!.jsonPrimitive.content } +
            ((q.answer["distractors"] as? JsonArray)?.map { it.jsonPrimitive.content } ?: emptyList())
}
