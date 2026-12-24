package com.deutsch.vocab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deutsch.vocab.data.PackRepository
import com.deutsch.vocab.ui.AppAtmosphere
import com.deutsch.vocab.ui.AppColors
import com.deutsch.vocab.ui.DeckHomeScreen
import com.deutsch.vocab.ui.DeckListScreen
import com.deutsch.vocab.ui.FastOffsetTween
import com.deutsch.vocab.ui.FastTween
import com.deutsch.vocab.ui.QuizScreen
import com.deutsch.vocab.ui.QuizViewModel
import com.deutsch.vocab.ui.StudyCalendarScreen
import com.deutsch.vocab.ui.StudyStatsScreen

private enum class HomeTab { Decks, Stats }

sealed interface Route {
    data object Home : Route
    data class Deck(val packId: String) : Route
    data class Quiz(val packId: String) : Route
    data object StudyCalendar : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = PackRepository(applicationContext)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = AppColors.Teal,
                    secondary = AppColors.Accent,
                    background = AppColors.MistTop,
                    surface = AppColors.Surface
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
                    var route by remember { mutableStateOf<Route>(Route.Home) }
                    var homeTab by remember { mutableStateOf(HomeTab.Decks) }
                    val quizVm: QuizViewModel = viewModel()
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = {
                            val forward = targetState !is Route.Home && initialState is Route.Home ||
                                targetState is Route.Quiz ||
                                targetState is Route.StudyCalendar
                            if (forward) {
                                (fadeIn(FastTween) + slideInHorizontally(FastOffsetTween) { it / 5 }) togetherWith
                                    (fadeOut(FastTween) + slideOutHorizontally(FastOffsetTween) { -it / 6 })
                            } else {
                                (fadeIn(FastTween) + slideInHorizontally(FastOffsetTween) { -it / 5 }) togetherWith
                                    (fadeOut(FastTween) + slideOutHorizontally(FastOffsetTween) { it / 6 })
                            }
                        },
                        label = "rootNav"
                    ) { r ->
                        when (r) {
                            Route.Home -> {
                                AppAtmosphere {
                                    Scaffold(
                                        containerColor = Color.Transparent,
                                        bottomBar = {
                                            NavigationBar(
                                                modifier = Modifier
                                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                                    .clip(RoundedCornerShape(22.dp)),
                                                containerColor = AppColors.Surface,
                                                tonalElevation = 0.dp
                                            ) {
                                                NavigationBarItem(
                                                    selected = homeTab == HomeTab.Decks,
                                                    onClick = { homeTab = HomeTab.Decks },
                                                    icon = {
                                                        Icon(
                                                            Icons.Outlined.Home,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    label = { Text("首页") },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = AppColors.Teal,
                                                        selectedTextColor = AppColors.Teal,
                                                        indicatorColor = AppColors.TealSoft,
                                                        unselectedIconColor = AppColors.InkMuted,
                                                        unselectedTextColor = AppColors.InkMuted
                                                    )
                                                )
                                                NavigationBarItem(
                                                    selected = homeTab == HomeTab.Stats,
                                                    onClick = { homeTab = HomeTab.Stats },
                                                    icon = {
                                                        Icon(
                                                            Icons.Outlined.BarChart,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    label = { Text("统计") },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = AppColors.Teal,
                                                        selectedTextColor = AppColors.Teal,
                                                        indicatorColor = AppColors.TealSoft,
                                                        unselectedIconColor = AppColors.InkMuted,
                                                        unselectedTextColor = AppColors.InkMuted
                                                    )
                                                )
                                            }
                                        }
                                    ) { pad ->
                                        Box(Modifier.padding(pad).fillMaxSize()) {
                                            AnimatedContent(
                                                targetState = homeTab,
                                                transitionSpec = {
                                                    fadeIn(FastTween) togetherWith fadeOut(FastTween)
                                                },
                                                label = "homeTab"
                                            ) { tab ->
                                                when (tab) {
                                                    HomeTab.Decks -> DeckListScreen(
                                                        repo = repo,
                                                        onOpenDeck = { route = Route.Deck(it) },
                                                        onImported = {}
                                                    )
                                                    HomeTab.Stats -> StudyStatsScreen(
                                                        onOpenCalendar = {
                                                            route = Route.StudyCalendar
                                                        },
                                                        embedded = true
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            is Route.Deck -> DeckHomeScreen(
                                repo = repo,
                                packId = r.packId,
                                onBack = { route = Route.Home },
                                onStartQuiz = { route = Route.Quiz(r.packId) }
                            )
                            is Route.Quiz -> QuizScreen(
                                vm = quizVm,
                                packId = r.packId,
                                onBack = { route = Route.Deck(r.packId) }
                            )
                            Route.StudyCalendar -> StudyCalendarScreen(
                                onBack = {
                                    homeTab = HomeTab.Stats
                                    route = Route.Home
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
