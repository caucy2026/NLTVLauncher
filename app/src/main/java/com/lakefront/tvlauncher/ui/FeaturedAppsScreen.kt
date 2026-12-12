@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.lakefront.tvlauncher.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.lakefront.tvlauncher.R
import com.lakefront.tvlauncher.logic.AppEntry
import com.lakefront.tvlauncher.logic.GtvLayout
import com.lakefront.tvlauncher.ui.components.LakeCard
import com.lakefront.tvlauncher.ui.components.roundBitmapCorners
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private data class FeaturedSpec(val label: String, val art: Int, val packages: Set<String>, val store: Boolean = false) {
    fun resolve(apps: List<AppEntry>): AppEntry? = packages.firstNotNullOfOrNull { pkg -> apps.firstOrNull { it.packageName == pkg } }
}

private val featured = listOf(
    FeaturedSpec("YouTube", R.drawable.gtv_featured_01, setOf("com.google.android.youtube.tv", "com.google.android.youtube")),
    FeaturedSpec("Prime Video", R.drawable.gtv_featured_02, setOf("com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient")),
    FeaturedSpec("Red Bull TV", R.drawable.gtv_featured_03, setOf("com.nousguide.android.rbtv")),
    FeaturedSpec("Max", R.drawable.gtv_featured_04, setOf("com.wbd.stream")),
    FeaturedSpec("Disney+", R.drawable.gtv_featured_05, setOf("com.disney.disneyplus")),
    FeaturedSpec("Facebook", R.drawable.gtv_featured_06, setOf("com.facebook.katana", "com.facebook.lite")),
    FeaturedSpec("Netflix", R.drawable.gtv_featured_07, setOf("com.netflix.ninja", "com.netflix.mediaclient")),
    FeaturedSpec("Spotify", R.drawable.gtv_featured_08, setOf("com.spotify.tv.android", "com.spotify.music")),
    FeaturedSpec("Instagram", R.drawable.gtv_featured_09, setOf("com.instagram.android")),
    FeaturedSpec("", R.drawable.gtv_featured_10, emptySet(), store = true),
    FeaturedSpec("Clip TV", R.drawable.gtv_featured_11, setOf("com.vgbm.clip.tv", "vn.com.vega.clipvn")),
    FeaturedSpec("Skype", R.drawable.gtv_featured_12, setOf("com.skype.raider")),
)

/** Thirteen fixed, density-independent WebPs (~1.8 MB decoded), reused across tab visits. */
internal object FeaturedArtwork {
    @Volatile private var bitmaps: Map<Int, ImageBitmap>? = null
    private val lock = Mutex()

    fun peek(): Map<Int, ImageBitmap>? = bitmaps

    suspend fun prepare(context: Context): Map<Int, ImageBitmap> {
        bitmaps?.let { return it }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                bitmaps ?: run {
                    val density = context.resources.displayMetrics.density
                    val tileRadius = density * 9f
                    val heroRadius = density * 20f
                    (featured.map { it.art } + R.drawable.gtv_store_hero)
                        .mapNotNull { id ->
                            BitmapFactory.decodeResource(context.resources, id)?.let { bitmap ->
                                val radius = if (id == R.drawable.gtv_store_hero) heroRadius else tileRadius
                                id to roundBitmapCorners(bitmap, radius).asImageBitmap()
                            }
                        }
                        .toMap()
                        .also { bitmaps = it }
                }
            }
        }
    }
}

private val homeSuggestionRanks = buildMap {
    featured.forEachIndexed { index, app -> app.packages.forEach { put(it, index) } }
}

internal fun homeSuggestionOrder(packageName: String): Int =
    homeSuggestionRanks[packageName] ?: Int.MAX_VALUE

@Composable
internal fun FeaturedAppsScreen(
    apps: List<AppEntry>,
    requesters: MutableMap<String, FocusRequester>,
    activeTab: FocusRequester,
    signal: FocusSignal?,
    focusEnabled: Boolean = true,
    onFocused: (String) -> Unit,
    onOpenStore: () -> Unit,
    onFindInStore: (String) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onAppMenu: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    var artwork by remember { mutableStateOf(FeaturedArtwork.peek()) }
    LaunchedEffect(context) {
        if (artwork == null) artwork = FeaturedArtwork.prepare(context)
    }
    val grid = remember { List(featured.size) { FocusRequester() } }
    val installed = remember(apps) { featured.map { it.resolve(apps) } }
    val store = registeredFocus(requesters, GtvLayout.STORE)
    DisposableEffect(requesters, grid) {
        grid.forEachIndexed { index, requester -> requesters[GtvLayout.featuredKey(index)] = requester }
        onDispose {
            grid.forEachIndexed { index, requester ->
                val key = GtvLayout.featuredKey(index)
                if (requesters[key] === requester) requesters.remove(key)
            }
        }
    }
    LaunchedEffect(signal?.nonce) {
        val key = signal?.key ?: return@LaunchedEffect
        if (key.startsWith("featured:")) focusWhenPlaced(requesters, key)
    }
    BoxWithConstraints(
        modifier.fillMaxSize().padding(start = GtvInset, end = GtvInset, top = 97.dp, bottom = 20.dp),
    ) {
        val heroHeight = (maxHeight * 0.46f).coerceIn(86.dp, 202.dp)
        val tileHeight = (maxHeight * 0.135f).coerceIn(36.dp, 70.dp)
        val heroShape = RoundedCornerShape(20.dp)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(heroHeight).background(Color(0xFF253851), heroShape)
                .border(1.dp, Color(0xFF516177), heroShape)) {
                artwork?.get(R.drawable.gtv_store_hero)?.let { image ->
                    Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                }
                Column(
                    Modifier.align(Alignment.CenterStart).padding(start = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Text(
                        stringResource(R.string.app_store), fontSize = if (heroHeight < 120.dp) 24.sp else 36.sp,
                        fontWeight = FontWeight.Bold, color = Color(0xFFF2F6FF),
                    )
                    LakeCard(
                        onClick = onOpenStore,
                        modifier = Modifier.testTag(GtvLayout.STORE).focusRequester(store).focusProperties {
                            up = activeTab
                            down = grid.first()
                        }.then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false }),
                        shape = RoundedCornerShape(50),
                        container = Color(0xFFD7E6F7),
                        focusedScale = 1f,
                        clipContent = false,
                        onFocused = { onFocused(GtvLayout.STORE) },
                    ) {
                        Row(Modifier.padding(horizontal = 17.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(stringResource(R.string.gtv_enter_store), color = Color(0xFF1A2B43),
                                fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Icon(LakeIcons.ChevronRight, null, Modifier.size(14.dp), tint = Color(0xFF1A2B43))
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.gtv_featured_apps), fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 7.dp),
            )
            repeat(2) { rowIndex ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(GtvLayout.COLUMNS) { columnIndex ->
                        val i = rowIndex * GtvLayout.COLUMNS + columnIndex
                        val spec = featured[i]
                        val app = installed[i]
                        val label = if (spec.store) stringResource(R.string.app_store) else spec.label
                        fun neighbor(x: Int, y: Int) =
                            GtvLayout.featuredNeighbor(i, GtvLayout.COLUMNS, featured.size, x, y)
                                ?.let { grid[it] }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            LakeCard(
                                onClick = {
                                    when {
                                        spec.store -> onOpenStore()
                                        app != null -> onLaunch(app)
                                        else -> onFindInStore(spec.label)
                                    }
                                },
                                onLongClick = if (app != null) ({ onAppMenu(app) }) else null,
                                modifier = Modifier.testTag(GtvLayout.featuredKey(i)).fillMaxWidth().height(tileHeight).focusRequester(grid[i])
                                    .focusProperties {
                                        left = neighbor(-1, 0) ?: FocusRequester.Cancel
                                        right = neighbor(1, 0) ?: FocusRequester.Cancel
                                        up = neighbor(0, -1) ?: store
                                        down = neighbor(0, 1) ?: FocusRequester.Cancel
                                    }
                                    .then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false }),
                                shape = RoundedCornerShape(14.dp), focusedScale = 1f,
                                container = Color(0xFF222C3A),
                                clipContent = false,
                                onFocused = { onFocused(GtvLayout.featuredKey(i)) },
                            ) {
                                val image = artwork?.get(spec.art)
                                if (image != null) {
                                    Image(image, label, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Text(label, Modifier.padding(top = 3.dp), fontSize = 13.sp, color = Color(0xFFE6EBF2),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (rowIndex == 0) Spacer(Modifier.height(5.dp))
            }
        }
    }
}
