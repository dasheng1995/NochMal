package com.deutsch.vocab.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.deutsch.vocab.data.StudyDayPoint
import com.deutsch.vocab.data.StudyTimeStore
import java.time.LocalDate

enum class StudyMetric { Words, Duration }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyStatsScreen(
    onOpenCalendar: () -> Unit,
    embedded: Boolean = true,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val store = remember { StudyTimeStore(context) }
    var metric by remember { mutableStateOf(StudyMetric.Words) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val week = remember(refreshTick) {
        store.rangeDaily(today.minusDays(6), today)
    }
    val todayMs = remember(refreshTick) { store.todayTotalMs(today) }
    val todayWords = remember(refreshTick) { store.todayWordCount(today) }
    val lifeMs = remember(refreshTick) { store.lifetimeMs() }
    val lifeWords = remember(refreshTick) { store.lifetimeWordCount() }
    val streak = remember(refreshTick) { store.streakDays(today) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!embedded && onBack != null) {
        BackHandler(onBack = onBack)
    }

    val weekTotalWords = week.sumOf { it.wordCount }
    val weekTotalMs = week.sumOf { it.totalMs }
    val headline = when (metric) {
        StudyMetric.Words -> StudyTimeStore.formatWords(weekTotalWords)
        StudyMetric.Duration -> StudyTimeStore.formatDuration(weekTotalMs)
    }
    val hasAny = week.any {
        when (metric) {
            StudyMetric.Words -> it.wordCount > 0
            StudyMetric.Duration -> it.totalMs > 0L
        }
    }

    AppAtmosphere {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                if (!embedded && onBack != null) {
                    TopAppBar(
                        title = { Text("统计", color = AppColors.Ink) },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "返回",
                                    tint = AppColors.Ink
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                    )
                }
            }
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .padding(horizontal = 20.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(Modifier.height(if (embedded) 12.dp else 4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "统计",
                        fontFamily = AppType.Brand,
                        fontWeight = FontWeight.Bold,
                        fontSize = 30.sp,
                        color = AppColors.Ink,
                        letterSpacing = (-0.4).sp
                    )
                    Box(
                        Modifier
                            .size(44.dp)
                            .softCard(radius = 22.dp, elevation = 4.dp)
                            .clickable(onClick = onOpenCalendar),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = "学习日历",
                            tint = AppColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricChip(
                        modifier = Modifier.weight(1f),
                        label = "今日",
                        value = if (metric == StudyMetric.Words) {
                            "$todayWords"
                        } else {
                            StudyTimeStore.formatDurationShort(todayMs).ifBlank { "0" }
                        },
                        tint = AppColors.Teal
                    )
                    MetricChip(
                        modifier = Modifier.weight(1f),
                        label = "连续",
                        value = "${streak} 天",
                        tint = AppColors.Accent
                    )
                    MetricChip(
                        modifier = Modifier.weight(1f),
                        label = "累计",
                        value = if (metric == StudyMetric.Words) {
                            "$lifeWords"
                        } else {
                            StudyTimeStore.formatDurationShort(lifeMs).ifBlank { "0" }
                        },
                        tint = AppColors.Ink
                    )
                }

                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .softCard()
                        .padding(18.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "过去 7 天",
                            color = AppColors.InkMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        MetricToggle(metric = metric, onChange = { metric = it })
                    }

                    Spacer(Modifier.height(14.dp))
                    AnimatedContent(
                        targetState = metric to headline,
                        transitionSpec = { fadeIn(FastTween) togetherWith fadeOut(FastTween) },
                        label = "metricHead"
                    ) { (_, head) ->
                        Text(
                            head,
                            fontFamily = AppType.Brand,
                            fontWeight = FontWeight.Bold,
                            fontSize = 36.sp,
                            color = AppColors.Ink,
                            letterSpacing = (-1).sp
                        )
                    }
                    Text(
                        if (hasAny) "本周已学" else "刷几道题后会出现节奏曲线",
                        color = AppColors.InkMuted,
                        fontSize = 13.sp
                    )

                    Spacer(Modifier.height(18.dp))
                    SevenDayBarChart(
                        points = week,
                        metric = metric,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryMiniCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Schedule,
                        title = if (metric == StudyMetric.Words) "今日单词" else "今日时长",
                        value = if (metric == StudyMetric.Words) {
                            StudyTimeStore.formatWords(todayWords)
                        } else {
                            StudyTimeStore.formatDuration(todayMs)
                        }
                    )
                    SummaryMiniCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.CheckCircle,
                        title = if (metric == StudyMetric.Words) "累计单词" else "累计时长",
                        value = if (metric == StudyMetric.Words) {
                            StudyTimeStore.formatWords(lifeWords)
                        } else {
                            StudyTimeStore.formatDuration(lifeMs)
                        }
                    )
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun MetricChip(
    modifier: Modifier,
    label: String,
    value: String,
    tint: Color
) {
    Column(
        modifier
            .softCard(radius = 14.dp, elevation = 3.dp)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Text(label, color = AppColors.InkMuted, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            color = tint,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun SummaryMiniCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    value: String
) {
    Column(
        modifier
            .softCard(radius = 18.dp, elevation = 4.dp)
            .padding(16.dp)
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(AppColors.TealSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = AppColors.Teal, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = AppColors.InkMuted, fontSize = 12.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            fontFamily = AppType.Brand,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = AppColors.Ink
        )
    }
}

@Composable
fun MetricToggle(
    metric: StudyMetric,
    onChange: (StudyMetric) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(AppShape.Pill)
            .background(AppColors.BarGhost)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(StudyMetric.Words to "词数", StudyMetric.Duration to "时长").forEach { (value, label) ->
            val on = metric == value
            Text(
                label,
                modifier = Modifier
                    .clip(AppShape.Pill)
                    .background(if (on) AppColors.Teal else Color.Transparent)
                    .clickable { onChange(value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (on) Color.White else AppColors.InkMuted
            )
        }
    }
}

@Composable
fun SevenDayBarChart(
    points: List<StudyDayPoint>,
    metric: StudyMetric,
    modifier: Modifier = Modifier
) {
    val values = points.map {
        when (metric) {
            StudyMetric.Words -> it.wordCount.toFloat()
            StudyMetric.Duration -> it.totalMs.toFloat()
        }
    }
    val maxV = values.maxOrNull()?.coerceAtLeast(1f) ?: 1f
    val hasAny = values.any { it > 0f }

    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEachIndexed { i, p ->
                val v = values[i]
                val frac = if (hasAny) (v / maxV).coerceIn(0f, 1f) else 0.12f
                val isToday = i == points.lastIndex
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (hasAny && v > 0f) {
                        Text(
                            when (metric) {
                                StudyMetric.Words -> "${p.wordCount}"
                                StudyMetric.Duration -> StudyTimeStore.formatDurationShort(p.totalMs)
                            },
                            fontSize = 10.sp,
                            color = AppColors.InkMuted,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Box(
                        Modifier
                            .width(if (isToday) 18.dp else 14.dp)
                            .weight(1f, fill = true),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(
                                    if (hasAny) frac.coerceAtLeast(if (v > 0f) 0.06f else 0.02f)
                                    else 0.12f
                                )
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(
                                    when {
                                        !hasAny -> AppColors.BarGhost
                                        v > 0f && isToday -> AppColors.Teal
                                        v > 0f -> AppColors.Teal.copy(alpha = 0.72f)
                                        else -> AppColors.BarGhost
                                    }
                                )
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            points.forEach { p ->
                Text(
                    p.label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 11.sp,
                    color = AppColors.InkMuted,
                    maxLines = 1
                )
            }
        }
    }
}
