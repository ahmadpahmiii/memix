package app.memix

import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.component.BottomNav
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.NavDestination
import app.memix.core.designsystem.component.Scrim
import app.memix.core.designsystem.component.coveredByModal
import app.memix.core.domain.HiddenToolsUseCase
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.SwitchableTool
import app.memix.core.domain.account.SignInStep
import app.memix.core.domain.ads.PrepareInterstitialUseCase
import app.memix.core.domain.chat.StartChatStoryUseCase
import app.memix.core.domain.consent.AskTrackingPermissionUseCase
import app.memix.core.domain.consent.SetConsentFormAllowedUseCase
import app.memix.core.domain.consent.StartConsentUseCase
import app.memix.core.domain.hub.HubOpenUseCase
import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.photo.PhotoExportState
import app.memix.core.domain.sound.PickedSound
import app.memix.core.domain.sound.StartingSound
import app.memix.core.domain.template.PictureSearchPage
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.domain.video.ExportJobState
import app.memix.core.domain.video.ExportVideoUseCase
import app.memix.core.domain.video.RecoverUnfinishedExportUseCase
import app.memix.core.model.credits.CreditSection
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.ProjectType
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.scene.ImageToolRenderer
import app.memix.core.ui.scene.SavedPictureSource
import app.memix.core.ui.scene.SceneCaptions
import app.memix.core.ui.scene.SceneImageSource
import app.memix.debug.DebugComponentCatalog
import app.memix.debug.openDebugEditorProject
import app.memix.engine.video.CaptionStandIn
import app.memix.engine.video.TemplatePreviewSurface
import app.memix.engine.video.VideoPreviewSurface
import app.memix.engine.video.VideoResultSurface
import app.memix.engine.video.camera.CameraView
import app.memix.feature.account.AccountScreen
import app.memix.feature.account.AccountViewModel
import app.memix.feature.account.ProfileIntent
import app.memix.feature.account.ProfileScreen
import app.memix.feature.account.ProfileViewModel
import app.memix.feature.account.SignInScreen
import app.memix.feature.account.SignInViewModel
import app.memix.feature.camera.CameraAccess
import app.memix.feature.camera.CameraPermissions
import app.memix.feature.camera.CameraScreen
import app.memix.feature.camera.CameraStage
import app.memix.feature.camera.CameraViewModel
import app.memix.feature.credits.CreditsIndexScreen
import app.memix.feature.credits.CreditsListScreen
import app.memix.feature.credits.CreditsListViewModel
import app.memix.feature.credits.LicenseTextScreen
import app.memix.feature.credits.LicenseTextViewModel
import app.memix.feature.credits.NoticeListIntent
import app.memix.feature.credits.NoticeListScreen
import app.memix.feature.credits.NoticeListViewModel
import app.memix.feature.drafts.DraftsIntent
import app.memix.feature.drafts.DraftsScreen
import app.memix.feature.drafts.DraftsSheets
import app.memix.feature.drafts.DraftsToastHost
import app.memix.feature.drafts.DraftsUiState
import app.memix.feature.drafts.DraftsViewModel
import app.memix.feature.drafts.HomeDraftsSection
import app.memix.feature.export.ExportExit
import app.memix.feature.export.ExportIntent
import app.memix.feature.export.ExportPhase
import app.memix.feature.export.ExportScreen
import app.memix.feature.export.ExportViewModel
import app.memix.feature.export.LastExportStoppedToast
import app.memix.feature.export.PhotoExportedIntent
import app.memix.feature.export.PhotoExportedScreen
import app.memix.feature.export.PhotoExportedViewModel
import app.memix.feature.export.ThumbnailExit
import app.memix.feature.export.ThumbnailIntent
import app.memix.feature.export.ThumbnailScreen
import app.memix.feature.export.ThumbnailViewModel
import app.memix.feature.home.AboutIntent
import app.memix.feature.home.AboutSheet
import app.memix.feature.home.AboutUiState
import app.memix.feature.home.AboutViewModel
import app.memix.feature.home.HomeScreen
import app.memix.feature.home.HomeViewModel
import app.memix.feature.home.UpdateGateIntent
import app.memix.feature.home.UpdateGateViewModel
import app.memix.feature.home.UpdateRequiredScreen
import app.memix.feature.hub.HomeHubViewModel
import app.memix.feature.hub.HubAction
import app.memix.feature.hub.HubActions
import app.memix.feature.hub.HubEvent
import app.memix.feature.hub.HubFeedScreen
import app.memix.feature.hub.HubFeedViewModel
import app.memix.feature.hub.HubPostScreen
import app.memix.feature.hub.HubPostViewModel
import app.memix.feature.hub.HubSheets
import app.memix.feature.hub.HubToastHost
import app.memix.feature.hub.MemesFromPeopleSection
import app.memix.feature.hub.MyHubScreen
import app.memix.feature.hub.MyHubViewModel
import app.memix.feature.hub.PostToHubScreen
import app.memix.feature.hub.PostToHubViewModel
import app.memix.feature.mediaimport.ImportIntent
import app.memix.feature.mediaimport.ImportUiState
import app.memix.feature.onboarding.RegionSheet
import app.memix.feature.onboarding.RegionSheetIntent
import app.memix.feature.onboarding.RegionSheetViewModel
import app.memix.feature.photoeditor.LayerKind
import app.memix.feature.photoeditor.PhotoEditorIntent
import app.memix.feature.photoeditor.PhotoEditorScreen
import app.memix.feature.photoeditor.PhotoEditorViewModel
import app.memix.feature.sounds.HomeSoundsToasts
import app.memix.feature.sounds.MySoundImportSheet
import app.memix.feature.sounds.MySoundPickers
import app.memix.feature.sounds.PlaybackClock
import app.memix.feature.sounds.SoundDetailsSheet
import app.memix.feature.sounds.SoundPickerSheet
import app.memix.feature.sounds.SoundsIntent
import app.memix.feature.sounds.SoundsScreen
import app.memix.feature.sounds.SoundsTab
import app.memix.feature.sounds.SoundsTabExit
import app.memix.feature.sounds.SoundsUiState
import app.memix.feature.sounds.SoundsViewModel
import app.memix.feature.sounds.TrendingSoundsSection
import app.memix.feature.sounds.showsSheet
import app.memix.feature.stickerpack.StickerPackIntent
import app.memix.feature.stickerpack.StickerPackScreen
import app.memix.feature.stickerpack.StickerPackViewModel
import app.memix.feature.templates.BrowseIntent
import app.memix.feature.templates.BrowseScreen
import app.memix.feature.templates.BrowseViewModel
import app.memix.feature.templates.HomeTemplatesViewModel
import app.memix.feature.templates.ShareTemplateScreen
import app.memix.feature.templates.ShareTemplateViewModel
import app.memix.feature.templates.TemplateIntent
import app.memix.feature.templates.TemplateScreen
import app.memix.feature.templates.TemplateViewModel
import app.memix.feature.templates.TemplatesEvent
import app.memix.feature.templates.TemplatesScreen
import app.memix.feature.templates.TemplatesViewModel
import app.memix.feature.templates.TrendingTemplatesSection
import app.memix.feature.videoeditor.MicrophoneHooks
import app.memix.feature.videoeditor.StageContent
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.VideoEditorScreen
import app.memix.feature.videoeditor.VideoEditorViewModel
import app.memix.platform.services.DocumentKind
import app.memix.platform.services.KeepScreenOn
import app.memix.platform.services.KeepScreenOnWhileWorking
import app.memix.platform.services.LockPortraitOnPhones
import app.memix.platform.services.PickerMedia
import app.memix.platform.services.SwipeBackLock
import app.memix.platform.services.WebPage
import app.memix.platform.services.WebPageControl
import app.memix.platform.services.WebPageEvent
import app.memix.platform.services.rememberCameraAccess
import app.memix.platform.services.rememberDocumentPickerLauncher
import app.memix.platform.services.rememberFreeUpSpaceLauncher
import app.memix.platform.services.rememberMediaPickerLauncher
import app.memix.platform.services.rememberMicrophoneAccess
import app.memix.platform.services.rememberNotificationPermissionRequest
import app.memix.platform.services.rememberOpenAppSettings
import app.memix.platform.services.rememberWhatsAppPackLauncher
import coil3.compose.setSingletonImageLoaderFactory
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import memix.composeapp.generated.resources.Res
import memix.composeapp.generated.resources.nav_create
import memix.composeapp.generated.resources.nav_drafts
import memix.composeapp.generated.resources.nav_home
import memix.composeapp.generated.resources.nav_memes
import memix.composeapp.generated.resources.nav_sounds
import memix.composeapp.generated.resources.nav_templates
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val DEBUG_TEMPLATES_LIST = "list"

/** The play state of a result player that isn't open yet. */
private val NotPlaying: StateFlow<Boolean> = MutableStateFlow(false)

private val tabRoutes = listOf(HomeRoute, TemplatesRoute, SoundsRoute, HubRoute, DraftsRoute)

/**
 * The app's root. [isDebugBuild] unlocks the component catalog (long-press on the Home wordmark).
 * [debugEditorProject] (debug and benchmark builds, from an adb extra) opens one of the hand-check projects in the
 * video editor once, at start. [debugTemplates] (same builds, `memix.openTemplates`): `list` opens the Templates tab, any other value
 * opens that template's screen. [sharedMedia] came from another app's share sheet (L-13); [onSharedMediaTaken] once the app has it.
 */
@Composable
fun App(
    isDebugBuild: Boolean,
    debugEditorProject: String? = null,
    debugTemplates: String? = null,
    sharedMedia: SharedMedia? = null,
    onSharedMediaTaken: () -> Unit = {},
) {
    // Template posters are fetched and kept on the phone by one image loader (P4-05a).
    setSingletonImageLoaderFactory { context -> memixImageLoader(context) }
    // Each time the app comes to the front: fresh Remote Config values, and whether they ask for a newer version (P6-17).
    val updateGate = koinViewModel<UpdateGateViewModel>()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { updateGate.onIntent(UpdateGateIntent.AppStarted) }
    val requiredUpdate = updateGate.state.collectAsStateWithLifecycle().value.storePage
    // Consent first (P5-01): Home is already on screen; the check, Google's form where required, the ad SDK and the analytics switch start here.
    val startConsent = koinInject<StartConsentUseCase>()
    LaunchedEffect(Unit) { startConsent() }
    // The clipboard copies of earlier runs go at the start (spec P2-08 → Copy).
    val exportPhoto = koinInject<ExportPhotoUseCase>()
    LaunchedEffect(Unit) { exportPhoto.deleteOldCopies() }
    MemixTheme {
        val navController = rememberNavController()
        val logger = koinInject<Logger>()
        var createSheetOpen by rememberSaveable { mutableStateOf(false) }
        // The one photo another app shared, while the Create sheet asks which meme to make with it (L-13). It stays until the sheet opens
        // for something else, so the sheet's rows don't change while it slides away.
        var sharedPhoto by rememberSaveable { mutableStateOf<String?>(null) }
        val openCreateSheet = {
            sharedPhoto = null
            createSheetOpen = true
        }
        // A clip from the camera (L-64) on its way back to the editor under it.
        var cameraClip by rememberSaveable { mutableStateOf<String?>(null) }
        // Monotonic serial for failed opens plus pending delivery to MainShell (spec P1-14 → States, BUG-006, EXP-07):
        // keeping the serial monotonic ensures repeat failures are never ignored as duplicates, while clearing pending
        // state after delivery prevents a stale toast after process death.
        var nextEditorCouldntOpenSerial by rememberSaveable { mutableStateOf(0L) }
        var editorCouldntOpenCount by rememberSaveable { mutableStateOf(0L) }
        var editorCouldntOpenIsTemplate by rememberSaveable { mutableStateOf(false) }
        val reportCouldntOpen: (Boolean) -> Unit = { isTemplate ->
            nextEditorCouldntOpenSerial += 1L
            editorCouldntOpenIsTemplate = isTemplate
            editorCouldntOpenCount = nextEditorCouldntOpenSerial
        }
        // Registered here, outside the navigation, so a picker result after Android restarted the app still lands.
        val videoMemeImport = rememberVideoMemeImport(
            closeCreateSheet = { createSheetOpen = false },
            openEditor = { projectId, startingSound -> navController.navigate(VideoEditorRoute(projectId, startingSound = startingSound.name)) },
        )
        val photoMemeImport = rememberPhotoMemeImport(
            closeCreateSheet = { createSheetOpen = false },
            openEditor = { projectId -> navController.navigate(PhotoEditorRoute(projectId)) },
        )
        // A share waits for a running export, and for an ended one whose screen comes back (ReopenRunningExport).
        val export = koinInject<ExportVideoUseCase>()
        val exportIdle by remember(export) { export.state.map(ExportJobState::isOver).distinctUntilChanged() }.collectAsStateWithLifecycle(false)
        val waitingShare = sharedMedia.takeIf { exportIdle }
        // A photo being saved ends first, and its result screen shows it.
        val photoResultDue by remember(exportPhoto) { exportPhoto.state.map { it is PhotoExportState.Running || it is PhotoExportState.Saved }.distinctUntilChanged() }.collectAsStateWithLifecycle(true)
        ReceiveSharedMedia(navController, sharedMedia, exportIdle && requiredUpdate == null, imports = listOf(videoMemeImport, photoMemeImport)) { shared ->
            sharedPhoto = shared.uris.first().takeIf { shared.isOnePhoto }
            createSheetOpen = shared.isOnePhoto
            if (!shared.isOnePhoto) videoMemeImport.startWithShared(shared.uris.map(MediaOrigin::GalleryUri), fromCreateSheet = false)
            onSharedMediaTaken()
        }
        if (debugEditorProject != null) {
            LaunchedEffect(debugEditorProject) {
                val editor = openDebugEditorProject(debugEditorProject) ?: return@LaunchedEffect
                when (editor.type) {
                    ProjectType.VIDEO -> navController.navigate(VideoEditorRoute(editor.projectId))
                    ProjectType.PHOTO -> navController.navigate(PhotoEditorRoute(editor.projectId, editor.blank))
                }
            }
        }
        if (debugTemplates != null && debugTemplates != DEBUG_TEMPLATES_LIST) {
            LaunchedEffect(debugTemplates) { navController.navigate(TemplateRoute(debugTemplates)) }
        }
        val reduceMotion = MemixTheme.reduceMotion
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController,
                startDestination = MainRoute,
                modifier = Modifier.fillMaxSize().background(MemixColors.canvas),
                // Only full screens (editors, catalog) slide; see fullScreen().
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None },
            ) {
                composable<MainRoute> {
                    // In the place of the tabs only: an open editor or a running export is never interrupted.
                    if (requiredUpdate != null) UpdateRequiredScreen(requiredUpdate) else MainShell(
                        isDebugBuild = isDebugBuild,
                        createSheetOpen = createSheetOpen,
                        onCreateSheetOpenChange = { open -> if (open) openCreateSheet() else createSheetOpen = false },
                        sharedPhoto = sharedPhoto?.let(MediaOrigin::GalleryUri),
                        videoMemeImport = videoMemeImport,
                        photoMemeImport = photoMemeImport,
                        onOpenCamera = { navController.navigate(CameraRoute(forEditor = false)) { launchSingleTop = true } },
                        onOpenBlankCanvas = { navController.navigate(PhotoEditorRoute(Uuid.random().toString(), blank = true)) },
                        onOpenChatStory = { projectId -> navController.navigate(VideoEditorRoute(projectId, asChat = true)) { launchSingleTop = true } },
                        onOpenCatalog = { navController.navigate(CatalogRoute) },
                        openTemplatesTab = debugTemplates == DEBUG_TEMPLATES_LIST,
                        onOpenTemplate = { templateId -> navController.navigate(TemplateRoute(templateId)) },
                        onShareAsTemplate = { projectId -> navController.navigate(ShareTemplateRoute(projectId)) },
                        onPostToHub = { projectId -> navController.navigate(PostToHubRoute(projectId)) },
                        onOpenHubEditor = { projectId -> navController.navigate(PhotoEditorRoute(projectId)) },
                        onOpenHubPost = { postId -> navController.navigate(HubPostRoute(postId)) { launchSingleTop = true } },
                        onOpenMyMemes = { navController.navigate(MyHubRoute) { launchSingleTop = true } },
                        onBrowse = { words -> navController.navigate(BrowseRoute(words)) { launchSingleTop = true } },
                        onOpenNewDraft = { projectId, type -> navController.navigate(editorRouteOf(projectId, type)) },
                        onCouldntOpenTemplate = { reportCouldntOpen(true) },
                        onCouldntOpenChatStory = { reportCouldntOpen(false) },
                        onOpenCredits = { navController.navigate(CreditsRoute) },
                        onOpenAccount = { navController.navigate(AccountRoute) { launchSingleTop = true } },
                        onOpenDraft = { draftId, type ->
                            // Start of the PRD's "open an editor" time; the engine logs "Preview opened" under the same tag.
                            logger.debug(OPEN_TIMING_TAG, "Draft opened from the drafts list")
                            when (type) {
                                ProjectType.VIDEO -> navController.navigate(VideoEditorRoute(draftId))
                                ProjectType.PHOTO -> navController.navigate(PhotoEditorRoute(draftId))
                            }
                        },
                        editorCouldntOpenCount = editorCouldntOpenCount,
                        editorCouldntOpenIsTemplate = editorCouldntOpenIsTemplate,
                        onEditorCouldntOpenShown = { editorCouldntOpenCount = 0L },
                    )
                }
                fullScreen<VideoEditorRoute>(reduceMotion) { entry ->
                    val route = entry.toRoute<VideoEditorRoute>()
                    VideoEditorDestination(
                        route.projectId,
                        route.madeFromPhoto,
                        StartingSound.valueOf(route.startingSound),
                        route.fromTemplate,
                        route.asChat,
                        closeFor = waitingShare,
                        onClose = { navController.popBackStack() },
                        onCouldntOpen = { reportCouldntOpen(route.fromTemplate) },
                        onOpenExport = { navController.navigate(ExportRoute) },
                        onOpenCamera = { navController.navigate(CameraRoute(forEditor = true)) { launchSingleTop = true } },
                        cameraClip = cameraClip,
                        onCameraClipTaken = { cameraClip = null },
                    )
                }
                fullScreen<CameraRoute>(reduceMotion) { entry ->
                    val forEditor = entry.toRoute<CameraRoute>().forEditor
                    CameraDestination(
                        onUse = { location ->
                            // A second tap while the screen slides away does nothing.
                            if (navController.currentDestination?.hasRoute(CameraRoute::class) == true) {
                                navController.popBackStack()
                                if (forEditor) cameraClip = location else videoMemeImport.startWithShared(listOf(MediaOrigin.GalleryUri(location)), fromCreateSheet = false)
                            }
                        },
                        onClose = { navController.popBackStack() },
                    )
                }
                fullScreen<TemplateRoute>(reduceMotion) { entry ->
                    TemplateDestination(
                        entry.toRoute<TemplateRoute>().templateId,
                        reduceMotion,
                        onClose = { navController.popBackStack() },
                        // The editor replaces the template screen, so Back from the editor goes to the list (spec P4-05 → Open in editor).
                        onOpenEditor = { projectId, type ->
                            navController.navigate(editorRouteOf(projectId, type)) { popUpTo<TemplateRoute> { inclusive = true } }
                        },
                    )
                }
                fullScreen<BrowseRoute>(reduceMotion) { entry ->
                    BrowseDestination(
                        entry.toRoute<BrowseRoute>().words,
                        onClose = { navController.popBackStack() },
                        // The editor takes the page's place, like a template's; the page's memory is free again while you edit.
                        onOpenEditor = { projectId -> navController.navigate(PhotoEditorRoute(projectId)) { popUpTo<BrowseRoute> { inclusive = true } } },
                    )
                }
                fullScreen<ShareTemplateRoute>(reduceMotion) { entry ->
                    ShareTemplateDestination(entry.toRoute<ShareTemplateRoute>().projectId, onClose = { navController.popBackStack() })
                }
                fullScreen<HubPostRoute>(reduceMotion) { entry ->
                    HubPostDestination(
                        entry.toRoute<HubPostRoute>().postId,
                        onOpenPost = { postId -> navController.navigate(HubPostRoute(postId)) },
                        onOpenMine = { navController.navigate(MyHubRoute) { launchSingleTop = true } },
                        onOpenEditor = { projectId -> navController.navigate(PhotoEditorRoute(projectId)) },
                        onMakeMeme = {
                            navController.popBackStack<MainRoute>(inclusive = false)
                            openCreateSheet()
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
                fullScreen<PostToHubRoute>(reduceMotion) { entry ->
                    SignedIn(onClose = { navController.popBackStack() }) {
                        val viewModel = koinViewModel<PostToHubViewModel> { parametersOf(entry.toRoute<PostToHubRoute>().projectId) }
                        PostToHubScreen(
                            viewModel.state.collectAsStateWithLifecycle().value,
                            viewModel::onIntent,
                            // Back from My memes is where the meme was posted from, not the sent form.
                            onOpenMine = { navController.navigate(MyHubRoute) { popUpTo<PostToHubRoute> { inclusive = true } } },
                            onClose = { navController.popBackStack() },
                        )
                    }
                }
                fullScreen<MyHubRoute>(reduceMotion) {
                    val viewModel = koinViewModel<MyHubViewModel>()
                    MyHubScreen(
                        viewModel.state.collectAsStateWithLifecycle().value,
                        viewModel::onIntent,
                        onOpenPost = { postId -> navController.navigate(HubPostRoute(postId)) },
                        onOpenProfile = { navController.navigate(ProfileRoute) { launchSingleTop = true } },
                        onBack = { navController.popBackStack() },
                    )
                }
                fullScreen<ExportRoute>(reduceMotion) {
                    ExportDestination(
                        closeFor = sharedMedia,
                        onExit = { exit ->
                            navController.leaveExport(exit)
                            // No room for a copy: a new meme from Home instead (L-26).
                            if (exit is ExportExit.Another && exit.project == null) openCreateSheet()
                        },
                        onShareAsTemplate = { projectId -> navController.navigate(ShareTemplateRoute(projectId)) },
                        onPostToHub = { projectId -> navController.navigate(PostToHubRoute(projectId)) },
                        onMakeThumbnail = { navController.navigate(ThumbnailRoute) { launchSingleTop = true } },
                    )
                }
                fullScreen<ThumbnailRoute>(reduceMotion) {
                    ThumbnailDestination(
                        onExit = { exit ->
                            when (exit) {
                                ThumbnailExit.Back -> navController.popBackStack()
                                // The editor takes the thumbnail screen's place, so closing it is back at the finished video.
                                is ThumbnailExit.Editor -> navController.navigate(PhotoEditorRoute(exit.projectId)) { popUpTo<ThumbnailRoute> { inclusive = true } }
                            }
                        },
                    )
                }
                fullScreen<PhotoEditorRoute>(reduceMotion) { entry ->
                    val route = entry.toRoute<PhotoEditorRoute>()
                    PhotoEditorDestination(
                        route.projectId,
                        route.blank,
                        closeFor = waitingShare.takeUnless { photoResultDue },
                        onClose = { navController.popBackStack() },
                        onCouldntOpen = { reportCouldntOpen(route.fromTemplate) },
                        // The video editor takes the place of this editor and of what is under it, so Close there goes Home; the photo draft stays on Drafts (spec P2-10 → Entry and exit).
                        onOpenVideoMeme = { videoProjectId ->
                            navController.navigate(VideoEditorRoute(videoProjectId, madeFromPhoto = true)) {
                                // A thumbnail's photo editor (L-42) stands over a video editor; never two of those at once.
                                popUpTo<MainRoute>()
                            }
                        },
                        // A restored back stack may already show the Exported screen; never a second one on top.
                        onOpenExported = {
                            if (navController.currentDestination?.hasRoute(PhotoExportedRoute::class) != true) navController.navigate(PhotoExportedRoute)
                        },
                        onOpenStickerPacks = { hasImage ->
                            if (navController.currentDestination?.hasRoute(StickerPacksRoute::class) != true) navController.navigate(StickerPacksRoute(hasImage))
                        },
                        // "Remove background" or "Add photo" from the packs screen's need-3-stickers state comes back through the editor's saved state.
                        packsEmptyAction = entry.savedStateHandle.getStateFlow(PACKS_EMPTY_ACTION_KEY, false),
                        onPacksEmptyActionHandled = { entry.savedStateHandle[PACKS_EMPTY_ACTION_KEY] = false },
                    )
                }
                fullScreen<StickerPacksRoute>(reduceMotion) { entry ->
                    StickerPacksDestination(
                        hasImage = entry.toRoute<StickerPacksRoute>().hasImage,
                        onClose = { navController.popBackStack() },
                        onEmptyAction = {
                            navController.previousBackStackEntry?.savedStateHandle?.set(PACKS_EMPTY_ACTION_KEY, true)
                            navController.popBackStack()
                        },
                    )
                }
                fullScreen<PhotoExportedRoute>(reduceMotion) {
                    PhotoExportedDestination(
                        closeFor = sharedMedia,
                        onExit = { exit ->
                            navController.leaveExport(exit)
                            // No room for a copy: a new meme from Home instead (L-26).
                            if (exit is ExportExit.Another && exit.project == null) openCreateSheet()
                        },
                        onShareAsTemplate = { projectId -> navController.navigate(ShareTemplateRoute(projectId)) },
                        onPostToHub = { projectId -> navController.navigate(PostToHubRoute(projectId)) },
                    )
                }
                fullScreen<AccountRoute>(reduceMotion) {
                    AccountDestination(onOpenProfile = { navController.navigate(ProfileRoute) { launchSingleTop = true } }, onClose = { navController.popBackStack() })
                }
                fullScreen<ProfileRoute>(reduceMotion) {
                    val close = { navController.popBackStack() }
                    SignedIn(onClose = { close() }, needsUsername = false) { ProfileDestination(onSaved = { close() }, onClose = { close() }) }
                }
                fullScreen<CreditsRoute>(reduceMotion) {
                    CreditsIndexScreen(
                        onOpenSection = { section -> navController.navigate(CreditsListRoute(section.name)) },
                        onOpenNotices = { kind -> navController.navigate(NoticesRoute(kind.name)) },
                        onBack = { navController.popBackStack() },
                    )
                }
                fullScreen<CreditsListRoute>(reduceMotion) { entry ->
                    CreditsListDestination(enumValueOf<CreditSection>(entry.toRoute<CreditsListRoute>().section), onBack = { navController.popBackStack() })
                }
                fullScreen<NoticesRoute>(reduceMotion) { entry ->
                    NoticeListDestination(
                        enumValueOf<NoticeKind>(entry.toRoute<NoticesRoute>().kind),
                        onOpen = { kind, id -> navController.navigate(LicenseTextRoute(kind.name, id)) },
                        onBack = { navController.popBackStack() },
                    )
                }
                fullScreen<LicenseTextRoute>(reduceMotion) { entry ->
                    val route = entry.toRoute<LicenseTextRoute>()
                    val viewModel = koinViewModel<LicenseTextViewModel> { parametersOf(enumValueOf<NoticeKind>(route.kind), route.id) }
                    LicenseTextScreen(viewModel.state.collectAsStateWithLifecycle().value, onBack = { navController.popBackStack() })
                }
                if (isDebugBuild) {
                    fullScreen<CatalogRoute>(reduceMotion) { DebugComponentCatalog(onClose = { navController.popBackStack() }) }
                }
            }
            ReopenRunningExport(navController)
            LastExportStoppedNotice(onOpenDraft = { projectId -> navController.navigate(VideoEditorRoute(projectId)) })
        }
    }
}

/**
 * The tabs with the bottom nav, plus the sheets that open over them (Create, import). They live inside this one
 * destination, so a full screen pushed from here (the editor after an import) slides in over the sheets instead of
 * the sheets sliding away first (spec P1-02 → Motion).
 */
@Composable
private fun MainShell(
    isDebugBuild: Boolean,
    createSheetOpen: Boolean,
    onCreateSheetOpenChange: (Boolean) -> Unit,
    sharedPhoto: MediaOrigin?,
    videoMemeImport: MemeImport,
    photoMemeImport: MemeImport,
    onOpenCamera: () -> Unit,
    onOpenBlankCanvas: () -> Unit,
    onOpenChatStory: (projectId: String) -> Unit,
    onOpenCatalog: () -> Unit,
    openTemplatesTab: Boolean,
    onOpenTemplate: (templateId: String) -> Unit,
    onBrowse: (words: String) -> Unit,
    onOpenNewDraft: (projectId: String, type: ProjectType) -> Unit,
    onCouldntOpenTemplate: () -> Unit,
    onCouldntOpenChatStory: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenDraft: (draftId: String, type: ProjectType) -> Unit,
    onShareAsTemplate: (draftId: String) -> Unit,
    onPostToHub: (draftId: String) -> Unit,
    onOpenHubPost: (postId: String) -> Unit,
    onOpenHubEditor: (projectId: String) -> Unit,
    onOpenMyMemes: () -> Unit,
    editorCouldntOpenCount: Long,
    editorCouldntOpenIsTemplate: Boolean,
    onEditorCouldntOpenShown: () -> Unit,
) {
    val tabsController = rememberNavController()
    // Debug hook `memix.openTemplates list`.
    if (openTemplatesTab) LaunchedEffect(Unit) { tabsController.navigateToTab(TemplatesRoute) }
    val backStackEntry by tabsController.currentBackStackEntryAsState()
    val currentTab = tabRoutes.firstOrNull { route -> backStackEntry?.destination?.hasRoute(route::class) == true } ?: HomeRoute
    // The Drafts tab's ViewModel lives with the tabs, so its sheets and toast can sit over the bottom nav (P1-14). Its
    // state is read where it's shown; here only whether a sheet is up.
    val drafts = koinViewModel<DraftsViewModel>()
    val draftsState = drafts.state.collectAsStateWithLifecycle()
    val draftsSheetUp by remember { derivedStateOf { draftsState.value.sheetUp } }
    // While the meme hub is open here, Memes has the place of Drafts, which are then only on Home (L-74). Null until the phone's memory of it was read.
    val observeHubOpen = koinInject<HubOpenUseCase>()
    val hubOpen by remember(observeHubOpen) { observeHubOpen() }.collectAsStateWithLifecycle(null)
    LaunchedEffect(hubOpen, currentTab) { if (hubOpen == false && currentTab == HubRoute) tabsController.navigateToTab(HomeRoute) }
    // Its sheets sit over the bottom nav as the others do. It asks the server nothing until its tab first shows.
    val memes = koinViewModel<HubFeedViewModel>()
    val memesActions by memes.actions.state.collectAsStateWithLifecycle()
    OpenFromHub(memes.actions, onOpenHubEditor, onMakeMeme = { onCreateSheetOpenChange(true) })
    // The Sounds ViewModel lives with the tabs too, so the details sheet can sit over the bottom nav (P3-03). It does
    // nothing until the Sounds tab first shows.
    val sounds = koinViewModel<SoundsViewModel>()
    val soundsState = sounds.state.collectAsStateWithLifecycle()
    val soundDetailsUp by remember { derivedStateOf { soundsState.value.details != null || soundsState.value.myImport.showsSheet } }
    // Home's trending row (P3-14): its own instance, so a preview on Home and one on the Sounds tab never meet. Like the Sounds tab's,
    // it reads nothing until its screen has shown its first frame.
    val homeSounds = koinViewModel<SoundsViewModel>(qualifier = HOME_SOUNDS, key = "homeSounds")
    val homeSoundsState = homeSounds.state.collectAsStateWithLifecycle()
    val homeDetailsUp by remember { derivedStateOf { homeSoundsState.value.details != null } }
    // The Region sheet (P3-11): the first-launch step, then opened from the Local tab's header and Home's region button.
    val region = koinViewModel<RegionSheetViewModel>()
    val regionState by region.state.collectAsStateWithLifecycle()
    // The About sheet (P5-01), opened from Home's About button.
    val about = koinViewModel<AboutViewModel>()
    val aboutState = about.state.collectAsStateWithLifecycle()
    val aboutUp by remember { derivedStateOf { aboutState.value.visible } }
    // Create → Chat story (L-39) makes its draft first; it takes a blink, and the editor slides in over the tabs.
    val startChatStory = koinInject<StartChatStoryUseCase>()
    // Read again each time the sheet opens: Remote Config may have changed the list. All hidden until it is read, so no row comes and goes.
    val readHiddenTools = koinInject<HiddenToolsUseCase>()
    val hiddenTools by produceState(SwitchableTool.entries.toSet(), createSheetOpen) { value = readHiddenTools() }
    val scope = rememberCoroutineScope()
    val freeUpSpace = rememberFreeUpSpaceLauncher()
    // My sounds' two pickers (P3-07): the document picker for an audio file, the photo picker for one video.
    val draftFilePicker = rememberDocumentPickerLauncher(DocumentKind.DRAFT) { drafts.onIntent(DraftsIntent.DraftFilePicked(it)) }
    val mySoundPickers = rememberMySoundPickers { source, origin -> sounds.onIntent(SoundsIntent.MySoundPicked(source, origin)) }
    // The picture of a sound the user shares (L-22).
    val sharePhotoPicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_ONLY) { picked -> sounds.onIntent(SoundsIntent.SharePhotoPicked(picked.firstOrNull())) }
    val soundsExit = koinInject<SoundsTabExit>()
    // The Sounds tab's Use (P3-15): a sound that is ready starts a new video meme, and the tab takes taps again once the system picker is gone.
    LaunchedEffect(sounds, videoMemeImport) { sounds.picks.collect { videoMemeImport.startWithSound(it) } }
    // The same for the Home row's Use (P3-14).
    LaunchedEffect(homeSounds, videoMemeImport) { homeSounds.picks.collect { videoMemeImport.startWithSound(it) } }
    // One collector for both: the end events are one stream, so two collectors would split them and a Use could end on the wrong ViewModel.
    // Each ViewModel ignores an end it has no Use in flight for.
    LaunchedEffect(sounds, homeSounds, videoMemeImport) {
        videoMemeImport.soundUseEnds.collect {
            sounds.onIntent(SoundsIntent.UseFinished)
            homeSounds.onIntent(SoundsIntent.UseFinished)
        }
    }
    // Any way off the Sounds tab (a nav tap, system Back) ends its search and preview; a rotation keeps currentTab (spec P3-02).
    LaunchedEffect(currentTab) {
        if (currentTab != SoundsRoute) soundsExit.notifyLeft()
    }
    // The same for Home's row: another tab ends its preview; a rotation keeps currentTab, so it keeps the preview and the details sheet.
    LaunchedEffect(currentTab) {
        if (currentTab != HomeRoute) soundsExit.notifyHomeLeft()
    }
    LaunchedEffect(editorCouldntOpenCount) {
        if (editorCouldntOpenCount == 0L) return@LaunchedEffect
        drafts.onIntent(DraftsIntent.EditorCouldntOpen(editorCouldntOpenCount, isTemplate = editorCouldntOpenIsTemplate))
        onEditorCouldntOpenShown()
    }
    // While a sheet or its scrim is up, the tabs and nav behind it are hidden from TalkBack and the keyboard (P1-08
    // review, F1). The scrim's own rule decides, so the hand-over from Create to the import stays covered throughout.
    val sheetUp = createSheetOpen || videoMemeImport.needsScrim || photoMemeImport.needsScrim
    // Google's consent form shows only while Home has the screen to itself, so overlays never stack (spec P5-01 → Entry and exit).
    val setConsentFormAllowed = koinInject<SetConsentFormAllowedUseCase>()
    val consentFormAllowed = currentTab == HomeRoute && !(sheetUp || draftsSheetUp || soundDetailsUp || homeDetailsUp || regionState.visible || aboutUp || memesActions.sheet != null)
    LaunchedEffect(consentFormAllowed) { setConsentFormAllowed(consentFormAllowed) }
    DisposableEffect(Unit) { onDispose { setConsentFormAllowed(false) } }
    // iOS tracking prompt (P7-08a2): the last step of the first-run order (form, Region sheet, then this), asked only while Home is free; the use
    // case waits 0.8 s, and a sheet rising meanwhile restarts this effect, which cancels the ask. It does nothing on Android.
    val askTrackingPermission = koinInject<AskTrackingPermissionUseCase>()
    LaunchedEffect(consentFormAllowed) { if (consentFormAllowed) askTrackingPermission() }
    // The tabs are on screen, so no editor and no export is running: the safe moment to ready the interstitial (P5-03). It loads only
    // when the next export would show one, and only once consent allows ad requests; on a phone that has not agreed yet it does nothing.
    val prepareInterstitial = koinInject<PrepareInterstitialUseCase>()
    LaunchedEffect(Unit) { prepareInterstitial() }
    Box(Modifier.fillMaxSize().background(MemixColors.canvas)) {
        Column(Modifier.fillMaxSize().coveredByModal(sheetUp || draftsSheetUp || soundDetailsUp || homeDetailsUp || regionState.visible || aboutUp || memesActions.sheet != null)) {
            Box(Modifier.weight(1f)) {
                TabsNavHost(
                    tabsController,
                    drafts = draftsState,
                    onDraftsIntent = drafts::onIntent,
                    onOpenDraftFile = { if (!draftFilePicker.launch()) drafts.onIntent(DraftsIntent.FilePickerUnavailable) },
                    sounds = soundsState,
                    soundsClock = sounds.clock,
                    onSoundsIntent = sounds::onIntent,
                    homeSounds = homeSoundsState,
                    homeSoundsClock = homeSounds.clock,
                    onHomeSoundsIntent = homeSounds::onIntent,
                    onSeeAllSounds = {
                        // Trending, whatever tab the Sounds screen was left on (spec P3-14 → Interactions).
                        sounds.onIntent(SoundsIntent.SelectTab(SoundsTab.TRENDING))
                        tabsController.navigateToTab(SoundsRoute)
                    },
                    onOpenRegion = { region.onIntent(RegionSheetIntent.Open) },
                    onOpenAbout = { about.onIntent(AboutIntent.Open) },
                    mySoundPickers = mySoundPickers,
                    onFreeUpSpace = {
                        if (!freeUpSpace.launch(SOUND_SPACE_REQUEST_BYTES)) sounds.onIntent(SoundsIntent.FreeUpSpaceUnavailable)
                    },
                    onOpenCreate = { onCreateSheetOpenChange(true) },
                    onStartVideoMeme = {
                        soundsExit.notifyHomeLeft()
                        videoMemeImport.start(fromCreateSheet = false)
                    },
                    onStartPhotoMeme = {
                        soundsExit.notifyHomeLeft()
                        photoMemeImport.start(fromCreateSheet = false)
                    },
                    onOpenDraft = onOpenDraft,
                    onShareAsTemplate = onShareAsTemplate,
                    onPostToHub = onPostToHub,
                    hubOpen = hubOpen == true,
                    memes = memes,
                    onOpenHubPost = onOpenHubPost,
                    onOpenMyMemes = onOpenMyMemes,
                    onOpenCatalog = if (isDebugBuild) onOpenCatalog else null,
                    onOpenTemplate = onOpenTemplate,
                    onBrowse = onBrowse,
                    onOpenNewDraft = onOpenNewDraft,
                    onCouldntOpenTemplate = onCouldntOpenTemplate,
                    modifier = Modifier.fillMaxSize(),
                )
                // Above the bottom nav (spec P1-14 → States: Deleted).
                DraftsToast(draftsState, drafts::onIntent, Modifier.align(Alignment.BottomCenter).padding(MemixSpacing.space4))
                if (currentTab == HubRoute) HubToastHost(memesActions.toast, Modifier.align(Alignment.BottomCenter), onUndo = { memes.actions.on(HubAction.Undo) })
                if (currentTab == HomeRoute) {
                    HomeSoundsToasts(
                        homeSoundsState,
                        onFreeUpSpace = {
                            if (!freeUpSpace.launch(SOUND_SPACE_REQUEST_BYTES)) homeSounds.onIntent(SoundsIntent.FreeUpSpaceUnavailable)
                        },
                        onIntent = homeSounds::onIntent,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
            MemixBottomNav(
                // With the hub open the drafts belong to Home.
                if (currentTab == DraftsRoute && hubOpen == true) HomeRoute else currentTab,
                hubOpen = hubOpen == true,
                onSelect = { tabsController.navigateToTab(it) },
                onCreate = {
                    soundsExit.notifyLeft()
                    soundsExit.notifyHomeLeft()
                    onCreateSheetOpenChange(true)
                },
            )
        }
        // One scrim for both sheets, so it stays up when the Create sheet hands over to the import (spec P1-02).
        Scrim(
            visible = sheetUp,
            onDismiss = if (createSheetOpen) ({ onCreateSheetOpenChange(false) }) else videoMemeImport.scrimTap ?: photoMemeImport.scrimTap,
        )
        CreateSheet(
            visible = createSheetOpen,
            onDismiss = { onCreateSheetOpenChange(false) },
            hasSharedPhoto = sharedPhoto != null,
            hiddenTools = hiddenTools,
            onVideoMeme = { videoMemeImport.startFromCreateSheet(sharedPhoto) },
            onPhotoMeme = { photoMemeImport.startFromCreateSheet(sharedPhoto) },
            onCamera = {
                onCreateSheetOpenChange(false)
                onOpenCamera()
            },
            onBlankCanvas = {
                onCreateSheetOpenChange(false)
                onOpenBlankCanvas()
            },
            onChatStory = {
                onCreateSheetOpenChange(false)
                scope.launch {
                    when (val started = startChatStory()) {
                        is Outcome.Success -> onOpenChatStory(started.value)
                        is Outcome.Failure -> onCouldntOpenChatStory()
                    }
                }
            },
            onTemplates = {
                onCreateSheetOpenChange(false)
                tabsController.navigateToTab(TemplatesRoute)
            },
        )
        MemeImportSheet(videoMemeImport)
        MemeImportSheet(photoMemeImport)
        DraftsSheetsOver(draftsState, drafts::onIntent, onFreeUpSpace = { requestedBytes ->
            if (!freeUpSpace.launch(requestedBytes)) drafts.onIntent(DraftsIntent.FreeUpSpaceUnavailable)
        })
        HubSheets(memesActions, memes.actions::on, onOpenMyMemes)
        SoundDetailsOver(soundsState, sounds.clock, sounds::onIntent, onPickPhoto = { sharePhotoPicker.launch() })
        SoundDetailsOver(homeSoundsState, homeSounds.clock, homeSounds::onIntent)
        RegionSheet(regionState, region::onIntent)
        // The sheet closes as the Credits screen slides in, so Back from it lands on Home (spec P5-07 → Entry and exit).
        AboutOver(aboutState, about::onIntent, onOpenCredits = {
            about.onIntent(AboutIntent.Dismiss)
            onOpenCredits()
        }, onOpenMyMemes = {
            about.onIntent(AboutIntent.Dismiss)
            onOpenMyMemes()
        }, onOpenAccount = {
            about.onIntent(AboutIntent.Dismiss)
            onOpenAccount()
        })
        MySoundImportSheet(soundsState, sounds::onIntent, mySoundPickers, onFreeUpSpace = { requestedBytes ->
            if (!freeUpSpace.launch(requestedBytes)) sounds.onIntent(SoundsIntent.FreeUpSpaceUnavailable)
        })
    }
}

// The drafts state is read in these two small scopes, so a change to it redraws the toast or the sheets, not MainShell.
@Composable
private fun DraftsToast(state: State<DraftsUiState>, onIntent: (DraftsIntent) -> Unit, modifier: Modifier) =
    DraftsToastHost(state.value, onIntent, modifier)

@Composable
private fun DraftsSheetsOver(state: State<DraftsUiState>, onIntent: (DraftsIntent) -> Unit, onFreeUpSpace: (Long) -> Unit) =
    DraftsSheets(state.value, onIntent, onFreeUpSpace)

// The About state is read in this small scope, so opening the sheet or its toast redraws the sheet, not MainShell.
@Composable
private fun AboutOver(state: State<AboutUiState>, onIntent: (AboutIntent) -> Unit, onOpenCredits: (() -> Unit)?, onOpenMyMemes: () -> Unit, onOpenAccount: () -> Unit) =
    AboutSheet(state.value, onIntent, onOpenCredits, onOpenMyMemes, onOpenAccount)

// The Sounds state is read in this small scope, so a change to it redraws the sheet, not MainShell.
@Composable
private fun SoundDetailsOver(state: State<SoundsUiState>, clock: PlaybackClock, onIntent: (SoundsIntent) -> Unit, onPickPhoto: () -> Unit = {}) =
    SoundDetailsSheet(state, clock, onIntent, onPickPhoto = onPickPhoto)

@Composable
private fun TabsNavHost(
    navController: NavHostController,
    drafts: State<DraftsUiState>,
    onDraftsIntent: (DraftsIntent) -> Unit,
    onOpenDraftFile: () -> Unit,
    sounds: State<SoundsUiState>,
    soundsClock: PlaybackClock,
    onSoundsIntent: (SoundsIntent) -> Unit,
    homeSounds: State<SoundsUiState>,
    homeSoundsClock: PlaybackClock,
    onHomeSoundsIntent: (SoundsIntent) -> Unit,
    onSeeAllSounds: () -> Unit,
    onOpenRegion: () -> Unit,
    onOpenAbout: () -> Unit,
    mySoundPickers: MySoundPickers,
    onFreeUpSpace: () -> Unit,
    onOpenCreate: () -> Unit,
    onStartVideoMeme: () -> Unit,
    onStartPhotoMeme: () -> Unit,
    onOpenDraft: (draftId: String, type: ProjectType) -> Unit,
    onShareAsTemplate: (draftId: String) -> Unit,
    onPostToHub: (draftId: String) -> Unit,
    hubOpen: Boolean,
    memes: HubFeedViewModel,
    onOpenHubPost: (postId: String) -> Unit,
    onOpenMyMemes: () -> Unit,
    onOpenCatalog: (() -> Unit)?,
    onOpenTemplate: (templateId: String) -> Unit,
    onBrowse: (words: String) -> Unit,
    onOpenNewDraft: (projectId: String, type: ProjectType) -> Unit,
    onCouldntOpenTemplate: () -> Unit,
    modifier: Modifier,
) {
    NavHost(
        navController,
        startDestination = HomeRoute,
        modifier = modifier,
        // Tabs switch in place.
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable<HomeRoute> {
            val viewModel = koinViewModel<HomeViewModel>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            HomeScreen(
                state = state,
                onStartVideoMeme = onStartVideoMeme,
                onStartPhotoMeme = onStartPhotoMeme,
                onOpenRegion = onOpenRegion,
                onOpenAbout = onOpenAbout,
                drafts = { HomeDraftsSection(drafts.value, onDraftsIntent, onOpenDraft, onSeeAll = { navController.navigateToTab(DraftsRoute) }, showsWhenEmpty = hubOpen) },
                memesFromPeople = {
                    val viewModel = koinViewModel<HomeHubViewModel>()
                    MemesFromPeopleSection(viewModel.state.collectAsStateWithLifecycle().value, viewModel::onIntent, onOpenHubPost, onSeeAll = { navController.navigateToTab(HubRoute) })
                },
                trendingTemplates = {
                    val viewModel = koinViewModel<HomeTemplatesViewModel>()
                    val templates by viewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(viewModel) { viewModel.events.collect { it.open(onOpenTemplate, onOpenNewDraft, onCouldntOpenTemplate) } }
                    TrendingTemplatesSection(templates, viewModel::onIntent, viewModel.posters, onSeeAll = { navController.navigateToTab(TemplatesRoute) })
                },
                trendingSounds = { TrendingSoundsSection(homeSounds, homeSoundsClock, onSeeAllSounds, onHomeSoundsIntent) },
                onOpenCatalog = onOpenCatalog,
            )
        }
        composable<TemplatesRoute> {
            val viewModel = koinViewModel<TemplatesViewModel>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(viewModel) { viewModel.events.collect { it.open(onOpenTemplate, onOpenNewDraft, onCouldntOpenTemplate, onBrowse) } }
            TemplatesScreen(state, viewModel.posters, viewModel::onIntent)
        }
        composable<SoundsRoute> {
            SoundsScreen(state = sounds.value, onIntent = onSoundsIntent, clock = soundsClock, onFreeUpSpace = onFreeUpSpace, onOpenRegion = onOpenRegion, pickers = mySoundPickers)
        }
        composable<DraftsRoute> {
            DraftsScreen(drafts.value, onDraftsIntent, onMakeMeme = onOpenCreate, onOpenDraft = onOpenDraft, onShareAsTemplate = onShareAsTemplate, onPostToHub = onPostToHub, onOpenFile = onOpenDraftFile, onBack = if (hubOpen) ({ navController.navigateToTab(HomeRoute) }) else null)
        }
        composable<HubRoute> {
            HubFeedScreen(
                memes.state.collectAsStateWithLifecycle().value,
                memes.actions.state.collectAsStateWithLifecycle().value,
                memes::onIntent,
                onOpenHubPost,
                onOpenMyMemes,
                onMakeMeme = onOpenCreate,
            )
        }
    }
}

/** The editor of a draft that was just made from a template. */
private fun editorRouteOf(projectId: String, type: ProjectType): Any = when (type) {
    ProjectType.VIDEO -> VideoEditorRoute(projectId, fromTemplate = true)
    ProjectType.PHOTO -> PhotoEditorRoute(projectId, fromTemplate = true)
}

private fun TemplatesEvent.open(
    onTemplate: (String) -> Unit,
    onEditor: (String, ProjectType) -> Unit,
    onFailed: () -> Unit,
    onBrowse: (String) -> Unit = {},
) = when (this) {
    is TemplatesEvent.OpenTemplate -> onTemplate(id)
    is TemplatesEvent.OpenEditor -> onEditor(projectId, type)
    is TemplatesEvent.Browse -> onBrowse(words)
    TemplatesEvent.CouldntOpen -> onFailed()
}

/** One catalog credits list (P5-07). */
@Composable
private fun CreditsListDestination(section: CreditSection, onBack: () -> Unit) {
    val language = appLanguageCode()
    val viewModel = koinViewModel<CreditsListViewModel> { parametersOf(section, language) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    CreditsListScreen(section, state, viewModel::onIntent, onBack)
}

/** The Fonts or Open-source software list (P5-07). */
@Composable
private fun NoticeListDestination(kind: NoticeKind, onOpen: (NoticeKind, String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<NoticeListViewModel> { parametersOf(kind) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    NoticeListScreen(kind, state, { viewModel.onIntent(NoticeListIntent.QueryChanged(it)) }, onOpen = { notice -> onOpen(kind, notice.id) }, onBack = onBack)
}

/** The Template screen (P4-05a) with the engine's picture for its preview player plugged in. */
@Composable
private fun TemplateDestination(templateId: String, reduceMotion: Boolean, onClose: () -> Unit, onOpenEditor: (String, ProjectType) -> Unit) {
    val viewModel = koinViewModel<TemplateViewModel> { parametersOf(templateId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val freeUpSpace = rememberFreeUpSpaceLauncher()
    TemplatePickers(state.pickRequest, viewModel::onIntent)
    TemplateScreen(
        state = state,
        preview = viewModel.preview,
        events = viewModel.events,
        reduceMotion = reduceMotion,
        onIntent = viewModel::onIntent,
        onBack = onClose,
        onOpenEditor = onOpenEditor,
        onFreeUpSpace = { requestedBytes ->
            if (!freeUpSpace.launch(requestedBytes)) viewModel.onIntent(TemplateIntent.Import(ImportIntent.FreeUpSpaceUnavailable))
        },
        previewSurface = { player, modifier -> TemplatePreviewSurface(player, modifier) },
    )
}

/** The picture search inside Memix (L-35): the phone's web view on Google's pictures, and every other site in the phone's own browser. */
@Composable
private fun BrowseDestination(words: String, onClose: () -> Unit, onOpenEditor: (projectId: String) -> Unit) {
    val viewModel = koinViewModel<BrowseViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val control = remember { WebPageControl() }
    val rules = remember { PictureSearchPage() }
    var address by rememberSaveable { mutableStateOf(PictureSearchPage.addressFor(words)) }
    val browser = LocalUriHandler.current
    LaunchedEffect(viewModel) { viewModel.opened.collect(onOpenEditor) }
    BrowseScreen(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = { if (!control.goBack()) onClose() },
        onUse = { control.run(PictureSearchPage.FIND_OPEN_PICTURE) { found -> viewModel.onIntent(BrowseIntent.Use(found)) } },
    ) { modifier ->
        WebPage(
            address,
            control,
            rules,
            onEvent = { event ->
                when (event) {
                    is WebPageEvent.Shown -> {
                        if (event.address.isNotEmpty()) address = event.address
                        viewModel.onIntent(BrowseIntent.PageShown)
                    }
                    WebPageEvent.Failed -> viewModel.onIntent(BrowseIntent.PageFailed)
                    WebPageEvent.Unavailable -> runCatching { browser.openUri(address) }.onSuccess { onClose() }.onFailure { viewModel.onIntent(BrowseIntent.PageFailed) }
                    is WebPageEvent.Leave -> runCatching { browser.openUri(event.url) }
                }
            },
            modifier = modifier,
        )
    }
}

/** The camera inside Memix (L-64) with the phone's camera, dialogs and settings plugged in. */
@Composable
private fun CameraDestination(onUse: (location: String) -> Unit, onClose: () -> Unit) {
    val viewModel = koinViewModel<CameraViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cameraAccess = rememberCameraAccess()
    val microphoneAccess = rememberMicrophoneAccess()
    val permissions = remember(cameraAccess, microphoneAccess) {
        CameraPermissions(
            read = { CameraAccess(cameraAccess.isGranted(), microphoneAccess.isGranted()) },
            // The microphone is only worth asking for once there is a picture.
            ask = { onAnswered -> cameraAccess.request { granted -> if (granted) microphoneAccess.request { onAnswered() } else onAnswered() } },
            openSettings = cameraAccess::openSettings,
        )
    }
    LockPortraitOnPhones()
    // Nobody touches the phone while they talk to it.
    KeepScreenOn(state.stage !is CameraStage.Review)
    CameraScreen(
        state = state,
        permissions = permissions,
        onIntent = viewModel::onIntent,
        onUse = onUse,
        onClose = onClose,
        camera = { shown, onEvent, modifier -> CameraView(shown.isFront, shown.lightOn, shown.isFilming, withSound = shown.access?.microphone == true, onEvent, modifier) },
        clipSurface = { player, modifier -> VideoResultSurface(player, modifier) },
    )
}

/** One meme of the hub (L-73). */
@Composable
private fun HubPostDestination(postId: String, onOpenPost: (String) -> Unit, onOpenMine: () -> Unit, onOpenEditor: (String) -> Unit, onMakeMeme: () -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<HubPostViewModel> { parametersOf(postId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions by viewModel.actions.state.collectAsStateWithLifecycle()
    val talk by viewModel.talk.collectAsStateWithLifecycle()
    OpenFromHub(viewModel.actions, onOpenEditor, onMakeMeme)
    HubPostScreen(state, talk, actions, viewModel.player, viewModel::onIntent, onOpenPost, onOpenMine, onBack, videoSurface = { player, modifier -> TemplatePreviewSurface(player, modifier) })
}

@Composable
private fun OpenFromHub(actions: HubActions, onOpenEditor: (String) -> Unit, onMakeMeme: () -> Unit) {
    val open by rememberUpdatedState(onOpenEditor)
    val make by rememberUpdatedState(onMakeMeme)
    LaunchedEffect(actions) {
        actions.events.collect { event ->
            when (event) {
                is HubEvent.OpenEditor -> open(event.projectId)
                HubEvent.MakeMeme -> make()
            }
        }
    }
}

/** Share as a template (L-27) for one saved meme. */
@Composable
private fun ShareTemplateDestination(projectId: String, onClose: () -> Unit) = SignedIn(onClose) {
    val viewModel = koinViewModel<ShareTemplateViewModel> { parametersOf(projectId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShareTemplateScreen(state, viewModel::onIntent, onClose)
}

/**
 * Asks for the year of birth, then for a Google account (L-76) and, where the hub is open, for a username (L-77) before it shows [content]. When a session ends while a form is open,
 * the question comes back, and after it the form as it was: its ViewModel belongs to the route, not to this. [needsUsername]: false for the page that asks for the username itself.
 */
@Composable
private fun SignedIn(onClose: () -> Unit, needsUsername: Boolean = true, content: @Composable () -> Unit) {
    val viewModel = koinViewModel<SignInViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Keeps what was typed into the form while the question stands in its place.
    val kept = rememberSaveableStateHolder()
    when (state.step) {
        SignInStep.CHOOSE_USERNAME if needsUsername -> ProfileDestination(onSaved = {}, onClose)
        // The step before this one is done by itself once there is a username.
        SignInStep.CHOOSE_USERNAME, SignInStep.DONE -> kept.SaveableStateProvider("form", content)
        else -> SignInScreen(state, viewModel::onIntent, onClose)
    }
}

/** Username and photo (L-77) with the phone's photo picker plugged in. */
@Composable
private fun ProfileDestination(onSaved: () -> Unit, onClose: () -> Unit) {
    val viewModel = koinViewModel<ProfileViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_ONLY) { picked -> picked.firstOrNull()?.let { viewModel.onIntent(ProfileIntent.PhotoPicked(it)) } }
    val done by rememberUpdatedState(onSaved)
    LaunchedEffect(viewModel) { viewModel.saved.collect { done() } }
    ProfileScreen(state, viewModel::onIntent, onPickPhoto = { if (!picker.launch()) viewModel.onIntent(ProfileIntent.PickerUnavailable) }, onClose)
}

/** The signed-in account (L-76). */
@Composable
private fun AccountDestination(onOpenProfile: () -> Unit, onClose: () -> Unit) {
    val viewModel = koinViewModel<AccountViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    AccountScreen(state, viewModel::onIntent, onOpenProfile, onClose)
}

/**
 * The video editor (P1-04) with the engine's preview surface, the phone's storage screen and the pickers for Add media
 * and Replace (P1-16) plugged in.
 */
@Composable
private fun VideoEditorDestination(projectId: String, madeFromPhoto: Boolean, startingSound: StartingSound, fromTemplate: Boolean, asChat: Boolean, closeFor: SharedMedia?, onClose: () -> Unit, onCouldntOpen: () -> Unit, onOpenExport: () -> Unit, onOpenCamera: () -> Unit, cameraClip: String?, onCameraClipTaken: () -> Unit) {
    val viewModel = koinViewModel<VideoEditorViewModel> { parametersOf(projectId) }
    // The engine's caption renderer, which its stand-in draws with (P1-10).
    val captionMeasurer = koinInject<CaptionMeasurer>()
    // Decodes the Canvas panel's background picture for its swatch (P2-12).
    val imageSource = koinInject<SceneImageSource>()
    // The Filters panel's tiles run the photo editor's color pass (P4-07).
    val imageTools = koinInject<ImageToolRenderer>()
    // The Looks sheet's tiles draw the words with the same renderer as the stage (P4-11).
    val sceneCaptions = koinInject<SceneCaptions>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val freeUpSpace = rememberFreeUpSpaceLauncher()
    // The sound picker's lists, downloads and previews: its own instance of the Sounds tab's ViewModel (P3-05).
    val soundPicker = koinViewModel<SoundsViewModel>(qualifier = SOUND_PICKER, key = "soundPicker")
    // The picker's My sounds actions open the system pickers from here, because platform code stays out of the feature.
    val mySoundPickers = rememberMySoundPickers { source, origin -> soundPicker.onIntent(SoundsIntent.MySoundPicked(source, origin)) }
    LockPortraitOnPhones()
    // The voiceover's microphone dialog and Settings link are the phone's, so the editor gets them from here (P3-08); a take keeps the screen on.
    val microphoneAccess = rememberMicrophoneAccess()
    val microphone = remember(microphoneAccess) { MicrophoneHooks(microphoneAccess::isGranted, microphoneAccess::request, microphoneAccess::openSettings) }
    KeepScreenOn(state.voiceover?.keepsScreenOn == true)
    // iOS locks the phone out from under a playing preview, which pauses it (no effect on Android).
    KeepScreenOnWhileWorking(state.isPlaying)
    EditorMediaPickers(state.mediaPicker, viewModel::onIntent)
    StickerFilePicker(state.stickerPickRequest, viewModel::onIntent)
    val lookPicker = rememberDocumentPickerLauncher(DocumentKind.LOOK) { viewModel.onIntent(VideoEditorIntent.LookFilePicked(it)) }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnCouldntOpen by rememberUpdatedState(onCouldntOpen)
    LaunchedEffect(state.isClosing) {
        if (!state.isClosing) return@LaunchedEffect
        if (state.couldntOpen) currentOnCouldntOpen()
        currentOnClose()
    }
    CloseForShare(closeFor) { viewModel.onIntent(VideoEditorIntent.Close) }
    if (madeFromPhoto) AfterEditorArrival(state.stage != StageContent.OPENING) { viewModel.onIntent(VideoEditorIntent.ArrivedFromPhoto) }
    if (fromTemplate) AfterEditorArrival(state.stage != StageContent.OPENING) { viewModel.onIntent(VideoEditorIntent.ArrivedFromTemplate) }
    if (asChat) AfterEditorArrival(state.stage != StageContent.OPENING) { viewModel.onIntent(VideoEditorIntent.ChatTool) }
    // At most one of these three runs: a draft made from a photo and one made by a Use are different arrivals, and each is once per editor.
    when (startingSound) {
        StartingSound.NONE -> Unit
        StartingSound.ADDED -> AfterEditorArrival(state.stage != StageContent.OPENING) { viewModel.onIntent(VideoEditorIntent.ArrivedWithSound) }
        StartingSound.MISSING -> AfterEditorArrival(state.stage != StageContent.OPENING) { viewModel.onIntent(VideoEditorIntent.ArrivedWithoutSound) }
    }
    // Export video started an export: the Exporting screen covers the editor (spec P1-12 → Entry and exit).
    val currentOnOpenExport by rememberUpdatedState(onOpenExport)
    LaunchedEffect(state.openExportScreen) {
        if (!state.openExportScreen) return@LaunchedEffect
        currentOnOpenExport()
        viewModel.onIntent(VideoEditorIntent.ExportScreenOpened)
    }
    val currentOnOpenCamera by rememberUpdatedState(onOpenCamera)
    LaunchedEffect(state.openCamera) {
        if (!state.openCamera) return@LaunchedEffect
        currentOnOpenCamera()
        viewModel.onIntent(VideoEditorIntent.CameraOpened)
    }
    val isOpen = state.stage != StageContent.OPENING
    LaunchedEffect(cameraClip, isOpen) {
        if (cameraClip == null || !isOpen) return@LaunchedEffect
        viewModel.onIntent(VideoEditorIntent.CameraClip(cameraClip))
        onCameraClipTaken()
    }
    VideoEditorScreen(
        state = state,
        onIntent = viewModel::onIntent,
        previewSurface = { session, modifier -> VideoPreviewSurface(session, modifier) },
        captionStandIn = { text, style, transform, canvasWidthPx, canvasHeightPx, modifier ->
            CaptionStandIn(captionMeasurer, text, style, transform, canvasWidthPx, canvasHeightPx, modifier)
        },
        imageSource = imageSource,
        imageTools = imageTools,
        captions = sceneCaptions,
        microphone = microphone,
        onAddLook = { lookPicker.launch() },
        soundPicker = { visible, title, onDismiss, onPick, onUnplayable, zoomOn, onToggleZoom ->
            EditorSoundPicker(soundPicker, visible, title, mySoundPickers, onDismiss, onPick, onUnplayable, zoomOn, onToggleZoom) {
                if (!freeUpSpace.launch(SOUND_SPACE_REQUEST_BYTES)) soundPicker.onIntent(SoundsIntent.FreeUpSpaceUnavailable)
            }
        },
        // When no storage screen opens, the editor hides the button (spec P1-04 → Saving).
        onFreeUpSpace = { requestedBytes ->
            if (!freeUpSpace.launch(requestedBytes)) viewModel.onIntent(VideoEditorIntent.FreeUpSpaceUnavailable)
        },
    )
    // After the screen, so it comes after the screen's own back handlers and takes the iOS edge swipe (no effect on Android).
    SwipeBackLock()
}

/**
 * The Meme sounds sheet (P3-05): the picker over the video editor. A sound it hands over goes to the editor, which lands
 * it; the state is read here, so a change redraws the sheet and not the editor.
 */
@Composable
private fun EditorSoundPicker(
    picker: SoundsViewModel,
    visible: Boolean,
    title: String,
    pickers: MySoundPickers,
    onDismiss: () -> Unit,
    onPick: (PickedSound) -> Unit,
    onUnplayable: () -> Unit,
    zoomOn: Boolean?,
    onToggleZoom: () -> Unit,
    onFreeUpSpace: () -> Unit,
) {
    val state = picker.state.collectAsStateWithLifecycle()
    val currentOnPick by rememberUpdatedState(onPick)
    val currentOnUnplayable by rememberUpdatedState(onUnplayable)
    LaunchedEffect(picker) { picker.picks.collect { currentOnPick(it) } }
    LaunchedEffect(picker) { picker.unplayable.collect { currentOnUnplayable() } }
    SoundPickerSheet(visible, title, state, picker.clock, picker::onIntent, onDismiss, onFreeUpSpace, pickers = pickers, zoomOn = zoomOn, onToggleZoom = onToggleZoom)
}

/**
 * Runs [onArrived] once, after the push into the editor (320 ms, or the 120 ms fade with reduce motion) and the first frame
 * ([firstFrameShown]): the Meme sounds sheet that opens itself (spec P2-10 → Arriving), or the bonk and toast of a project that
 * started with a sound (spec P3-15 → Arriving). Saved across a restart, so a restored editor doesn't do it again.
 */
@Composable
private fun AfterEditorArrival(firstFrameShown: Boolean, onArrived: () -> Unit) {
    var pending by rememberSaveable { mutableStateOf(true) }
    var pushDone by remember { mutableStateOf(false) }
    val arrivalMillis = if (MemixTheme.reduceMotion) MemixMotion.durationPress else MemixMotion.durationScreen
    LaunchedEffect(Unit) {
        delay(arrivalMillis.toLong())
        pushDone = true
    }
    val currentOnArrived by rememberUpdatedState(onArrived)
    LaunchedEffect(pending, pushDone, firstFrameShown) {
        if (!pending || !pushDone || !firstFrameShown) return@LaunchedEffect
        pending = false
        currentOnArrived()
    }
}

/**
 * The photo editor (P2-01) with the engine's picture decoder and the phone's storage screen plugged in. [blank] opens a
 * blank canvas made in memory.
 */
@Composable
private fun PhotoEditorDestination(
    projectId: String,
    blank: Boolean,
    closeFor: SharedMedia?,
    onClose: () -> Unit,
    onCouldntOpen: () -> Unit,
    onOpenVideoMeme: (videoProjectId: String) -> Unit,
    onOpenExported: () -> Unit,
    onOpenStickerPacks: (hasImage: Boolean) -> Unit,
    packsEmptyAction: StateFlow<Boolean>,
    onPacksEmptyActionHandled: () -> Unit,
) {
    val viewModel = koinViewModel<PhotoEditorViewModel>(key = projectId) { parametersOf(projectId, blank) }
    val imageSource = koinInject<SceneImageSource>()
    // The image tools' color pass (P2-04).
    val imageTools = koinInject<ImageToolRenderer>()
    // Draws the text layers with the video engine's caption renderer (P2-03).
    val captions = koinInject<SceneCaptions>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val freeUpSpace = rememberFreeUpSpaceLauncher()
    LockPortraitOnPhones()
    PhotoEditorPicker(state.pickRequest, viewModel::onIntent)
    PhotoStickerFilePicker(state.stickerPickRequest, viewModel::onIntent)
    val lookPicker = rememberDocumentPickerLauncher(DocumentKind.LOOK) { viewModel.onIntent(PhotoEditorIntent.LookFilePicked(it)) }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnCouldntOpen by rememberUpdatedState(onCouldntOpen)
    LaunchedEffect(state.isClosing) {
        if (!state.isClosing) return@LaunchedEffect
        if (state.couldntOpen) currentOnCouldntOpen()
        currentOnClose()
    }
    CloseForShare(closeFor) { viewModel.onIntent(PhotoEditorIntent.Close) }
    // Save to gallery finished: the Exported screen covers the editor (spec P2-08 → Entry and exit).
    val currentOnOpenExported by rememberUpdatedState(onOpenExported)
    LaunchedEffect(state.openExportedScreen) {
        if (!state.openExportedScreen) return@LaunchedEffect
        currentOnOpenExported()
        viewModel.onIntent(PhotoEditorIntent.ExportedScreenOpened)
    }
    // Make it a video meme made its draft: the video editor opens in this editor's place (spec P2-10 → Entry and exit).
    val currentOnOpenVideoMeme by rememberUpdatedState(onOpenVideoMeme)
    LaunchedEffect(state.openVideoMeme) {
        val videoProjectId = state.openVideoMeme ?: return@LaunchedEffect
        currentOnOpenVideoMeme(videoProjectId)
        viewModel.onIntent(PhotoEditorIntent.VideoMemeOpened)
    }
    // The WhatsApp packs row was tapped: the packs screen is pushed over the editor (spec P2-09 → Entry and exit).
    val currentOnOpenStickerPacks by rememberUpdatedState(onOpenStickerPacks)
    LaunchedEffect(state.openStickerPacks) {
        if (!state.openStickerPacks) return@LaunchedEffect
        currentOnOpenStickerPacks(state.layers.any { it.kind == LayerKind.IMAGE })
        viewModel.onIntent(PhotoEditorIntent.StickerPacksOpened)
    }
    val emptyActionRequested by packsEmptyAction.collectAsStateWithLifecycle()
    val currentOnPacksEmptyActionHandled by rememberUpdatedState(onPacksEmptyActionHandled)
    LaunchedEffect(emptyActionRequested) {
        if (!emptyActionRequested) return@LaunchedEffect
        currentOnPacksEmptyActionHandled()
        viewModel.onIntent(PhotoEditorIntent.StickersEmptyAction)
    }
    PhotoEditorScreen(
        state = state,
        onIntent = viewModel::onIntent,
        imageSource = imageSource,
        imageTools = imageTools,
        captions = captions,
        makeHd = koinInject(),
        onAddLook = { lookPicker.launch() },
        // When no storage screen opens, the editor hides the button (spec P1-04 → Saving).
        onFreeUpSpace = { requestedBytes ->
            if (!freeUpSpace.launch(requestedBytes)) viewModel.onIntent(PhotoEditorIntent.FreeUpSpaceUnavailable)
        },
    )
    SwipeBackLock()
}

/**
 * The WhatsApp sticker packs (P2-09) with the picture decoder and WhatsApp's add screen plugged in. [onEmptyAction] leaves for the
 * editor's Remove background or Add photo; [onClose] leaves the flow.
 */
@Composable
private fun StickerPacksDestination(hasImage: Boolean, onClose: () -> Unit, onEmptyAction: () -> Unit) {
    val viewModel = koinViewModel<StickerPackViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val whatsApp = rememberWhatsAppPackLauncher(onReturned = { viewModel.onIntent(StickerPackIntent.ReturnedFromWhatsApp) })
    StickerPackScreen(
        state = state,
        onIntent = viewModel::onIntent,
        imageSource = koinInject<SceneImageSource>(),
        hasImage = hasImage,
        onEmptyAction = onEmptyAction,
        onOpenWhatsApp = whatsApp::launch,
        onClose = onClose,
    )
}

/**
 * The Exporting and Exported screens (P1-12) with the engine's result surface, the phone's notification dialog and its
 * storage screen plugged in. [onExit] leaves the screen.
 */
@Composable
private fun ExportDestination(closeFor: SharedMedia?, onExit: (ExportExit) -> Unit, onShareAsTemplate: (projectId: String) -> Unit, onPostToHub: (projectId: String) -> Unit, onMakeThumbnail: () -> Unit) {
    val viewModel = koinViewModel<ExportViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    CloseSeenResultForShare(closeFor, showsResult = state.phase !is ExportPhase.Exporting) { viewModel.onIntent(ExportIntent.Back) }
    val notificationPermission = rememberNotificationPermissionRequest()
    val freeUpSpace = rememberFreeUpSpaceLauncher()
    val openSettings = rememberOpenAppSettings()
    // After a full disk the storage screen opens; when none exists the button goes away.
    var canFreeUpSpace by remember { mutableStateOf(true) }
    ExportScreen(
        state = state,
        onIntent = viewModel::onIntent,
        resultSurface = { player, modifier -> VideoResultSurface(player, modifier) },
        requestNotificationPermission = notificationPermission::request,
        onFreeUpSpace = if (canFreeUpSpace) ({ neededBytes -> if (!freeUpSpace.launch(neededBytes)) canFreeUpSpace = false }) else null,
        onOpenSettings = openSettings,
        onExit = onExit,
        onShareAsTemplate = onShareAsTemplate,
        onPostToHub = onPostToHub,
        onMakeThumbnail = onMakeThumbnail,
    )
    // The export pauses when the phone locks, and a stray edge swipe must not leave the screen mid-export (no effect on Android).
    val exporting = state.phase is ExportPhase.Exporting
    KeepScreenOnWhileWorking(exporting)
    // The result plays with the phone kept awake, like the preview (spec iOS adaptations 1.3); no effect on Android.
    val resultPlaying by (state.resultPlayer?.isPlaying ?: NotPlaying).collectAsStateWithLifecycle()
    KeepScreenOnWhileWorking(resultPlaying)
    if (exporting) SwipeBackLock()
}

/** The thumbnail of the finished video (L-42) with the phone's gallery and the engine's caption renderer plugged in. */
@Composable
private fun ThumbnailDestination(onExit: (ThumbnailExit) -> Unit) {
    val viewModel = koinViewModel<ThumbnailViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val photoPicker = rememberMediaPickerLauncher(maxItems = 1, PickerMedia.IMAGES_ONLY) { picked -> picked.firstOrNull()?.let { viewModel.onIntent(ThumbnailIntent.PhotoPicked(it)) } }
    ThumbnailScreen(state, viewModel::onIntent, koinInject<SceneCaptions>(), onPickPhoto = { photoPicker.launch() }, onOpenSettings = rememberOpenAppSettings(), onExit = onExit)
}

/** The photo Exported screen (P2-08) with the engine's decoder for the saved picture plugged in. [onExit] leaves the screen. */
@Composable
private fun PhotoExportedDestination(closeFor: SharedMedia?, onExit: (ExportExit) -> Unit, onShareAsTemplate: (projectId: String) -> Unit, onPostToHub: (projectId: String) -> Unit) {
    val viewModel = koinViewModel<PhotoExportedViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    CloseSeenResultForShare(closeFor, showsResult = state.revealed) { viewModel.onIntent(PhotoExportedIntent.Back) }
    // Memix's page in iOS Settings, where Photos access is turned on again (no effect on Android, whose export never needs it).
    val openSettings = rememberOpenAppSettings()
    PhotoExportedScreen(state = state, onIntent = viewModel::onIntent, pictures = koinInject<SavedPictureSource>(), onExit = onExit, onShareAsTemplate = onShareAsTemplate, onPostToHub = onPostToHub, onOpenSettings = openSettings)
}

/** The Create sheet's two rows: the photo another app shared (L-13) goes straight in, otherwise the picker opens. */
private fun MemeImport.startFromCreateSheet(sharedPhoto: MediaOrigin?) {
    if (sharedPhoto == null) start(fromCreateSheet = true) else startWithShared(listOf(sharedPhoto), fromCreateSheet = true)
}

/**
 * Hands [sharedMedia] (L-13) to [onReceived] once the tabs are on screen and no import runs. The editors and the result screens close
 * themselves (their closeFor), so typed words and changes that can't be saved get what the Close button gives them; any other screen
 * is popped here. Until then the share waits, for as long as the user stays.
 */
@Composable
private fun ReceiveSharedMedia(
    navController: NavHostController,
    sharedMedia: SharedMedia?,
    exportIdle: Boolean,
    imports: List<MemeImport>,
    onReceived: (SharedMedia) -> Unit,
) {
    val current by navController.currentBackStackEntryAsState()
    val importsIdle = imports.all { it.state == ImportUiState.Idle }
    LaunchedEffect(sharedMedia, current, exportIdle, importsIdle) {
        val destination = current?.destination
        if (sharedMedia == null || destination == null || !exportIdle) return@LaunchedEffect
        val closesItself = destination.hasRoute(VideoEditorRoute::class) || destination.hasRoute(PhotoEditorRoute::class) ||
            destination.hasRoute(ExportRoute::class) || destination.hasRoute(PhotoExportedRoute::class)
        when {
            closesItself -> Unit
            !destination.hasRoute(MainRoute::class) -> navController.popBackStack()
            importsIdle -> onReceived(sharedMedia)
            // The last import's result sheet makes way; a copy still running ends first.
            else -> imports.forEach { it.scrimTap?.invoke() }
        }
    }
}

/** Closes this screen for a share that waits for it to go (L-13), once for each share. */
@Composable
private fun CloseForShare(share: SharedMedia?, close: () -> Unit) {
    val currentClose by rememberUpdatedState(close)
    LaunchedEffect(share) { if (share != null) currentClose() }
}

/** The same for a result screen, but only when its result was on screen before the share came: a new result is always seen first. */
@Composable
private fun CloseSeenResultForShare(share: SharedMedia?, showsResult: Boolean, close: () -> Unit) {
    var seen by remember { mutableStateOf(false) }
    // In this order, so a result that arrives in the same frame as the share isn't taken for seen.
    CloseForShare(share) { if (seen) close() }
    LaunchedEffect(showsResult) { seen = showsResult }
}

private fun ExportJobState.isOver(): Boolean = this == ExportJobState.Idle || this is ExportJobState.Cancelled

/**
 * Brings the Exporting screen back when Memix is opened (from the notification or the recents screen) while an export is
 * running, or ended while the app was away: the screen is current on return (spec P1-12 → App in the background).
 * Android keeps the export alive without the activity, so the editor and its draft go behind it again.
 */
@Composable
private fun ReopenRunningExport(navController: NavHostController) {
    val export = koinInject<ExportVideoUseCase>()
    LaunchedEffect(Unit) {
        val job = when (val state = export.state.value) {
            is ExportJobState.Running -> state.job
            is ExportJobState.Done -> state.job
            is ExportJobState.Failed -> state.job
            ExportJobState.Idle, is ExportJobState.Cancelled -> return@LaunchedEffect
        }
        // Nothing to do when the screen is already there (Android recreated the activity and restored the screens).
        if (navController.currentDestination?.hasRoute(ExportRoute::class) == true) return@LaunchedEffect
        navController.navigate(VideoEditorRoute(job.project.id))
        navController.navigate(ExportRoute)
    }
}

/**
 * After Memix was stopped mid-export: once, at the first screen, a toast with Open draft (spec P1-12 → Next start). The
 * use case also deletes the unfinished file and counts the event.
 */
@Composable
private fun BoxScope.LastExportStoppedNotice(onOpenDraft: (projectId: String) -> Unit) {
    val recover = koinInject<RecoverUnfinishedExportUseCase>()
    // Saved, so a rotation right after the start doesn't lose it (the use case answers once per run).
    var draftId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { recover()?.let { draftId = it.projectId } }
    val placement = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(MemixSpacing.space4)
    FadingToast(draftId, placement) { projectId ->
        LastExportStoppedToast(
            onOpenDraft = {
                draftId = null
                onOpenDraft(projectId)
            },
            onDismiss = { draftId = null },
        )
    }
}

private fun NavHostController.leaveExport(exit: ExportExit) {
    when (exit) {
        ExportExit.Editor -> popBackStack()
        ExportExit.Home -> popBackStack(MainRoute, inclusive = false)
        is ExportExit.Another -> {
            popBackStack(MainRoute, inclusive = false)
            exit.project?.let { navigate(editorRouteOf(it.projectId, it.type)) }
        }
    }
}

/** Logcat tag of the editor-open timing: the drafts list's tap here, the engine's "Preview opened" (P1-14 must-know 11). */
private const val OPEN_TIMING_TAG = "MemixPreview"

// How much room "Free up space" asks the phone's storage screen for after a sound could not be saved (P3-04): a sound is
// about 46 KB, so a few megabytes is room for plenty.
private const val SOUND_SPACE_REQUEST_BYTES = 16L * 1024 * 1024

/** The saved-state key the packs screen sets on the editor's entry to ask for Remove background or Add photo (P2-09). */
private const val PACKS_EMPTY_ACTION_KEY = "stickerPacksEmptyAction"

private inline fun <reified T : Any> NavGraphBuilder.fullScreen(
    reduceMotion: Boolean,
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) {
    val duration = tween<IntOffset>(MemixMotion.durationScreen)
    composable<T>(
        enterTransition = { if (reduceMotion) fadeIn(tween(MemixMotion.durationPress)) else slideIntoContainer(SlideDirection.Start, duration) },
        popExitTransition = { if (reduceMotion) fadeOut(tween(MemixMotion.durationPress)) else slideOutOfContainer(SlideDirection.End, duration) },
    ) { entry -> content(entry) }
}

@Composable
private fun MemixBottomNav(currentTab: Any, hubOpen: Boolean, onSelect: (Any) -> Unit, onCreate: () -> Unit) {
    BottomNav(
        leading = listOf(
            NavDestination(HomeRoute, stringResource(Res.string.nav_home), MemixIcons.Home),
            NavDestination(TemplatesRoute, stringResource(Res.string.nav_templates), MemixIcons.Templates),
        ),
        trailing = listOf(
            NavDestination(SoundsRoute, stringResource(Res.string.nav_sounds), MemixIcons.Sounds),
            if (hubOpen) NavDestination(HubRoute, stringResource(Res.string.nav_memes), MemixIcons.Laugh) else NavDestination(DraftsRoute, stringResource(Res.string.nav_drafts), MemixIcons.Drafts),
        ),
        selectedKey = currentTab,
        onSelect = { onSelect(it.key) },
        createLabel = stringResource(Res.string.nav_create),
        onCreate = onCreate,
    )
}

/** Standard bottom-nav behavior: one copy of each tab, each keeps its state, back from a tab goes to Home. */
private fun NavHostController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
