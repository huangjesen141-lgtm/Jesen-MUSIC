package com.mineradio.android.data

/**
 * Picks the best NetEase search hit for an AI recommendation.
 * Prefer exact title + artist over blindly taking the first cloudsearch result.
 */
object SongMatch {
    fun best(candidates: List<Song>, name: String, artist: String): Song? {
        if (candidates.isEmpty()) return null
        val targetName = normalize(name)
        val targetArtist = normalize(artist)
        if (targetName.isBlank()) return candidates.firstOrNull()
        return candidates.maxByOrNull { score(it, targetName, targetArtist) }
            ?.takeIf { score(it, targetName, targetArtist) > 0 }
            ?: candidates.firstOrNull()
    }

    internal fun score(song: Song, targetName: String, targetArtist: String): Int {
        val songName = normalize(song.name)
        val songArtist = normalize(song.artist)
        if (songName.isBlank()) return 0
        var score = 0
        when {
            songName == targetName -> score += 100
            songName.contains(targetName) || targetName.contains(songName) -> score += 45
            tokens(songName).intersect(tokens(targetName)).isNotEmpty() -> score += 20
            else -> return 0
        }
        if (targetArtist.isNotBlank()) {
            val artistParts = songArtist.split('/', ',', '、', ';')
                .map(::normalize)
                .filter { it.isNotBlank() }
            when {
                artistParts.any { it == targetArtist } -> score += 80
                songArtist.contains(targetArtist) || targetArtist.contains(songArtist) -> score += 35
                artistParts.any { part ->
                    targetArtist.contains(part) || part.contains(targetArtist)
                } -> score += 25
            }
        }
        return score
    }

    private fun normalize(value: String): String =
        value.trim().lowercase()
            .replace(Regex("""\s+"""), " ")
            .replace('（', '(')
            .replace('）', ')')

    private fun tokens(value: String): Set<String> =
        value.split(Regex("""[\s\-_/|,，、]+"""))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
}
