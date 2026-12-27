package com.kriagames.gridrun.engine

data class ChangelogItem(
    val tag: String, // "feature", "fix", "release"
    val text: String
)

data class ChangelogVersion(
    val version: String,
    val items: List<ChangelogItem>
)

object ChangelogData {
    val VERSIONS: List<ChangelogVersion> = listOf(
        ChangelogVersion(
            version = "Version 1.2.0",
            items = listOf(
                ChangelogItem("feature", "Fully rewritten in native Kotlin for ultra-fast performance."),
                ChangelogItem("feature", "Zero WebView overhead with hardware-accelerated Canvas."),
                ChangelogItem("feature", "Native procedural AudioTrack sound & Lo-Fi music engine."),
                ChangelogItem("feature", "Persistent block colors saved across sessions."),
                ChangelogItem("fix", "Lower memory usage, instant startup, and smoother 60/120Hz touch drag.")
            )
        ),
        ChangelogVersion(
            version = "Version 1.1.0",
            items = listOf(
                ChangelogItem("feature", "New 2x3 and 3x2 rectangular blocks added."),
                ChangelogItem("feature", "Line-clear anticipation glow preview."),
                ChangelogItem("feature", "Round-based combo streak progression."),
                ChangelogItem("feature", "Misty smoke puff tray regeneration effect."),
                ChangelogItem("feature", "Modern Dark Arcade theme & settings selector."),
                ChangelogItem("fix", "Gameplay HUD layout & spacing polished."),
                ChangelogItem("fix", "Touch selection and blue highlights prevented.")
            )
        ),
        ChangelogVersion(
            version = "Version 1.0.0",
            items = listOf(
                ChangelogItem("release", "Grid Run released (13.11.2026).")
            )
        )
    )
}
