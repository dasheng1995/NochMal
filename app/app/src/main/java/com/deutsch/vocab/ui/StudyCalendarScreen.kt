package com.deutsch.vocab.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deutsch.vocab.data.StudyMonthSummary
import com.deutsch.vocab.data.StudyTimeStore
import java.time.LocalDate
import java.time.YearMonth

private val CalBg = AppColors.MistTop
private val CalAccent = AppColors.Accent
private val CalCell = AppColors.BarGhost
private val CalToday = AppColors.Ink
/** Width/height — slightly taller than square so day + metric fit. */
private const val DayCellAspect = 0.72f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyCalendarScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { StudyTimeStore(context) }
    var metric by remember { mutableStateOf(StudyMetric.Words) }
    val today = LocalDate.now()
    val months = remember {
        store.monthSummaries(YearMonth.from(today), count = 12)
    }
    val lifeWords = remember { store.lifetimeWordCount() }
    val lifeMs = remember { store.lifetimeMs() }

    BackHandler(onBack = onBack)

AppAtmosphere {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "学习日历",
                            fontFamily = AppType.Brand,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Ink
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                tint = AppColors.Ink
                            )
                        }
                    },
                    actions = {
                        MetricToggle(
                            metric = metric,
                            onChange = { metric = it },
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { padding ->
            LazyColumn(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(AppColors.Surface)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (metric == StudyMetric.Words) "全部已学单词" else "全部学习时长",
                            fontSize = 15.sp,
                            color = AppColors.InkMuted
                        )
                        Text(
                            if (metric == StudyMetric.Words) {
                                StudyTimeStore.formatWords(lifeWords)
                            } else {
                                StudyTimeStore.formatDuration(lifeMs)
                            },
                            color = AppColors.Accent,
                            fontFamily = AppType.Brand,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                }
                items(months, key = { it.yearMonth.toString() }) { month ->
                    MonthCard(summary = month, metric = metric, today = today)
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun MonthCard(
    summary: StudyMonthSummary,
    metric: StudyMetric,
    today: LocalDate
) {
    val ym = summary.yearMonth
    val title = "${ym.year}年${ym.monthValue}月"
    val subtitle = if (summary.daysStudied == 0) {
        "这个月还没有学习"
    } else {
        val words = StudyTimeStore.formatWords(summary.wordCount)
        val dur = StudyTimeStore.formatDurationShort(summary.totalMs).ifBlank { "0m" }
        "学了 ${summary.daysStudied} 天 · $words · $dur"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AppColors.Surface)
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                fontFamily = AppType.Brand,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = AppColors.Ink
            )
            Text(subtitle, color = AppColors.InkMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        MonthGrid(summary = summary, metric = metric, today = today)
    }
}

@Composable
private fun MonthGrid(
    summary: StudyMonthSummary,
    metric: StudyMetric,
    today: LocalDate
) {
    val ym = summary.yearMonth
    val first = ym.atDay(1)
    // Monday-first like reference (一…日)
    val firstDow = first.dayOfWeek.value // 1=Mon … 7=Sun
    val leading = firstDow - 1
    val daysInMonth = ym.lengthOfMonth()
    val cells = leading + daysInMonth
    val rows = (cells + 6) / 7

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
            Text(
                w,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                color = Color.Gray,
                fontSize = 12.sp
            )
        }
    }
    Spacer(Modifier.height(6.dp))

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var day = 1
        repeat(rows) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(7) { col ->
                    val index = it * 7 + col
                    if (index < leading || day > daysInMonth) {
                        Box(Modifier.weight(1f).aspectRatio(DayCellAspect))
                    } else {
                        val d = day
                        day++
                        val date = ym.atDay(d)
                        val ms = summary.dayMs[d] ?: 0L
                        val words = summary.dayWords[d] ?: 0
                        val hasData = ms > 0L || words > 0
                        val isToday = date == today
                        DayCell(
                            modifier = Modifier.weight(1f),
                            day = d,
                            isToday = isToday,
                            hasData = hasData,
                            label = when {
                                !hasData -> ""
                                metric == StudyMetric.Words -> if (words > 0) "$words" else ""
                                else -> StudyTimeStore.formatDurationShort(ms)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    modifier: Modifier,
    day: Int,
    isToday: Boolean,
    hasData: Boolean,
    label: String
) {
    val bg = when {
        isToday && hasData -> CalToday
        isToday -> CalToday.copy(alpha = 0.85f)
        hasData -> CalAccent.copy(alpha = 0.18f)
        else -> CalCell
    }
    val fg = when {
        isToday -> Color.White
        hasData -> Color(0xFF333333)
        else -> Color(0xFFAAAAAA)
    }
    Box(
        modifier
            .aspectRatio(DayCellAspect)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .then(
                if (isToday) Modifier.border(1.5.dp, CalToday, RoundedCornerShape(8.dp))
                else Modifier
            )
            .padding(horizontal = 2.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                if (isToday) "今" else "$day",
                color = fg,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (isToday || hasData) FontWeight.SemiBold else FontWeight.Normal
            )
            if (label.isNotBlank()) {
                Text(
                    label,
                    color = fg,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    maxLines = 1
                )
            }
        }
    }
}
