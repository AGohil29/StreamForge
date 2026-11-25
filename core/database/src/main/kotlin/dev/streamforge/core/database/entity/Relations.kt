package dev.streamforge.core.database.entity

import androidx.room.Embedded

data class RailItemWithTitle(
    val railId: String,
    val position: Int,
    @Embedded(prefix = "t_") val title: TitleEntity,
)

data class ProgressWithTitle(
    @Embedded val progress: PlaybackProgressEntity,
    @Embedded(prefix = "t_") val title: TitleEntity,
)
