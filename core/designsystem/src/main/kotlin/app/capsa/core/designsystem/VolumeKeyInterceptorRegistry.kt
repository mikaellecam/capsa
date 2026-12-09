package app.capsa.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lightweight hardware volume-key interceptor provided by the host Activity so active readers
 * can optionally turn pages with Volume Up / Volume Down without coupling `:feature:*` to `:app`.
 */
class VolumeKeyInterceptorRegistry {
    @Volatile
    private var handler: ((isVolumeUp: Boolean) -> Boolean)? = null

    fun setHandler(nextHandler: ((isVolumeUp: Boolean) -> Boolean)?) {
        handler = nextHandler
    }

    fun dispatch(isVolumeUp: Boolean): Boolean = handler?.invoke(isVolumeUp) == true
}

val LocalVolumeKeyInterceptor = staticCompositionLocalOf { VolumeKeyInterceptorRegistry() }
