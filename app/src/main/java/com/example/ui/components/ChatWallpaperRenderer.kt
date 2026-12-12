package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.ui.theme.CarnivalFeedBackdrop

/**
 * Full-bleed Midnight Carnival chat wallpaper backed by the exact bundled
 * drawable artwork (`bg_midnight_carnival_wallpaper.webp`) rendered with
 * hardware-accelerated `ContentScale.Crop`.
 */
@Composable
fun MidnightCarnivalWallpaper(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CarnivalFeedBackdrop)
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_midnight_carnival_wallpaper),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
