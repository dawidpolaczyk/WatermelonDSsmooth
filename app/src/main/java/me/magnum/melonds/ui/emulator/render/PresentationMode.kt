package me.magnum.melonds.ui.emulator.render

/**
 * Presentation options read by the renderers (WatermelonDS Smooth).
 */
object PresentationMode {
    /** DraStic-style presentation: every frame is pushed to a FIFO swapchain as soon as it is ready. */
    @Volatile
    var drastic: Boolean = false
}
