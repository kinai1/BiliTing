package com.tingbili.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.tingbili.app.player.PartItem
import com.tingbili.app.util.CoverUtil
import com.tingbili.app.util.FormatUtil

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit = {},
    onOpenAuthor: (Long, String, String) -> Unit = { _, _, _ -> },
    viewModel: PlayerViewModel = viewModel(factory = PlayerViewModel.Factory)
) {
    LaunchedEffect(Unit) { viewModel.bind() }
    DisposableEffect(Unit) { onDispose { viewModel.saveProgress() } }
    val s by viewModel.state.collectAsState()
    val record = s.record
    if (record == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("还没有播放内容", color = MaterialTheme.colorScheme.outline)
        }
        return
    }

    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showParts by remember { mutableStateOf(false) }
    var showSubtitles by remember { mutableStateOf(false) }
    val partsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val subtitleSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fav = s.record?.isFavorite == true
    val hasSubtitles = s.subtitleTracks.isNotEmpty()

    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            Modifier.fillMaxSize(),
        ) {
            // ===== 顶部：返回 + 收藏 =====
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = viewModel::toggleFavorite) {
                    Icon(
                        imageVector = if (fav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (fav) "取消收藏" else "收藏",
                        tint = if (fav) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ===== 中央：封面 =====
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 36.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier.size(236.dp)
                ) {
                    val coverUrl = CoverUtil.normalize(record.cover)
                    var coverFailed by remember { mutableStateOf(false) }
                    if (coverUrl.isNotBlank() && !coverFailed) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = record.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onState = { state ->
                                if (state is coil.compose.AsyncImagePainter.State.Error) coverFailed = true
                            }
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.tertiary
                                        )
                                    )
                                )
                        ) {
                            Column(
                                Modifier.fillMaxSize().padding(20.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    record.title.ifBlank { "听书" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White.copy(alpha = 0.95f),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        if (record.totalParts > 0) "第 ${record.currentPart} 集 / ${record.totalParts}"
                                        else "有声书",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ===== 实时 AI 字幕展示卡片 =====
            if (s.subtitleEnabled && (s.subtitleLoading || hasSubtitles)) {
                val activeTrack = s.subtitleTracks.getOrNull(s.selectedSubtitleIndex)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .clickable { showSubtitles = true }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val displayLine = when {
                            s.subtitleLoading -> "正在加载 AI 字幕..."
                            s.currentSubtitleText.isNotBlank() -> s.currentSubtitleText
                            s.subtitleCues.isNotEmpty() -> "（等待对白 · ${activeTrack?.label ?: "AI 字幕"}）"
                            else -> "暂无字幕内容"
                        }
                        Text(
                            text = displayLine,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // ===== 标题/副标题 =====
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    record.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                val totalTxt = if (record.totalParts > 0) "第 ${record.currentPart}/${record.totalParts} 集" else null
                val ownerTxt = record.owner
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (ownerTxt.isNotBlank()) {
                        Text(
                            ownerTxt,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (record.ownerMid > 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (record.ownerMid > 0) Modifier.clickable {
                                onOpenAuthor(record.ownerMid, ownerTxt, record.ownerAvatar)
                            } else Modifier
                        )
                    }
                    if (totalTxt != null) {
                        if (ownerTxt.isNotBlank()) Text(" · ", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            totalTxt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // ===== 缓冲 / 错误状态提示 =====
            if (s.playerError != null || s.isBuffering) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (s.playerError != null) "播放异常（${s.playerError}），点击 ▶ 重新加载" else "正在缓冲音频流...",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (s.playerError != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clickable { if (s.playerError != null) viewModel.toggle() }
                )
            }

            Spacer(Modifier.height(8.dp))

            // ===== 进度条 + 时间码 =====
            Slider(
                value = s.positionMs.coerceIn(0, s.durationMs.coerceAtLeast(1)).toFloat(),
                onValueChange = { viewModel.seekTo(it.toLong()) },
                valueRange = 0f..s.durationMs.coerceAtLeast(1).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(FormatUtil.progress(s.positionMs), style = MaterialTheme.typography.bodySmall)
                Text(FormatUtil.progress(s.durationMs), style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(10.dp))

            // ===== 大播放按钮 + 上/下一集 =====
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = viewModel::prevPart) {
                    Text("⏮", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(24.dp))
                FilledIconButton(onClick = viewModel::toggle, modifier = Modifier.size(72.dp)) {
                    Text(
                        if (s.isPlaying) "⏸" else "▶",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }
                Spacer(Modifier.width(24.dp))
                IconButton(onClick = viewModel::nextPart) {
                    Text("⏭", style = MaterialTheme.typography.titleLarge)
                }
            }

            Spacer(Modifier.height(8.dp))

            // ===== 倍速 / 定时 / 字幕 / 选集 =====
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubAction(icon = "${s.speed}x", label = "倍速") { showSpeed = true }
                SubAction(
                    icon = if (s.sleepRemainSec > 0) "${(s.sleepRemainSec / 60) + 1}min" else "定时",
                    label = if (s.sleepRemainSec > 0) "剩余" else "定时"
                ) { showSleep = true }
                SubAction(
                    icon = when {
                        s.subtitleLoading -> "..."
                        hasSubtitles && s.subtitleEnabled -> "AI"
                        hasSubtitles -> "关"
                        else -> "无"
                    },
                    label = "字幕",
                    highlight = hasSubtitles && s.subtitleEnabled
                ) { showSubtitles = true }
                SubAction(
                    icon = if (s.queue.isNotEmpty()) "${s.queue.size}集" else "单集",
                    label = "选集",
                    highlight = s.queue.isNotEmpty()
                ) { showParts = true }
            }
        }
    }

    // AI 字幕设置与全文时间轴弹窗
    if (showSubtitles) {
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (s.activeSubtitleIndex - 2).coerceAtLeast(0)
        )
        ModalBottomSheet(
            onDismissRequest = { showSubtitles = false },
            sheetState = subtitleSheetState
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "AI 字幕（点击句子可跳转）",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (s.subtitleEnabled) "显示" else "隐藏",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = s.subtitleEnabled,
                            onCheckedChange = { viewModel.toggleSubtitleEnabled() }
                        )
                    }
                }

                if (s.subtitleTracks.isNotEmpty()) {
                    LazyRow(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(s.subtitleTracks) { idx, track ->
                            FilterChip(
                                selected = idx == s.selectedSubtitleIndex,
                                onClick = { viewModel.selectSubtitleTrack(idx) },
                                label = { Text(track.label) }
                            )
                        }
                    }
                }

                HorizontalDivider(Modifier.padding(top = 6.dp))

                when {
                    s.subtitleLoading -> {
                        Text(
                            "正在获取 AI 字幕...",
                            modifier = Modifier.fillMaxWidth().padding(40.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    s.subtitleTracks.isEmpty() -> {
                        Text(
                            "当前视频暂无可用 AI 字幕\n（B 站需在设置页登录账号后才能获取 AI 字幕）",
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    s.subtitleCues.isEmpty() -> {
                        Text(
                            "该字幕轨道为空",
                            modifier = Modifier.fillMaxWidth().padding(40.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().height(360.dp)
                        ) {
                            itemsIndexed(s.subtitleCues) { idx, cue ->
                                val active = idx == s.activeSubtitleIndex
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.seekTo(cue.fromMs)
                                            showSubtitles = false
                                        }
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        FormatUtil.progress(cue.fromMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(52.dp).padding(top = 2.dp)
                                    )
                                    Text(
                                        cue.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 倍速弹窗
    if (showSpeed) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("播放倍速") },
            text = {
                Column {
                    speeds.forEach { v ->
                        val selected = v == s.speed
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setSpeed(v); showSpeed = false }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${v}x",
                                style = if (selected) MaterialTheme.typography.titleMedium
                                        else MaterialTheme.typography.bodyLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    "当前",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("关闭") } }
        )
    }

    // 定时弹窗
    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false },
            title = { Text("定时关闭") },
            text = {
                Column {
                    listOf(30, 60, 90, 120).forEach { min ->
                        TextButton(
                            onClick = { viewModel.startSleep(min); showSleep = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$min 分钟", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { viewModel.startSleepEndOfTrack(); showSleep = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "听完本集停止",
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (s.sleepRemainSec > 0 || s.sleepEndOfTrack) {
                        TextButton(
                            onClick = { viewModel.stopSleep(); showSleep = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "取消定时",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSleep = false }) { Text("关闭") } }
        )
    }

    // 选集弹窗
    if (showParts) {
        val parts: List<PartItem> = s.queue
        ModalBottomSheet(
            onDismissRequest = { showParts = false },
            sheetState = partsSheetState
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "选集 · 共 ${parts.size} 集",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                HorizontalDivider()
                if (parts.isEmpty()) {
                    Text(
                        "该内容为单集，无需选集",
                        modifier = Modifier.fillMaxWidth().padding(40.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                        itemsIndexed(parts, key = { _, p -> "${p.bvid}:${p.cid}" }) { index, part ->
                            val selected = index == s.queueIndex
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.jumpToPart(index)
                                        showParts = false
                                    }
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (part.part.isBlank()) "第 ${index + 1} 集" else part.part,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (part.duration > 0) {
                                        Text(
                                            FormatUtil.progress(part.duration * 1000L),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (selected) {
                                    Text(
                                        "播放中",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubAction(icon: String, label: String, highlight: Boolean = false, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick).padding(8.dp)
    ) {
        Text(
            icon,
            style = MaterialTheme.typography.titleMedium,
            color = if (highlight) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
