package com.example.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder

/**
 * Shared Coil ImageLoader configured with native animated GIF decoding
 * (ImageDecoderDecoder on API 28+, GifDecoder on API 26-27) so animated `.gif`
 * messages and custom uploads play smoothly with zero manual frame loops.
 */
object MorganGifImageLoader {
    @Volatile
    private var cachedLoader: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        cachedLoader?.let { return it }
        return synchronized(this) {
            cachedLoader?.let { return@synchronized it }
            val appCtx = context.applicationContext
            ImageLoader.Builder(appCtx)
                .components {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        add(ImageDecoderDecoder.Factory())
                    } else {
                        add(GifDecoder.Factory())
                    }
                }
                .crossfade(true)
                .build()
                .also { cachedLoader = it }
        }
    }
}

@Composable
fun rememberMorganGifImageLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context) { MorganGifImageLoader.get(context) }
}
