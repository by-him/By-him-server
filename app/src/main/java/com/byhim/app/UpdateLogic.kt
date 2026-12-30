package com.byhim.app

/** Version rules with no Android in them, so they can be unit tested. */
object UpdateLogic {
    fun isForced(current: Int, minVersionCode: Int) = current < minVersionCode

    private val NAME = Regex("[0-9A-Za-z][0-9A-Za-z._-]{0,31}")
    private val SHA = Regex("[0-9a-fA-F]{64}")

    /** A JSON number that is a whole Int; strings, fractions and overflow are rejected. */
    fun wholeNumber(value: Any?): Int? = when (value) {
        is Int -> value
        is Long -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
        else -> null
    }

    /** True only for metadata that is safe to act on. versionName ends up in a file name. */
    fun isValid(versionCode: Int?, versionName: String, apkUrl: String, sha256: String, minVersionCode: Int?): Boolean {
        if (versionCode == null || minVersionCode == null) return false
        if (versionCode < 1 || minVersionCode !in 0..versionCode) return false
        if (!NAME.matches(versionName) || !SHA.matches(sha256)) return false
        val uri = runCatching { java.net.URI(apkUrl) }.getOrNull() ?: return false
        return uri.scheme == "https" && !uri.host.isNullOrEmpty() && uri.userInfo == null
    }
}

/** "تاج" or "تاج#ff9500" from the release notes: the label to show and the custom colour, if any. */
fun parseTag(raw: String): Pair<String, String?> {
    val color = Regex("#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\\s*$").find(raw)
    val name = raw.substring(0, color?.range?.first ?: raw.length).trim()
        .replace("اند", "إند").replace("اصلاح", "إصلاح")
    // Android does not read the short #fff form, so write it out in full.
    val hex = color?.groupValues?.get(1)?.let { if (it.length == 3) it.map { d -> "$d$d" }.joinToString("") else it }
    return name.ifEmpty { "جديد" } to hex?.let { "#$it" }
}

/** One card in a row, and the share of the row's width it takes. */
data class Cell(val index: Int, val grow: Float)

/** Flex-wrap for the update cards, given each one's title and text: every row holds one card or two. */
fun flexRows(cards: List<Pair<String, String>>): List<List<Cell>> {
    // 0 = short, 1 = medium, 2 = needs the whole row.
    fun size(i: Int): Int {
        val (title, text) = cards[i]
        return if (title.length <= 18 && text.length <= 40) 0 else if (title.length <= 24 && text.length <= 60) 1 else 2
    }
    fun cell(i: Int) = Cell(i, if (size(i) == 1) 1.35f else 1f)
    val left = cards.indices.toMutableList()
    val rows = ArrayList<List<Cell>>()
    while (left.isNotEmpty()) {
        val first = left.removeAt(0)
        // Look a few cards ahead for a partner, so a short one is not left alone. Two medium ones don't fit.
        val mate = left.take(3).firstOrNull { size(first) + size(it) <= 1 }
        if (mate == null) rows.add(listOf(Cell(first, 1f)))
        else {
            left.remove(mate)
            rows.add(listOf(cell(first), cell(mate)))
        }
    }
    return rows
}
