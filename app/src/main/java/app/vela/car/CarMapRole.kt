package app.vela.car

/** Which screen a [CarMapRenderer] draws for, and what that screen's map shows. */
enum class CarMapRole(
    /** Names the map in the log, its display and its process-wide holds. */
    internal val id: String,
    /** The speed badge and the limit sign. */
    internal val speed: Boolean,
    /** The road ahead bar and the lights, stop signs and cameras. */
    internal val roadAhead: Boolean,
    /** A label at the coming turn, for a screen with no turn card. */
    internal val turnLabel: Boolean,
    /** The frame cap while the phone is hot ([app.vela.ui.map.HeatCap]). */
    internal val hotFps: Int,
) {
    MAIN("car", speed = true, roadAhead = true, turnLabel = false, hotFps = 30),
    CLUSTER("cluster", speed = false, roadAhead = false, turnLabel = true, hotFps = 15),
}
