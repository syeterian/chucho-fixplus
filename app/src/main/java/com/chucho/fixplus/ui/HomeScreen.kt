package com.chucho.fixplus.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

@Composable
fun HomeScreen(
    busy: Boolean,
    recent: List<Pair<Uri, Bitmap>>,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onAuto: () -> Unit,
    onRecent: (Uri) -> Unit,
) {
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    Box(Modifier.fillMaxSize().background(Palette.Ink)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                LogoMark(30)
                Spacer(Modifier.width(10.dp))
                Wordmark(17.sp)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(greeting, color = Palette.Muted, fontSize = 14.sp)
                Text(
                    "What are we\nperfecting today?", color = Palette.Pearl, fontSize = 30.sp, lineHeight = 35.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-0.9).sp,
                )
            }

            // primary action
            Column(
                Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(28.dp)).background(Palette.Velvet)
                    .border(1.dp, Palette.Hairline, RoundedCornerShape(28.dp))
                    .clickable(enabled = !busy, onClick = onGallery).padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Palette.Blush), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.PhotoLibrary, null, tint = Palette.BlushInk, modifier = Modifier.size(24.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Open a photo", color = Palette.Pearl, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
                    Text("From your gallery", color = Palette.Muted, fontSize = 14.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallAction(Icons.Outlined.PhotoCamera, "Camera", !busy, onCamera, Modifier.weight(1f))
                SmallAction(Icons.Outlined.AutoAwesome, "Auto fix", !busy, onAuto, Modifier.weight(1f))
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Recent edits", color = Palette.Pearl, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                if (recent.isEmpty()) {
                    Text("Photos you save will show up here, ready to edit again.", color = Palette.Muted, fontSize = 14.sp)
                } else {
                    for (row in recent.chunked(3)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((uri, thumb) in row) {
                                Image(
                                    thumb.asImageBitmap(), contentDescription = "Recent edit",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).aspectRatio(0.78f).clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !busy) { onRecent(uri) },
                                )
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, null, tint = Palette.Muted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text("Private — photos never leave this phone", color = Palette.Muted, fontSize = 12.sp)
            }
        }
        if (busy) CircularProgressIndicator(color = Palette.Blush, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.height(64.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Velvet)
            .border(1.dp, Palette.Hairline, RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Palette.Pearl, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = Palette.Pearl, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
