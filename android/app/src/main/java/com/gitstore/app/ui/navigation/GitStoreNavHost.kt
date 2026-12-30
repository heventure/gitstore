package com.gitstore.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gitstore.app.AppContainer
import com.gitstore.app.domain.model.RankingType
import com.gitstore.app.ui.detail.AppDetailScreen
import com.gitstore.app.ui.detail.AppDetailViewModel
import com.gitstore.app.ui.discover.DiscoverScreen
import com.gitstore.app.ui.discover.DiscoverViewModel
import com.gitstore.app.ui.downloads.DownloadsSettingsScreen
import com.gitstore.app.ui.downloads.DownloadsSettingsViewModel
import com.gitstore.app.ui.rankings.RankingsScreen
import com.gitstore.app.ui.rankings.RankingsViewModel
import com.gitstore.app.ui.search.SearchScreen
import com.gitstore.app.ui.search.SearchViewModel
import com.gitstore.app.ui.singleViewModelFactory

sealed class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    data object Discover : TopLevelDestination("discover", "发现", Icons.Rounded.Explore)
    data object Rankings : TopLevelDestination("rankings", "榜单", Icons.Rounded.Leaderboard)
    data object Search : TopLevelDestination("search", "搜索", Icons.Rounded.Search)
    data object Downloads : TopLevelDestination("downloads", "下载与设置", Icons.Rounded.Download)

    companion object {
        val all = listOf(Discover, Rankings, Search, Downloads)
    }
}

private object Routes {
    const val DETAIL = "detail/{owner}/{repo}"
    fun detail(owner: String, repo: String): String =
        "detail/${Uri.encode(owner)}/${Uri.encode(repo)}"
}

@Composable
fun GitStoreNavHost(
    container: AppContainer,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var pendingRankingType by remember { mutableStateOf<RankingType?>(null) }
    var pendingRankingCategory by remember { mutableStateOf<String?>(null) }
    var pendingSearchAuthor by remember { mutableStateOf<String?>(null) }

    val showBottomBar = TopLevelDestination.all.any { it.route == currentRoute }

    fun navigateToTopLevel(destination: TopLevelDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToDetail(owner: String, repo: String) {
        navController.navigate(Routes.detail(owner, repo))
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.all.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTopLevel(dest) },
                            icon = {
                                Icon(
                                    imageVector = dest.icon,
                                    contentDescription = dest.label,
                                )
                            },
                            label = { Text(dest.label) },
                            alwaysShowLabel = true,
                        )
                    }
                }
            }
        },
    ) { outerPadding ->
        Box(modifier = Modifier.padding(bottom = outerPadding.calculateBottomPadding())) {
            NavHost(
                navController = navController,
                startDestination = TopLevelDestination.Discover.route,
            ) {
                composable(TopLevelDestination.Discover.route) {
                    val vm: DiscoverViewModel = viewModel(
                        factory = singleViewModelFactory { DiscoverViewModel(container.repository) }
                    )
                    DiscoverScreen(
                        viewModel = vm,
                        onOpenSearch = { navigateToTopLevel(TopLevelDestination.Search) },
                        onOpenCategory = { categoryId ->
                            pendingRankingType = RankingType.TOP_STARS
                            pendingRankingCategory = categoryId
                            navigateToTopLevel(TopLevelDestination.Rankings)
                        },
                        onOpenRankingType = { type ->
                            pendingRankingType = type
                            pendingRankingCategory = ""
                            navigateToTopLevel(TopLevelDestination.Rankings)
                        },
                        onOpenAppDetail = ::navigateToDetail,
                    )
                }

                composable(TopLevelDestination.Rankings.route) {
                    val vm: RankingsViewModel = viewModel(
                        factory = singleViewModelFactory { RankingsViewModel(container.repository) }
                    )
                    RankingsScreen(
                        viewModel = vm,
                        initialType = pendingRankingType,
                        initialCategory = pendingRankingCategory,
                        onFilterConsumed = {
                            pendingRankingType = null
                            pendingRankingCategory = null
                        },
                        onOpenAppDetail = ::navigateToDetail,
                    )
                }

                composable(TopLevelDestination.Search.route) {
                    val vm: SearchViewModel = viewModel(
                        factory = singleViewModelFactory {
                            SearchViewModel(container.repository, container.preferencesStore)
                        }
                    )
                    SearchScreen(
                        viewModel = vm,
                        initialAuthor = pendingSearchAuthor,
                        onAuthorConsumed = { pendingSearchAuthor = null },
                        onOpenAppDetail = ::navigateToDetail,
                    )
                }

                composable(TopLevelDestination.Downloads.route) {
                    val vm: DownloadsSettingsViewModel = viewModel(
                        factory = singleViewModelFactory {
                            DownloadsSettingsViewModel(
                                repository = container.repository,
                                preferencesStore = container.preferencesStore,
                                downloadManager = container.downloadManager,
                                deviceAbis = container.deviceAbis,
                            )
                        }
                    )
                    DownloadsSettingsScreen(viewModel = vm)
                }

                composable(
                    route = Routes.DETAIL,
                    arguments = listOf(
                        navArgument("owner") { type = NavType.StringType },
                        navArgument("repo") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val owner = Uri.decode(entry.arguments?.getString("owner").orEmpty())
                    val repo = Uri.decode(entry.arguments?.getString("repo").orEmpty())
                    val vm: AppDetailViewModel = viewModel(
                        key = "detail_${owner}_$repo",
                        factory = singleViewModelFactory {
                            AppDetailViewModel(
                                owner = owner,
                                repo = repo,
                                repository = container.repository,
                                downloadManager = container.downloadManager,
                                deviceAbis = container.deviceAbis,
                            )
                        },
                    )
                    AppDetailScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenAuthorSearch = { author ->
                            pendingSearchAuthor = author
                            navigateToTopLevel(TopLevelDestination.Search)
                        },
                    )
                }
            }
        }
    }
}
