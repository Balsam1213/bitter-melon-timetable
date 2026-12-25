package com.balsam.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clipToBounds
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.balsam.timetable.data.importer.ParsedEntry
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.balsam.timetable.Graph
import com.balsam.timetable.ui.course.CourseEditScreen
import com.balsam.timetable.ui.importflow.ImportScreen
import com.balsam.timetable.ui.onboarding.OnboardingScreen
import com.balsam.timetable.ui.semester.SemesterScreen
import com.balsam.timetable.ui.settings.SettingsScreen
import com.balsam.timetable.ui.slots.TimeSlotsScreen
import com.balsam.timetable.ui.timetable.TimetableScreen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

object Routes {
    const val HOME = "home"
    const val COURSE = "course?courseId={courseId}"
    const val COURSES = "courses"
    const val SLOTS = "slots"
    const val SEMESTERS = "semesters"
    const val SETTINGS = "settings"
    const val HOLIDAYS = "holidays"
    const val IMPORT = "import?fresh={fresh}"
    const val WEB_IMPORT = "webimport"
    const val RESTORE = "restore"
    const val ONBOARDING = "onboarding"

    fun course(courseId: Long = -1L) = "course?courseId=$courseId"
}

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    // 起始路由：新装用户（未完成首启向导且还没有任何学期）先进引导，其余直接进课表。
    // 只判定一次；中途从引导返回/杀进程重启都会因为「已有学期或已标记」自然落回 HOME。
    var start by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // DataStore 读与 Room 首发射并行：串行会把两者之和算进首帧等待
        coroutineScope {
            val settingsDeferred = async { Graph.settingsRepository.onboardingDone() }
            val semestersDeferred = async { Graph.repository.semesters().first().isEmpty() }
            val goOnboarding = !settingsDeferred.await() && semestersDeferred.await()
            start = if (goOnboarding) Routes.ONBOARDING else Routes.HOME
        }
    }
    val currentStart = start
    if (currentStart == null) {
        // DataStore 首读只有几毫秒，首帧空白可接受（主题同样异步加载）
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {}
        return
    }
    val active by nav.currentBackStackEntryAsState()
    val tabs = tabRoutes
    val route = active?.destination?.route
    val selected = if (active?.arguments?.getBoolean("fresh") == true || route == null) -1 else tabs.indexOf(route)
    GlassRoot(selected, { index -> nav.openTab(index) }) {
        // Keep the graph builder independent of selected tab. Recomposition must not replace the graph.
        TimetableDestinations(nav, currentStart)
    }
}

private val tabRoutes = listOf(Routes.HOME, Routes.SEMESTERS, Routes.IMPORT, Routes.SETTINGS)

private fun NavBackStackEntry.tabIndex(): Int =
    if (arguments?.getBoolean("fresh") == true) -1 else tabRoutes.indexOf(destination.route)

internal fun tabSlideDirection(from: Int, to: Int): Int =
    if (from < 0 || to < 0 || from == to) 0 else if (to > from) 1 else -1

private fun NavHostController.openTab(index: Int) {
    val target = tabRoutes[index]
    val entry = currentBackStackEntry
    if (entry?.destination?.route == target && entry.arguments?.getBoolean("fresh") != true) return
    if (target == Routes.HOME && popBackStack(Routes.HOME, inclusive = false, saveState = true)) return
    navigate(if (target == Routes.IMPORT) "import?fresh=false" else target) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        // HOME anchors saved tab stacks; restoring its state can reopen the tab we just left.
        restoreState = target != Routes.HOME
    }
}

@Composable
private fun TimetableDestinations(nav: NavHostController, currentStart: String) {
    val entering = with(LocalDensity.current) { 30.dp.roundToPx() }
    val leaving = with(LocalDensity.current) { 26.dp.roundToPx() }
    NavHost(navController = nav, startDestination = currentStart,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clipToBounds(),
        enterTransition = {
            val dir = tabSlideDirection(initialState.tabIndex(), targetState.tabIndex())
            pageEnter(dir, entering, TAB_TRANSITION_MS)
        },
        exitTransition = {
            val dir = tabSlideDirection(initialState.tabIndex(), targetState.tabIndex())
            pageExit(dir, leaving, TAB_TRANSITION_MS)
        },
    ) {
        composable(Routes.HOME) {
            TimetableScreen(
                onOpenImport = { nav.openTab(2) },
                onOpenSlots = { nav.navigate(Routes.SLOTS) },
                onOpenSemesters = { nav.openTab(1) },
                onOpenSettings = { nav.openTab(3) },
                onOpenCourseList = { nav.navigate(Routes.COURSES) },
            )
        }
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onFinished = {
                    nav.navigate(Routes.HOME) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                },
                onOpenImport = { nav.navigate(Routes.IMPORT.replace("import?fresh={fresh}", "import?fresh=true")) },
                onOpenWebImport = { nav.navigate(Routes.WEB_IMPORT) },
                onOpenRestore = { nav.navigate(Routes.RESTORE) },
                onOpenCourseEdit = { nav.navigate(Routes.course()) },
            )
        }
        composable(Routes.COURSES) {
            com.balsam.timetable.ui.course.CourseListScreen(onBack = { nav.popBackStack() })
        }
        composable(
            route = Routes.COURSE,
            arguments = listOf(navArgument("courseId") {
                type = NavType.LongType
                defaultValue = -1L
            }),
        ) { entry ->
            CourseEditScreen(
                courseId = entry.arguments?.getLong("courseId") ?: -1L,
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.SLOTS) { TimeSlotsScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.SEMESTERS) {
            com.balsam.timetable.ui.semester.SemesterScreen(
                onBack = { nav.popBackStack() },
                onOpenImport = { nav.navigate(Routes.IMPORT.replace("import?fresh={fresh}", "import?fresh=true")) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onOpenImport = { nav.openTab(2) },
                onOpenHolidays = { nav.navigate(Routes.HOLIDAYS) },
                onOpenRestore = { nav.navigate(Routes.RESTORE) },
            )
        }
        composable(Routes.RESTORE) {
            com.balsam.timetable.ui.restore.RestoreScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.HOLIDAYS) {
            com.balsam.timetable.ui.holidays.HolidayCalendarScreen(
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.WEB_IMPORT) {
            com.balsam.timetable.ui.webimport.WebImportScreen(
                onBack = { nav.popBackStack() },
                onParsed = { entries ->
                    val fromImport = nav.previousBackStackEntry?.destination?.route == Routes.IMPORT
                    nav.popBackStack()
                    if (!fromImport) nav.navigate("import?fresh=true")
                    nav.currentBackStackEntry?.savedStateHandle?.set("import_handoff", entries)
                },
            )
        }
        composable(
            route = Routes.IMPORT,
            arguments = listOf(navArgument("fresh") {
                type = NavType.BoolType
                defaultValue = false
            }),
        ) { entry ->
            val handoff by entry.savedStateHandle
                .getStateFlow<List<ParsedEntry>?>("import_handoff", null).collectAsStateWithLifecycle()
            ImportScreen(
                freshSemester = entry.arguments?.getBoolean("fresh") ?: false,
                onBack = { nav.popBackStack() },
                onManualAdd = { nav.navigate(Routes.course()) },
                onOpenWebImport = { nav.navigate(Routes.WEB_IMPORT) },
                handoff = handoff,
                consumeHandoff = { entry.savedStateHandle["import_handoff"] = null },
            )
        }
    }
}
