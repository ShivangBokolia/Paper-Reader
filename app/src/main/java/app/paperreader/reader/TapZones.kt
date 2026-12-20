package app.paperreader.reader

enum class TapAction {
    PREVIOUS,
    NEXT,
    TOGGLE_MENU,
}

fun tapAction(x: Float, y: Float, width: Float, height: Float): TapAction {
    return when {
        y < 0.15f * height -> TapAction.TOGGLE_MENU
        x < width / 3 -> TapAction.PREVIOUS
        else -> TapAction.NEXT
    }
}
