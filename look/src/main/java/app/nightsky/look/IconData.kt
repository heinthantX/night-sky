package app.nightsky.look

/** Reads icons.txt, the one copy of the dot art that tools/icons.mjs also reads. */
internal object IconData {
    const val SIDE = 13
    val characters: Map<String, List<String>>
    val glyphs: Map<Char, String>
    private val byPackage = HashMap<String, String>()
    private val letterByPackage = HashMap<String, Char>()

    init {
        val art = LinkedHashMap<String, List<String>>()
        val fonts = HashMap<Char, String>()
        // The second file exists only in a build with look/local, and adds the owner's own apps.
        for (path in listOf("/app/nightsky/look/icons.txt", "/assets/icons_local.txt")) {
            val lines = IconData::class.java.getResourceAsStream(path)?.bufferedReader()?.use { it.readLines() } ?: continue
            var i = 0
            while (i < lines.size) {
                val line = lines[i++]
                val words = line.drop(1).split(' ').filter { it.isNotEmpty() }
                when (line.firstOrNull()) {
                    '=' -> {
                        // Art follows only where a character is first defined; later lines just add packages.
                        if (lines.getOrNull(i)?.let(::isArt) == true) {
                            art[words[0]] = lines.subList(i, i + SIDE).toList()
                            i += SIDE
                        }
                        words.drop(1).forEach { byPackage[it] = words[0] }
                    }
                    '*' -> fonts[words[0][0]] = words[1]
                    '+' -> words.drop(1).forEach { letterByPackage[it] = words[0][0] }
                }
            }
        }
        characters = art
        glyphs = fonts
    }

    private fun isArt(line: String) = line.length == SIDE && line.all { it in ".13oc" }

    /** Which character an app gets: its own, else the letter it starts with, else a plain face. */
    fun nameFor(pkg: String, label: String): String {
        byPackage[pkg]?.let { return it }
        val letter = letterByPackage[pkg]
            ?: firstLetter(label) ?: firstLetter(pkg.substringAfterLast('.'))
        return if (letter == null) "face" else "letter_" + letter.lowercaseChar()
    }

    private fun firstLetter(s: String) = s.map { it.uppercaseChar() }.firstOrNull { it in 'A'..'Z' || it in '0'..'9' }

    /** The 13x13 rows for [name]; a letter is cut out of a round disc. */
    fun rows(name: String): List<String> {
        if (!name.startsWith("letter_")) return characters.getValue(name)
        val bits = glyphs.getValue(name.last().uppercaseChar())
        return characters.getValue("disc").mapIndexed { y, row ->
            String(CharArray(SIDE) { x ->
                val cut = x in 4..8 && y in 3..9 && bits[(y - 3) * 5 + (x - 4)] == '1'
                if (cut) '.' else row[x]
            })
        }
    }
}
