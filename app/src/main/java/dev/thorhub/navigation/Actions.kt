package dev.thorhub.navigation

enum class Action { Left, Right, Up, Down, Open, Options, Swap, Previous, Next, Back }

fun move(index: Int, count: Int, columns: Int, action: Action): Int {
    if (count == 0) return 0
    val step = when(action) {
        Action.Left -> -1
        Action.Right -> 1
        Action.Up -> -columns
        Action.Down -> columns
        else -> 0
    }
    return (index + step).coerceIn(0, count - 1)
}

fun platform(name: String): String? = when(name.substringAfterLast('.', "").lowercase()) {
    "gba","gbc","gb","nes","sfc","smc","nds","3ds","n64","z64","v64" -> name.substringAfterLast('.').uppercase()
    "rvz","gcm","wbfs" -> "GC / Wii"
    "cso" -> "PSP"
    "chd","iso","cue","m3u","pbp" -> "Disc"
    "xci","nsp" -> "Switch"
    "gen","mdx","smd" -> "Genesis"
    else -> null
}
