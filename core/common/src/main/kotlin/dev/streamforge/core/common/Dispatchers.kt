package dev.streamforge.core.common

import javax.inject.Qualifier

enum class SfDispatcher { IO, DEFAULT }

@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val value: SfDispatcher)

/** Process-lifetime scope for work that must outlive a screen (sync, persistence). */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
