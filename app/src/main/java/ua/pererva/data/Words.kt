package ua.pererva.data

/** Ukrainian plural: 1 урок, 2 уроки, 5 уроків. */
fun plural(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> one
        m10 in 2..4 && m100 !in 12..14 -> few
        else -> many
    }
}

fun lessonsCount(n: Int) = "$n " + plural(n, "урок", "уроки", "уроків")
fun tasksCount(n: Int) = "$n " + plural(n, "завдання", "завдання", "завдань")
fun daysCount(n: Int) = "$n " + plural(n, "день", "дні", "днів")

/** «45 хв», «1 год 20 хв», «2 год». */
fun hoursMinutes(minutes: Long): String {
    val h = minutes / 60
    val m = minutes % 60
    return listOfNotNull("$h год".takeIf { h > 0 }, "$m хв".takeIf { m > 0 || h == 0L }).joinToString(" ")
}

/**
 * Subject names short enough for a cell of the week grid: «Українська мова» → «Укр. мова».
 * Long words are cut after a consonant, the way people shorten them by hand.
 */
object ShortSubject {
    private val known = mapOf(
        "українська мова" to "Укр. мова",
        "українська література" to "Укр. літ.",
        "зарубіжна література" to "Зар. літ.",
        "англійська мова" to "Англ. мова",
        "німецька мова" to "Нім. мова",
        "французька мова" to "Фр. мова",
        "польська мова" to "Пол. мова",
        "історія україни" to "Історія України",
        "всесвітня історія" to "Всесв. історія",
        "фізична культура" to "Фіз-ра",
        "громадянська освіта" to "Гром. освіта",
        "захист україни" to "Захист України",
    )
    private const val VOWELS = "аеєиіїоуюя"

    fun of(name: String): String {
        val clean = name.trim()
        known[clean.lowercase()]?.let { return it }
        // «Мистецтво: образотворче мистецтво» → the part before the colon says enough.
        val head = clean.substringBefore(':').trim().ifEmpty { clean }
        return head.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { cut(it) }
    }

    private fun cut(word: String): String {
        if (word.length <= 7) return word
        var end = 6
        while (end > 3 && word[end - 1].lowercaseChar().let { it in VOWELS || !it.isLetter() || it == 'ь' }) end--
        return word.take(end) + "."
    }
}
