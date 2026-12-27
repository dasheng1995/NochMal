package com.deutsch.vocab.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.hypot
import kotlin.math.min
import coil.compose.AsyncImage
import com.deutsch.vocab.data.DeckInfo
import com.deutsch.vocab.data.PackRepository
import com.deutsch.vocab.data.StudyTimeStore
import com.deutsch.vocab.data.Word
import com.deutsch.vocab.data.WordStatus
import com.deutsch.vocab.data.WordTextEdit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface DeckBrowse {
    data object Stats : DeckBrowse
    data class WordList(val status: WordStatus) : DeckBrowse
    data object HighErrorList : DeckBrowse
    /** [status] null means opened from「错误次数>3」. */
    data class WordDetail(val status: WordStatus?, val wordId: String) : DeckBrowse
}

private fun WordStatus.label(): String = when (this) {
    WordStatus.EASY -> "Easy（斩）"
    WordStatus.UNSEEN -> "未看过"
    WordStatus.LEARNING -> "学习中"
    WordStatus.UNKNOWN -> "学习中"
}

private const val HighErrorLabel = "错误次数>3"

private val Bg = AppColors.MistTop
private val WrongRed = Color(0xFFF8D6D6)
private val WrongText = Color(0xFFB71C1C)
private val Accent = AppColors.Accent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckListScreen(
    repo: PackRepository,
    onOpenDeck: (String) -> Unit,
    onImported: () -> Unit
) {
    var decks by remember { mutableStateOf<List<DeckInfo>>(emptyList()) }
    var decksLoading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var homeQuery by remember { mutableStateOf("") }
    var peek by remember { mutableStateOf<PackRepository.SearchHit?>(null) }
    var searchHits by remember { mutableStateOf<List<PackRepository.SearchHit>>(emptyList()) }
    val scope = rememberCoroutineScope()

    fun reloadDecks() {
        scope.launch {
            decksLoading = true
            decks = withContext(Dispatchers.IO) { repo.listDeckInfos() }
            decksLoading = false
        }
    }

    LaunchedEffect(Unit) { reloadDecks() }

    LaunchedEffect(homeQuery) {
        val q = homeQuery
        if (q.isBlank()) {
            searchHits = emptyList()
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(220)
        searchHits = withContext(Dispatchers.IO) { repo.searchInstalledWords(q) }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { repo.importPack(uri) }
            result.onSuccess {
                decks = withContext(Dispatchers.IO) { repo.listDeckInfos() }
                message = "已导入 ${it.title}（${it.wordCount} 词）"
                onImported()
            }.onFailure {
                message = "导入失败：${it.message}"
            }
        }
    }

    peek?.let { hit ->
        BackHandler { peek = null }
        BrowseWordDetailPane(
            repo = repo,
            packId = hit.packId,
            word = hit.word,
            onBack = { peek = null },
            onChanged = { reloadDecks() }
        )
        return
    }

    val searching = homeQuery.isNotBlank()
    if (searching) {
        BackHandler { homeQuery = "" }
    }

AppAtmosphere {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                if (searching) {
                    TopAppBar(
                        title = { Text("搜索", color = AppColors.Ink) },
                        navigationIcon = {
                            IconButton(onClick = { homeQuery = "" }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "退出搜索",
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
            ) {
                if (!searching) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "德词轮刷",
                                fontFamily = AppType.Brand,
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp,
                                color = AppColors.Ink,
                                letterSpacing = (-0.4).sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (decksLoading && decks.isEmpty()) {
                                    "加载词库中…"
                                } else {
                                    "已安装 ${decks.size} 个词库"
                                },
                                fontSize = 14.sp,
                                color = AppColors.InkMuted
                            )
                        }
                        Box(
                            Modifier
                                .size(44.dp)
                                .softCard(radius = 22.dp, elevation = 4.dp)
                                .clickable {
                                    picker.launch(
                                        arrayOf(
                                            "application/zip",
                                            "application/octet-stream",
                                            "*/*"
                                        )
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.UploadFile,
                                contentDescription = "导入词库",
                                tint = AppColors.Teal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                OutlinedTextField(
                    value = homeQuery,
                    onValueChange = { homeQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            if (searching) "继续搜索…" else "搜索词库或词条…",
                            color = AppColors.InkMuted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = AppColors.InkMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    shape = AppShape.Field,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Teal,
                        unfocusedBorderColor = AppColors.SurfaceBorder,
                        focusedContainerColor = AppColors.Surface,
                        unfocusedContainerColor = AppColors.Surface,
                        cursorColor = AppColors.Teal
                    ),
                    trailingIcon = {
                        if (homeQuery.isNotEmpty()) {
                            IconButton(onClick = { homeQuery = "" }) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = "清空搜索",
                                    tint = AppColors.InkMuted
                                )
                            }
                        }
                    }
                )

                if (!searching) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            picker.launch(
                                arrayOf("application/zip", "application/octet-stream", "*/*")
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Teal,
                            contentColor = Color.White
                        ),
                        shape = AppShape.Pill,
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 2.dp,
                            pressedElevation = 0.dp
                        )
                    ) {
                        Text("导入词库", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))

                if (homeQuery.isNotBlank()) {
                    Text(
                        "匹配 ${searchHits.size}${if (searchHits.size >= 80) "+" else ""}",
                        color = AppColors.InkMuted,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(searchHits, key = { "${it.packId}_${it.word.id}" }) { hit ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(AppColors.Surface)
                                    .clickable { peek = hit }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        hit.word.lemma,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp,
                                        color = AppColors.Ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        hit.word.detailDefLine,
                                        color = AppColors.InkMuted,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    hit.level,
                                    color = AppColors.Accent,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    message?.let {
                        Text(it, color = AppColors.Teal, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                    }
                    when {
                        decksLoading && decks.isEmpty() -> {
                            Text("加载词库中…", color = AppColors.InkMuted)
                        }
                        decks.isEmpty() -> {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .softCard()
                                    .padding(24.dp)
                            ) {
                                Text(
                                    "还没有词库",
                                    fontFamily = AppType.Brand,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = AppColors.Ink
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "导入 .deword 开始刷词，可同时安装多套，进度互不影响。",
                                    color = AppColors.InkMuted,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(decks, key = { it.packId }) { deck ->
                                    DeckCard(deck, onClick = { onOpenDeck(deck.packId) })
                                }
                                item { Spacer(Modifier.height(8.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckCard(deck: DeckInfo, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .softCard()
            .clickable(onClick = onClick)
            .padding(18.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                deck.title,
                fontFamily = AppType.Brand,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = AppColors.Ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                deck.level.uppercase(),
                color = AppColors.Teal,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.5.sp,
                modifier = Modifier
                    .clip(AppShape.Pill)
                    .background(AppColors.TealSoft)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            deck.packId,
            color = AppColors.InkMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(AppShape.Pill)
                .background(AppColors.BarGhost)
        ) {
            if (deck.easy > 0) {
                Box(
                    Modifier
                        .weight(deck.easy.toFloat())
                        .fillMaxHeight()
                        .background(AppColors.Teal)
                )
            }
            if (deck.learning > 0) {
                Box(
                    Modifier
                        .weight(deck.learning.toFloat())
                        .fillMaxHeight()
                        .background(AppColors.Accent)
                )
            }
            if (deck.unseen > 0) {
                Box(
                    Modifier
                        .weight(deck.unseen.toFloat())
                        .fillMaxHeight()
                        .background(Color(0xFFD5DBE3))
                )
            }
            if (deck.easy + deck.learning + deck.unseen == 0) {
                Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StatDot("斩 ${deck.easy}", AppColors.Teal)
                StatDot("在学 ${deck.learning}", AppColors.Accent)
                StatDot("未看 ${deck.unseen}", AppColors.InkMuted)
            }
            Text(
                "共 ${deck.wordCount} 词",
                color = AppColors.InkMuted,
                fontSize = 12.sp
            )
        }
        if (deck.highError > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "$HighErrorLabel ${deck.highError}",
                color = AppColors.Danger,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun StatDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(label, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckHomeScreen(
    repo: PackRepository,
    packId: String,
    onBack: () -> Unit,
    onStartQuiz: () -> Unit
) {
    var refreshTick by remember { mutableIntStateOf(0) }
    var browse by remember { mutableStateOf<DeckBrowse>(DeckBrowse.Stats) }
    val deck = remember(packId, refreshTick) {
        repo.deckInfo(packId)
    }
    if (deck == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    fun goBackOneLevel() {
        browse = when (val b = browse) {
            is DeckBrowse.WordDetail ->
                if (b.status != null) DeckBrowse.WordList(b.status) else DeckBrowse.HighErrorList
            is DeckBrowse.WordList -> DeckBrowse.Stats
            DeckBrowse.HighErrorList -> DeckBrowse.Stats
            DeckBrowse.Stats -> {
                onBack()
                DeckBrowse.Stats
            }
        }
    }

    BackHandler { goBackOneLevel() }

    when (val page = browse) {
        DeckBrowse.Stats -> DeckStatsPane(
            deck = deck,
            onBack = onBack,
            onOpenStatus = { browse = DeckBrowse.WordList(it) },
            onOpenHighError = { browse = DeckBrowse.HighErrorList },
            onStartQuiz = onStartQuiz,
            onDelete = {
                repo.deletePack(packId)
                onBack()
            }
        )

        is DeckBrowse.WordList -> {
            val words = remember(packId, page.status, refreshTick) {
                repo.wordsWithStatus(packId, page.status)
            }
            StatusWordListPane(
                title = "${page.status.label()} · ${words.size}",
                words = words,
                onBack = { browse = DeckBrowse.Stats },
                onOpenWord = { browse = DeckBrowse.WordDetail(page.status, it) },
                onRemoveFromEasy = if (page.status == WordStatus.EASY) {
                    { wordId ->
                        repo.updateProgress(packId, wordId) {
                            it.copy(status = WordStatus.LEARNING)
                        }
                        refreshTick++
                    }
                } else {
                    null
                }
            )
        }

        DeckBrowse.HighErrorList -> {
            val entries = remember(packId, refreshTick) {
                repo.wordsWithHighError(packId)
            }
            StatusWordListPane(
                title = "$HighErrorLabel · ${entries.size}",
                words = entries.map { it.first },
                wrongCounts = entries.associate { it.first.id to it.second },
                onBack = { browse = DeckBrowse.Stats },
                onOpenWord = { browse = DeckBrowse.WordDetail(null, it) }
            )
        }

        is DeckBrowse.WordDetail -> {
            val word = remember(packId, page.wordId, refreshTick) {
                repo.wordById(packId, page.wordId)
            }
            val backList: DeckBrowse =
                if (page.status != null) DeckBrowse.WordList(page.status) else DeckBrowse.HighErrorList
            if (word == null) {
                LaunchedEffect(Unit) { browse = backList }
            } else {
                BrowseWordDetailPane(
                    repo = repo,
                    packId = packId,
                    word = word,
                    onBack = { browse = backList },
                    onChanged = { refreshTick++ }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckStatsPane(
    deck: DeckInfo,
    onBack: () -> Unit,
    onOpenStatus: (WordStatus) -> Unit,
    onOpenHighError: () -> Unit,
    onStartQuiz: () -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val packToday = remember(deck.packId) {
        StudyTimeStore(context).todayMsForPack(deck.packId)
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除本词库？") },
            text = {
                Text("将删除「${deck.title}」（${deck.level} / ${deck.packId}）的词库文件与本地进度，此操作不可恢复。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    }
                ) {
                    Text("删除", color = Color.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(deck.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        containerColor = Bg
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize()
        ) {
            Text("${deck.level} · ${deck.packId}", color = Color.Gray, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("词库统计", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                TextButton(onClick = { confirmDelete = true }) {
                    Text("删除本词库", color = Color.Red, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            StatRow("Easy（斩）", deck.easy, clickable = true) { onOpenStatus(WordStatus.EASY) }
            StatRow("未看过", deck.unseen, clickable = true) { onOpenStatus(WordStatus.UNSEEN) }
            StatRow("学习中", deck.learning, clickable = true) { onOpenStatus(WordStatus.LEARNING) }
            StatRow("第几轮", deck.round, clickable = false)
            Spacer(Modifier.height(12.dp))
            Text(
                "斩 + 未看过 + 学习中 = ${deck.easy + deck.unseen + deck.learning} / ${deck.wordCount}",
                color = Color.Gray,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            StatRow(HighErrorLabel, deck.highError, clickable = true, onClick = onOpenHighError)
            Spacer(Modifier.height(8.dp))
            StatTextRow("今日（本库）", StudyTimeStore.formatDuration(packToday))
            Spacer(Modifier.height(24.dp))
            Button(onClick = onStartQuiz, modifier = Modifier.fillMaxWidth()) {
                Text("开始刷词")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusWordListPane(
    title: String,
    words: List<Word>,
    onBack: () -> Unit,
    onOpenWord: (String) -> Unit,
    onRemoveFromEasy: ((String) -> Unit)? = null,
    wrongCounts: Map<String, Int>? = null
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(words, query) {
        val q = query.trim()
        if (q.isEmpty()) words
        else {
            val needle = q.lowercase()
            words.filter { w ->
                w.lemma.lowercase().contains(needle) ||
                    w.defZh.lowercase().contains(needle) ||
                    w.defEn.lowercase().contains(needle) ||
                    w.ipa.lowercase().contains(needle)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (query.isBlank()) title
                        else "$title · 匹配 ${filtered.size}"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        containerColor = Bg
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                placeholder = { Text("搜索当前列表…") },
                shape = RoundedCornerShape(12.dp)
            )
            when {
                words.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("该分类暂无单词", color = Color.Gray)
                }

                filtered.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("无匹配单词", color = Color.Gray)
                }

                else -> LazyColumn(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { word ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable { onOpenWord(word.id) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    word.lemma,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 17.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    word.detailDefLine,
                                    color = Color(0xFF666666),
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val wrongN = wrongCounts?.get(word.id)
                            if (wrongN != null) {
                                Text(
                                    "错 $wrongN 次",
                                    color = Color(0xFFB45309),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                            if (onRemoveFromEasy != null) {
                                TextButton(
                                    onClick = { onRemoveFromEasy(word.id) },
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    Text("移出", color = Accent, fontSize = 13.sp)
                                }
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.Gray
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseWordDetailPane(
    repo: PackRepository,
    packId: String,
    word: Word,
    onBack: () -> Unit,
    onChanged: () -> Unit
) {
    var displayWord by remember(word.id) { mutableStateOf(word) }
    LaunchedEffect(word) { displayWord = word }
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                player.stop()
                player.release()
            }
        }
    }
    fun play(file: File?) {
        if (file == null) return
        runCatching {
            player.reset()
            player.setDataSource(file.absolutePath)
            player.prepare()
            player.start()
        }
    }
    val imageFile = remember(displayWord.id) { repo.mediaFile(packId, displayWord.image.path) }
    val audioWord = remember(displayWord.id) { repo.mediaFile(packId, displayWord.audioWord) }
    val audioSentence = remember(displayWord.id) {
        repo.mediaFile(packId, displayWord.audioSentence)
    }

    WordDetailScreen(
        word = displayWord,
        imageFile = imageFile,
        autoPlayToken = 0,
        continueLabel = "返回",
        autoPlay = false,
        onPlayWord = { play(audioWord) },
        onPlaySentence = { play(audioSentence ?: audioWord) },
        onEasy = {
            repo.updateProgress(packId, displayWord.id) { it.copy(status = WordStatus.EASY) }
            onChanged()
            onBack()
        },
        onContinue = onBack,
        onBack = onBack,
        onSaveEdit = { edit ->
            displayWord = repo.updateWordTexts(packId, displayWord.id, edit)
            onChanged()
            true
        }
    )
}

@Composable
private fun StatRow(
    label: String,
    count: Int,
    clickable: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .then(
                if (clickable && onClick != null) Modifier.clickable(onClick = onClick)
                else Modifier
            )
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$count", fontWeight = FontWeight.Bold)
            if (clickable) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun StatTextRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Text(value, fontWeight = FontWeight.Bold, color = Accent)
    }
}

@Composable
fun QuizScreen(
    vm: QuizViewModel,
    packId: String,
    onBack: () -> Unit
) {
    LaunchedEffect(packId) { vm.start(packId) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, packId) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vm.resumeStudyTimer()
                Lifecycle.Event.ON_PAUSE -> vm.pauseStudyTimer()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            vm.pauseStudyTimer()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler {
        when {
            vm.showDetail -> vm.closeDetailToQuiz()
            else -> {
                vm.pauseStudyTimer()
                onBack()
            }
        }
    }

    // Freeze DetailSession inside targetState so exit animation never flashes a null session.
    val display: QuizDisplay = when {
        vm.finished -> QuizDisplay.Finished
        vm.showDetail && vm.detailSession != null -> QuizDisplay.Detail(vm.detailSession!!)
        vm.question != null -> QuizDisplay.Question(vm.question!!.word.id)
        else -> QuizDisplay.Loading
    }

    // Unified fade+slide for 斩 / 选对进释义 / 继续 / 返回 — same timing as FastTween.
    AnimatedContent(
        targetState = display,
        contentKey = { pane ->
            when (pane) {
                QuizDisplay.Loading -> "load"
                QuizDisplay.Finished -> "fin"
                is QuizDisplay.Question -> "q:${pane.wordId}"
                is QuizDisplay.Detail -> "d:${pane.session.word.id}:${pane.session.isHistory}"
            }
        },
        transitionSpec = {
            val forward = quizTransitionForward(initialState, targetState)
            if (forward) {
                (fadeIn(FastTween) + slideInHorizontally(FastOffsetTween) { it / 8 }) togetherWith
                    (fadeOut(FastTween) + slideOutHorizontally(FastOffsetTween) { -it / 10 })
            } else {
                (fadeIn(FastTween) + slideInHorizontally(FastOffsetTween) { -it / 8 }) togetherWith
                    (fadeOut(FastTween) + slideOutHorizontally(FastOffsetTween) { it / 10 })
            }
        },
        label = "quizFlow"
    ) { pane ->
        when (pane) {
            QuizDisplay.Finished, QuizDisplay.Loading, is QuizDisplay.Question -> {
                QuizQuestionPane(vm = vm, packId = packId, onBack = onBack)
            }
            is QuizDisplay.Detail -> {
                val session = pane.session
                WordDetailScreen(
                    word = session.word,
                    imageFile = session.imageFile,
                    autoPlayToken = vm.detailOpenToken,
                    progressFraction = vm.progressFraction,
                    onPlayWord = { vm.playWordAudio() },
                    onPlaySentence = { vm.playSentenceAudio() },
                    onEasy = { vm.markEasy() },
                    onUnchop = { vm.unmarkEasy() },
                    isEasy = session.isEasy,
                    onContinue = { vm.nextFromDetail() },
                    onBack = { vm.closeDetailToQuiz() },
                    onSaveEdit = { edit -> vm.saveWordEdit(edit) != null }
                )
            }
        }
    }
}

/** Quiz page stack for AnimatedContent — includes word id so 斩→下一词 also animates. */
private sealed interface QuizDisplay {
    data object Loading : QuizDisplay
    data object Finished : QuizDisplay
    data class Question(val wordId: String) : QuizDisplay
    data class Detail(val session: DetailSession) : QuizDisplay
}

private fun quizTransitionForward(from: QuizDisplay, to: QuizDisplay): Boolean = when {
    from is QuizDisplay.Question && to is QuizDisplay.Detail -> true
    from is QuizDisplay.Detail && to is QuizDisplay.Question -> {
        // 斩/继续到下一词：前进；历史释义返回当前题：后退
        from.session.isHistory || from.session.word.id != to.wordId
    }
    from is QuizDisplay.Question && to is QuizDisplay.Question -> true
    from is QuizDisplay.Detail && to is QuizDisplay.Detail -> true
    to is QuizDisplay.Finished -> true
    else -> true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizQuestionPane(
    vm: QuizViewModel,
    packId: String,
    onBack: () -> Unit
) {
    val q = vm.question
    AppAtmosphere {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                if (!vm.finished) {
                    DetailDiagonalActionBar(
                        isEasy = false,
                        onEasy = { vm.markEasy() },
                        onUnchop = null,
                        continueLabel = "例句",
                        continueIcon = Icons.AutoMirrored.Filled.VolumeUp,
                        onContinue = { vm.playSentenceAudio() }
                    )
                }
            }
        ) { padding ->
            when {
                vm.finished -> Column(
                    Modifier.padding(padding).fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "本轮刷完了",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Ink
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "已斩词保留；其余已重置为未看过",
                        color = AppColors.InkMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Teal,
                            contentColor = Color.White
                        ),
                        shape = AppShape.Pill
                    ) { Text("返回词库") }
                }

                q == null -> Box(
                    Modifier.padding(padding).fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("加载中…", color = AppColors.InkMuted)
                }

                else -> {
                    val prompt = q.word.quizPrompt
                    val isDrill = q.word.quiz?.isValid == true
                    val layout = remember(prompt, isDrill) {
                        quizLayoutForLemma(prompt, drillMode = isDrill)
                    }
                    Column(
                        Modifier
                            .padding(padding)
                            .padding(horizontal = 14.dp)
                            .fillMaxSize()
                    ) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .softCard(radius = 18.dp, elevation = 3.dp)
                                    .clickable(onClick = onBack),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "返回",
                                    tint = AppColors.Ink,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            val summary = vm.previousSummary
                            val chipText = if (summary.isNotBlank() && vm.previousWord != null) {
                                summary
                            } else {
                                "刷词 · $packId"
                            }
                            Text(
                                chipText,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = AppColors.InkMuted,
                                modifier = Modifier
                                    .weight(1f)
                                    .softCard(radius = 999.dp, elevation = 2.dp)
                                    .then(
                                        if (vm.previousWord != null) {
                                            Modifier.clickable { vm.openPreviousDetail() }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { vm.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(AppShape.Pill),
                            color = AppColors.Teal,
                            trackColor = AppColors.BarGhost
                        )
                        Spacer(Modifier.height(8.dp))
                        if (q.imageFile != null) {
                            AsyncImage(
                                model = q.imageFile,
                                contentDescription = "词义配图",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(layout.imageWeight)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AppColors.Surface)
                                    .border(1.dp, AppColors.SurfaceBorder, RoundedCornerShape(14.dp))
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (isDrill && q.word.quiz?.type?.isNotBlank() == true) {
                            Text(
                                quizTypeLabel(q.word.quiz?.type.orEmpty()),
                                fontSize = 11.sp,
                                color = AppColors.Teal,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .clip(AppShape.Pill)
                                    .background(AppColors.TealSoft)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        SelectionContainer {
                            Text(
                                prompt,
                                fontSize = layout.lemmaSp.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (layout.lemmaSp + 4).sp,
                                color = AppColors.Ink,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                maxLines = layout.lemmaMaxLines,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (q.audioWordFile != null) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(layout.ipaIconDp.dp)
                                        .clip(CircleShape)
                                        .background(AppColors.TealSoft)
                                        .clickable { vm.playWordAudio() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "单词发音",
                                        tint = AppColors.Teal,
                                        modifier = Modifier.size((layout.ipaIconDp * 0.55f).dp)
                                    )
                                }
                            }
                        }
                        if (q.word.exampleDe.isNotBlank() && !isDrill) {
                            Spacer(Modifier.height(8.dp))
                            QuizExampleCard(
                                exampleDe = q.word.exampleDe,
                                exampleSp = layout.exampleSp,
                                onPlay = { vm.playSentenceAudio() }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        if (q.isFill) {
                            QuizFillPanel(
                                wordId = q.word.id,
                                blanks = q.word.quiz?.blanks.orEmpty(),
                                wrongIndices = vm.fillWrongIndices,
                                reveal = vm.fillReveal,
                                locked = vm.correctHighlightIndex != null || vm.showDetail,
                                onSubmit = { vm.submitFill(it) },
                                modifier = Modifier
                                    .weight(layout.optionsWeight)
                                    .fillMaxWidth()
                            )
                        } else {
                            OptionGridCompact(
                                options = q.options.map { it.label },
                                wrongIndices = vm.wrongIndices,
                                correctIndex = vm.correctHighlightIndex,
                                onSelect = { vm.selectOption(it) },
                                optionTextSp = layout.optionSp,
                                modifier = Modifier
                                    .weight(layout.optionsWeight)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizFillPanel(
    wordId: String,
    blanks: List<com.deutsch.vocab.data.QuizBlank>,
    wrongIndices: Set<Int>,
    reveal: Boolean,
    locked: Boolean,
    onSubmit: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var drafts by remember(wordId) {
        mutableStateOf(List(blanks.size) { "" })
    }
    LaunchedEffect(wordId) {
        drafts = List(blanks.size) { "" }
    }
    val focusRequesters = remember(wordId, blanks.size) {
        List(blanks.size) { FocusRequester() }
    }
    LaunchedEffect(wordId) {
        if (blanks.isNotEmpty()) {
            runCatching { focusRequesters.first().requestFocus() }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blanks.forEachIndexed { i, blank ->
            val wrong = i in wrongIndices
            OutlinedTextField(
                value = drafts.getOrElse(i) { "" },
                onValueChange = { v ->
                    if (locked) return@OutlinedTextField
                    drafts = drafts.toMutableList().also { list ->
                        if (i < list.size) list[i] = v
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequesters[i]),
                enabled = !locked,
                singleLine = true,
                label = {
                    Text(blank.label.ifBlank { "空格 ${i + 1}" })
                },
                isError = wrong,
                supportingText = if (reveal && wrong) {
                    {
                        Text(
                            "答案：${blank.answers.firstOrNull().orEmpty()}",
                            color = WrongText
                        )
                    }
                } else null,
                keyboardOptions = KeyboardOptions(
                    imeAction = if (i == blanks.lastIndex) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = {
                        if (i + 1 < focusRequesters.size) {
                            focusRequesters[i + 1].requestFocus()
                        }
                    },
                    onDone = {
                        keyboard?.hide()
                        if (!locked) onSubmit(drafts)
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (wrong) WrongText else AppColors.Teal,
                    unfocusedBorderColor = if (wrong) WrongText else AppColors.SurfaceBorder,
                    errorBorderColor = WrongText,
                    cursorColor = AppColors.Teal,
                    focusedContainerColor = AppColors.Surface,
                    unfocusedContainerColor = AppColors.Surface
                )
            )
        }
        Button(
            onClick = {
                keyboard?.hide()
                onSubmit(drafts)
            },
            enabled = !locked && drafts.any { it.isNotBlank() },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.Teal,
                contentColor = Color.White
            ),
            shape = AppShape.Pill
        ) {
            Text("提交", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun QuizExampleCard(
    exampleDe: String,
    exampleSp: Int,
    onPlay: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, AppColors.Teal, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(AppColors.TealSoft)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "听例句",
                    tint = AppColors.Teal,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                "例句",
                color = AppColors.Teal,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.6.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        SelectionContainer(Modifier.fillMaxWidth()) {
            Text(
                exampleDe,
                fontSize = (exampleSp + 4).sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = (exampleSp + 8).sp,
                color = AppColors.Ink,
                softWrap = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Round every corner of a polygon (quadratic fillets). */
private fun roundedPolygonPath(points: List<Offset>, cornerR: Float): Path {
    val path = Path()
    if (points.size < 3) return path
    val n = points.size
    fun Offset.len() = hypot(x, y)
    fun Offset.norm(): Offset {
        val l = len().coerceAtLeast(0.0001f)
        return Offset(x / l, y / l)
    }
    for (i in 0 until n) {
        val prev = points[(i - 1 + n) % n]
        val curr = points[i]
        val next = points[(i + 1) % n]
        val toPrev = (prev - curr).norm()
        val toNext = (next - curr).norm()
        val maxR = min(
            (prev - curr).len() / 2f,
            (next - curr).len() / 2f
        )
        val r = min(cornerR, maxR)
        val p1 = Offset(curr.x + toPrev.x * r, curr.y + toPrev.y * r)
        val p2 = Offset(curr.x + toNext.x * r, curr.y + toNext.y * r)
        if (i == 0) path.moveTo(p1.x, p1.y) else path.lineTo(p1.x, p1.y)
        path.quadraticBezierTo(curr.x, curr.y, p2.x, p2.y)
    }
    path.close()
    return path
}

/**
 * 斩：左直边 + 右斜边（/，顶宽底窄），四角圆角。
 * 顶点：TL(0,0) TR(w,0) BR(w-skew,h) BL(0,h)
 */
private class DiagonalCutLeftShape(private val skewPx: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val r = min(size.height / 2f, with(density) { 16.dp.toPx() })
        val skew = skewPx.coerceIn(0f, size.width * 0.45f)
        val pts = listOf(
            Offset(0f, 0f),
            Offset(size.width, 0f),
            Offset(size.width - skew, size.height),
            Offset(0f, size.height)
        )
        return Outline.Generic(roundedPolygonPath(pts, r))
    }
}

/**
 * 继续：左斜边与斩右边平行（/），右直边，四角圆角。
 * 顶点：TL(skew,0) TR(w,0) BR(w,h) BL(0,h)
 */
private class DiagonalCutRightShape(private val skewPx: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val r = min(size.height / 2f, with(density) { 16.dp.toPx() })
        val skew = skewPx.coerceIn(0f, size.width * 0.35f)
        val pts = listOf(
            Offset(skew, 0f),
            Offset(size.width, 0f),
            Offset(size.width, size.height),
            Offset(0f, size.height)
        )
        return Outline.Generic(roundedPolygonPath(pts, r))
    }
}

/**
 * Left small 斩 + right wide 继续; parallel / cuts.
 * [gap] is the *visible* seam width. Boxes overlap by skew so the diagonal
 * insets don't add extra empty space (Row spacing alone looked like gap+skew).
 */
@Composable
private fun DetailDiagonalActionBar(
    isEasy: Boolean,
    onEasy: () -> Unit,
    onUnchop: (() -> Unit)?,
    continueLabel: String,
    onContinue: () -> Unit,
    continueIcon: ImageVector? = null,
    skew: Dp = 18.dp,
    gap: Dp = 10.dp,
    barHeight: Dp = 52.dp
) {
    val density = LocalDensity.current
    val skewPx = with(density) { skew.toPx() }
    val leftFrac = if (isEasy) 0.34f else 0.24f
    val leftShape = remember(skewPx) { DiagonalCutLeftShape(skewPx) }
    val rightShape = remember(skewPx) { DiagonalCutRightShape(skewPx) }

    Box(
        Modifier
            .fillMaxWidth()
            .background(AppColors.MistTop.copy(alpha = 0.96f))
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
        ) {
            val leftW = maxWidth * leftFrac
            // Overlap by skew so the visible parallel seam ≈ [gap], not gap+skew.
            val rightOffset = leftW - skew + gap
            val rightW = (maxWidth - rightOffset).coerceAtLeast(0.dp)

            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = rightOffset)
                    .width(rightW)
                    .fillMaxHeight()
                    .clip(rightShape)
                    .background(AppColors.Teal)
                    .pressableScale(onClick = onContinue),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (continueIcon != null) {
                        Icon(
                            continueIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        continueLabel,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(leftW)
                    .fillMaxHeight()
                    .clip(leftShape)
                    .background(AppColors.Ink)
                    .pressableScale {
                        if (isEasy && onUnchop != null) onUnchop() else onEasy()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isEasy && onUnchop != null) {
                    Text(
                        "撤回斩",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = null,
                            tint = Color(0xFFF0C14A),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            "斩",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}

private data class QuizLayoutMetrics(
    val lemmaSp: Int,
    val lemmaMaxLines: Int,
    val metaSp: Int,
    val exampleSp: Int,
    val exampleMaxLines: Int,
    val optionSp: Int,
    val ipaIconDp: Int,
    val imageWeight: Float,
    val optionsWeight: Float
)

private data class DetailLemmaStyle(val fontSp: Int, val lineSp: Int)

/** Longer conjugations need smaller type + explicit lineHeight to avoid overlap. */
private fun detailLemmaStyle(lemma: String): DetailLemmaStyle {
    val len = lemma.length
    return when {
        len <= 18 -> DetailLemmaStyle(fontSp = 32, lineSp = 40)
        len <= 32 -> DetailLemmaStyle(fontSp = 26, lineSp = 34)
        len <= 48 -> DetailLemmaStyle(fontSp = 22, lineSp = 30)
        else -> DetailLemmaStyle(fontSp = 18, lineSp = 26)
    }
}

private fun quizTypeLabel(type: String): String = when (type.trim().lowercase()) {
    "meaning" -> "含义"
    "forms" -> "变形"
    "prep" -> "介词搭配"
    "modal" -> "情态动词"
    "contrast" -> "时态对照"
    else -> type.ifBlank { "练习" }
}

/** Shrink image / fonts when lemma is long so wrapped text still fits first screen. */
private fun quizLayoutForLemma(lemma: String, drillMode: Boolean = false): QuizLayoutMetrics {
    val len = lemma.length
    val base = when {
        len <= 18 -> QuizLayoutMetrics(
            lemmaSp = 26, lemmaMaxLines = 2, metaSp = 12,
            exampleSp = 12, exampleMaxLines = 4, optionSp = 12,
            ipaIconDp = 34, imageWeight = 0.28f, optionsWeight = 0.40f
        )
        len <= 32 -> QuizLayoutMetrics(
            lemmaSp = 22, lemmaMaxLines = 2, metaSp = 11,
            exampleSp = 11, exampleMaxLines = 4, optionSp = 11,
            ipaIconDp = 32, imageWeight = 0.24f, optionsWeight = 0.42f
        )
        len <= 48 -> QuizLayoutMetrics(
            lemmaSp = 18, lemmaMaxLines = 3, metaSp = 11,
            exampleSp = 10, exampleMaxLines = 4, optionSp = 11,
            ipaIconDp = 30, imageWeight = 0.20f, optionsWeight = 0.44f
        )
        else -> QuizLayoutMetrics(
            lemmaSp = 16, lemmaMaxLines = 3, metaSp = 10,
            exampleSp = 10, exampleMaxLines = 4, optionSp = 10,
            ipaIconDp = 28, imageWeight = 0.16f, optionsWeight = 0.46f
        )
    }
    return if (!drillMode) base
    else base.copy(
        lemmaMaxLines = (base.lemmaMaxLines + 1).coerceAtMost(4),
        imageWeight = 0.01f,
        optionsWeight = (base.optionsWeight + base.imageWeight).coerceAtMost(0.72f),
        optionSp = (base.optionSp + 1).coerceAtMost(14)
    )
}

@Composable
private fun OptionGridCompact(
    options: List<String>,
    wrongIndices: Set<Int>,
    onSelect: (Int) -> Unit,
    optionTextSp: Int = 12,
    correctIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(2).forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { colIndex, text ->
                    val i = rowIndex * 2 + colIndex
                    val wrong = i in wrongIndices
                    val correct = correctIndex != null && i == correctIndex
                    val bg = when {
                        correct -> AppColors.TealSoft
                        wrong -> WrongRed
                        else -> AppColors.Surface
                    }
                    val fg = when {
                        correct -> AppColors.Teal
                        wrong -> WrongText
                        else -> AppColors.Ink
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressableScale(enabled = !wrong && correctIndex == null) { onSelect(i) }
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text,
                            textAlign = TextAlign.Center,
                            fontSize = optionTextSp.sp,
                            lineHeight = (optionTextSp + 3).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 4,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis,
                            color = fg
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordDetailScreen(
    word: Word,
    imageFile: File?,
    autoPlayToken: Int,
    onPlayWord: () -> Unit,
    onPlaySentence: () -> Unit,
    onEasy: () -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    continueLabel: String = "继续",
    autoPlay: Boolean = true,
    isEasy: Boolean = false,
    onUnchop: (() -> Unit)? = null,
    progressFraction: Float? = null,
    /** When non-null, shows edit button; return true if save succeeded. */
    onSaveEdit: ((WordTextEdit) -> Boolean)? = null
) {
    var editing by remember(word.id) { mutableStateOf(false) }
    var draftLemma by remember(word.id) { mutableStateOf(word.lemma) }
    var draftIpa by remember(word.id) { mutableStateOf(word.ipa) }
    var draftPos by remember(word.id) { mutableStateOf(word.pos) }
    var draftDefZh by remember(word.id) { mutableStateOf(word.defZh) }
    var draftDefEn by remember(word.id) { mutableStateOf(word.defEn) }
    var draftDefZhFull by remember(word.id) { mutableStateOf(word.defZhFull) }
    var draftExampleDe by remember(word.id) { mutableStateOf(word.exampleDe) }
    var draftExampleZh by remember(word.id) { mutableStateOf(word.exampleZh) }
    var draftExampleEn by remember(word.id) { mutableStateOf(word.exampleEn) }
    var saveError by remember { mutableStateOf<String?>(null) }

    fun resetDraftFromWord() {
        draftLemma = word.lemma
        draftIpa = word.ipa
        draftPos = word.pos
        draftDefZh = word.defZh
        draftDefEn = word.defEn
        draftDefZhFull = word.defZhFull
        draftExampleDe = word.exampleDe
        draftExampleZh = word.exampleZh
        draftExampleEn = word.exampleEn
        saveError = null
    }

    fun beginEdit() {
        resetDraftFromWord()
        editing = true
    }

    fun cancelEdit() {
        editing = false
        resetDraftFromWord()
    }

    fun commitEdit() {
        val handler = onSaveEdit ?: return
        val edit = WordTextEdit(
            lemma = draftLemma,
            ipa = draftIpa,
            pos = draftPos,
            defZh = draftDefZh,
            defEn = draftDefEn,
            defZhFull = draftDefZhFull.ifBlank { draftDefZh },
            exampleDe = draftExampleDe,
            exampleZh = draftExampleZh,
            exampleEn = draftExampleEn
        )
        val ok = runCatching { handler(edit) }.getOrDefault(false)
        if (ok) {
            editing = false
            saveError = null
        } else {
            saveError = "保存失败，请重试"
        }
    }

    LaunchedEffect(autoPlayToken, word.id) {
        if (autoPlay && !editing) onPlaySentence()
    }

    // Sync draft when word object updates after a successful save.
    LaunchedEffect(word) {
        if (!editing) resetDraftFromWord()
    }

    BackHandler(enabled = editing) { cancelEdit() }

    AppAtmosphere {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                if (onSaveEdit != null) {
                    TopAppBar(
                        title = {
                            Text(
                                if (editing) "编辑单词" else "释义",
                                fontWeight = FontWeight.Bold,
                                color = AppColors.Ink
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = {
                                if (editing) cancelEdit() else onBack()
                            }) {
                                Icon(
                                    if (editing) Icons.Default.Close
                                    else Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (editing) "取消编辑" else "返回",
                                    tint = AppColors.Ink
                                )
                            }
                        },
                        actions = {
                            if (editing) {
                                IconButton(onClick = { commitEdit() }) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "保存",
                                        tint = AppColors.Teal
                                    )
                                }
                            } else {
                                IconButton(onClick = { beginEdit() }) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "编辑",
                                        tint = AppColors.Teal
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                    )
                }
            },
            bottomBar = {
                if (!editing) {
                    DetailDiagonalActionBar(
                        isEasy = isEasy,
                        onEasy = onEasy,
                        onUnchop = onUnchop,
                        continueLabel = continueLabel,
                        onContinue = onContinue
                    )
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(
                            onClick = { cancelEdit() },
                            modifier = Modifier.weight(1f)
                        ) { Text("取消", color = AppColors.InkMuted) }
                        Button(
                            onClick = { commitEdit() },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Teal,
                                contentColor = Color.White
                            ),
                            shape = AppShape.Pill
                        ) { Text("保存") }
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier
                    .padding(padding)
                    .padding(horizontal = 16.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                if (progressFraction != null && !editing) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(AppShape.Pill),
                        color = AppColors.Teal,
                        trackColor = AppColors.BarGhost
                    )
                    Spacer(Modifier.height(12.dp))
                } else {
                    Spacer(Modifier.height(8.dp))
                }

                if (editing) {
                    saveError?.let {
                        Text(it, color = AppColors.Danger, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                    }
                    EditField("词条 (lemma)", draftLemma) { draftLemma = it }
                    EditField("音标 (ipa)", draftIpa) { draftIpa = it }
                    EditField("词性 (pos)", draftPos) { draftPos = it }
                    EditField("中文释义", draftDefZh, singleLine = false) { draftDefZh = it }
                    EditField("完整中文释义", draftDefZhFull, singleLine = false) { draftDefZhFull = it }
                    EditField("英文释义", draftDefEn, singleLine = false) { draftDefEn = it }
                    EditField("例句 (德)", draftExampleDe, singleLine = false) { draftExampleDe = it }
                    EditField("例句 (中)", draftExampleZh, singleLine = false) { draftExampleZh = it }
                    EditField("例句 (英)", draftExampleEn, singleLine = false) { draftExampleEn = it }
                    Spacer(Modifier.height(24.dp))
                } else {
                    val lemmaStyle = remember(word.lemma) { detailLemmaStyle(word.lemma) }
                    SelectionContainer {
                        Text(
                            word.lemma,
                            fontSize = lemmaStyle.fontSp.sp,
                            lineHeight = lemmaStyle.lineSp.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Ink,
                            softWrap = true,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AppColors.TealSoft)
                                .clickable(onClick = onPlayWord),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "发音",
                                tint = AppColors.Teal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "/${word.ipa}/",
                            color = AppColors.InkMuted,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            word.level.uppercase(),
                            color = AppColors.Teal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(AppShape.Pill)
                                .background(AppColors.TealSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            word.detailDefLine,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.Ink,
                            softWrap = true,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val quizExplain = word.quiz?.explain?.trim().orEmpty()
                    if (quizExplain.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            quizExplain,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = AppColors.InkMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (imageFile != null) {
                        AsyncImage(
                            model = imageFile,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, AppColors.SurfaceBorder, RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .softCard(radius = 18.dp, elevation = 4.dp)
                            .padding(14.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "例句",
                                fontWeight = FontWeight.Bold,
                                color = AppColors.Teal,
                                fontSize = 12.sp,
                                letterSpacing = 0.6.sp
                            )
                            if (word.exampleDe.isNotBlank()) {
                                Text(
                                    "播放",
                                    color = AppColors.Teal,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clip(AppShape.Pill)
                                        .background(AppColors.TealSoft)
                                        .clickable(onClick = onPlaySentence)
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (word.exampleDe.isNotBlank()) {
                            SelectionContainer {
                                Column {
                                    Text(
                                        word.exampleDe,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppColors.Ink,
                                        softWrap = true
                                    )
                                    val zh = word.exampleZhDisplay
                                    if (zh.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            zh,
                                            color = AppColors.InkMuted,
                                            fontSize = 13.sp,
                                            softWrap = true
                                        )
                                    }
                                    if (word.exampleEn.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            word.exampleEn,
                                            color = AppColors.InkMuted,
                                            fontSize = 13.sp,
                                            softWrap = true
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("暂无例句", color = AppColors.InkMuted)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun EditField(
    label: String,
    value: String,
    singleLine: Boolean = true,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        maxLines = if (singleLine) 1 else 6,
        shape = RoundedCornerShape(12.dp)
    )
}
