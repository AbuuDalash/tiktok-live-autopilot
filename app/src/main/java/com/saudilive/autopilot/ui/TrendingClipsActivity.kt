package com.saudilive.autopilot.ui

import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.saudilive.autopilot.audio.ArabicTtsManager
import com.saudilive.autopilot.audio.EdgeTtsClient
import com.saudilive.autopilot.data.AppPreferences
import com.saudilive.autopilot.media.TrendingClip
import com.saudilive.autopilot.media.TrendingClipRepository
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TrendingClipsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TITLE = "extra_title"
    }

    private var isForeground by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val bannerTitle = intent.getStringExtra(EXTRA_TITLE) ?: "أقوى مقاطع الترند العالمي مترجمة للعربي"
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TrendingClipsStageScreen(bannerTitle = bannerTitle, isForeground = isForeground)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        isForeground = true
    }

    override fun onStop() {
        isForeground = false
        super.onStop()
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TrendingClipsStageScreen(bannerTitle: String, isForeground: Boolean) {
    val context = LocalContext.current
    val prefs = remember { AppPreferences(context) }
    val repository = remember { TrendingClipRepository() }
    val fallbackTts = remember {
        ArabicTtsManager(context).apply {
            configure(prefs.ttsSpeechRate, prefs.ttsVoiceName)
        }
    }
    val edgeTts = remember { EdgeTtsClient(context, fallbackTts) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
            volume = 0.65f
        }
    }

    var currentClip by remember { mutableStateOf<TrendingClip?>(null) }
    var clipNumber by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var activeSubtitle by remember { mutableStateOf("") }
    var advanceSignal by remember { mutableIntStateOf(0) }
    var triedFallbackUrl by remember { mutableStateOf(false) }

    val giftBanners = remember {
        listOf(
            "كبّس الشاشة + اكتب تقييمك من ١٠ | الداعمين بالهدايا نثبّت أسماءهم",
            "هدف البث: ١٠٠ وردة عشان نكمل أقوى مقاطع الترند العالمي بدون توقف",
            "لا تنسى المتابعة واللايك — المقطع الجاي أقوى من هذا بكثير!",
            "شارك البث مع أصحابك واكتب بالتعليقات أي نوع مقاطع تبي بعد هذا"
        )
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    advanceSignal += 1
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val clip = currentClip
                if (!triedFallbackUrl && clip?.fallbackMp4Url != null && clip.fallbackMp4Url != clip.videoUrl) {
                    triedFallbackUrl = true
                    exoPlayer.setMediaItem(MediaItem.fromUri(clip.fallbackMp4Url))
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                } else {
                    advanceSignal += 1
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            edgeTts.shutdown()
            fallbackTts.shutdown()
        }
    }

    LaunchedEffect(isForeground) {
        if (isForeground) {
            if (currentClip != null) {
                exoPlayer.playWhenReady = true
            }
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            edgeTts.stop()
        }
    }

    val prefetchScope = rememberCoroutineScope()
    var prefetchedDeferred by remember { mutableStateOf<Deferred<TrendingClip?>?>(null) }

    LaunchedEffect(advanceSignal, isForeground) {
        if (!isForeground) return@LaunchedEffect
        val alreadyLoadedForSignal = currentClip != null && clipNumber > advanceSignal
        if (alreadyLoadedForSignal) return@LaunchedEffect

        val next = prefetchedDeferred?.await() ?: repository.nextTranslatedClip()
        if (!isForeground) return@LaunchedEffect
        prefetchedDeferred = prefetchScope.async(Dispatchers.IO) {
            runCatching { repository.nextTranslatedClip() }.getOrNull()
        }
        triedFallbackUrl = false
        currentClip = next
        clipNumber += 1
        progress = 0f
        activeSubtitle = next.subtitles.firstOrNull()?.textAr ?: next.titleAr

        exoPlayer.setMediaItem(MediaItem.fromUri(next.videoUrl))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        launch {
            edgeTts.speak(
                text = next.narrationAr,
                speechRate = prefs.ttsSpeechRate,
                onPlaybackStart = {
                    launch(Dispatchers.Main) { exoPlayer.volume = 0.18f }
                },
                onPlaybackEnd = {
                    launch(Dispatchers.Main) { exoPlayer.volume = 0.65f }
                }
            )
        }
    }

    LaunchedEffect(currentClip, isForeground) {
        if (!isForeground) return@LaunchedEffect
        val clip = currentClip ?: return@LaunchedEffect
        val maxWatchMs = (clip.durationSec.coerceIn(10, 125) + 8) * 1000L
        val startedAt = System.currentTimeMillis()
        while (isForeground && currentClip?.id == clip.id) {
            val dur = exoPlayer.duration
            val pos = exoPlayer.currentPosition
            val frac = if (dur > 0L) {
                (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            } else {
                val elapsed = (System.currentTimeMillis() - startedAt).toFloat()
                (elapsed / (clip.durationSec.coerceAtLeast(10) * 1000f)).coerceIn(0f, 1f)
            }
            progress = frac

            val cue = clip.subtitles.firstOrNull { frac >= it.startFraction && frac <= it.endFraction }
                ?: clip.subtitles.lastOrNull()
            if (cue != null) {
                activeSubtitle = cue.textAr
            }

            if (System.currentTimeMillis() - startedAt > maxWatchMs) {
                advanceSignal += 1
                break
            }
            delay(250L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xDD000000), Color(0x66000000), Color.Transparent)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xAA000000), Color(0xEE000000))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFFD32F2F),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "ترند عالمي مترجم HD",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                Surface(
                    color = Color(0x99000000),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Color(0xFFFFD54F))
                ) {
                    Text(
                        text = "مقطع #$clipNumber",
                        color = Color(0xFFFFD54F),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xAA101820))
            ) {
                Text(
                    text = currentClip?.titleAr?.ifBlank { bannerTitle } ?: bannerTitle,
                    color = Color(0xFFFFD54F),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        if (currentClip == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = Color(0xFFFFD54F))
                Text(
                    text = "جاري جلب وترجمة أحدث مقطع ترند عالمي...",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeSubtitle.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC000000))
                ) {
                    Text(
                        text = activeSubtitle,
                        color = Color.White,
                        fontSize = 21.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = Color(0xFFFFD54F),
                trackColor = Color(0x44FFFFFF)
            )

            Surface(
                color = Color(0xBB1B5E20),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = giftBanners[clipNumber % giftBanners.size],
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
