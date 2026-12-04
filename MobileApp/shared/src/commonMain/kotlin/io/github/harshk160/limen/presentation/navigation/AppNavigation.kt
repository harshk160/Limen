package io.github.harshk160.limen.presentation.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.compose.serialization.serializers.SnapshotStateListSerializer
import io.github.harshk160.limen.data.repository.AuthRepository
import io.github.harshk160.limen.data.source.featureflag.FeatureFlagManager
import io.github.harshk160.limen.designsystem.components.bottomnav.BottomNavItem
import io.github.harshk160.limen.designsystem.components.bottomnav.BottomNavigationBar
import io.github.harshk160.limen.designsystem.generated.resources.UiRes
import io.github.harshk160.limen.designsystem.generated.resources.ic_gallery
import io.github.harshk160.limen.designsystem.generated.resources.ic_home
import io.github.harshk160.limen.designsystem.generated.resources.ic_profile
import io.github.harshk160.limen.generated.resources.Res
import io.github.harshk160.limen.generated.resources.bottom_nav_label_gallery
import io.github.harshk160.limen.generated.resources.bottom_nav_label_home
import io.github.harshk160.limen.generated.resources.bottom_nav_label_profile
import io.github.harshk160.limen.presentation.screens.account.AccountScreen
import io.github.harshk160.limen.presentation.screens.account.AccountViewModel
import io.github.harshk160.limen.presentation.screens.buyerlogin.BuyerLoginScreen
import io.github.harshk160.limen.presentation.screens.buyerlogin.BuyerLoginViewModel
import io.github.harshk160.limen.presentation.screens.cart.CartScreen
import io.github.harshk160.limen.presentation.screens.cart.CartViewModel
import io.github.harshk160.limen.presentation.screens.creditbalance.CreditBalanceScreen
import io.github.harshk160.limen.presentation.screens.creditbalance.CreditBalanceViewModel
import io.github.harshk160.limen.presentation.screens.gallery.GalleryScreen
import io.github.harshk160.limen.presentation.screens.gallery.GalleryViewModel
import io.github.harshk160.limen.presentation.screens.generationresult.GenerationResultScreen
import io.github.harshk160.limen.presentation.screens.generationresult.GenerationResultViewModel
import io.github.harshk160.limen.presentation.screens.helpandsupport.HelpAndSupportScreen
import io.github.harshk160.limen.presentation.screens.home.HomeScreen
import io.github.harshk160.limen.presentation.screens.home.HomeViewModel
import io.github.harshk160.limen.presentation.screens.myorders.MyOrdersScreen
import io.github.harshk160.limen.presentation.screens.myorders.MyOrdersViewModel
import io.github.harshk160.limen.presentation.screens.onboarding.OnBoardingScreen
import io.github.harshk160.limen.presentation.screens.onboarding.OnBoardingScreenStyle
import io.github.harshk160.limen.presentation.screens.onboarding.OnBoardingViewModel
import io.github.harshk160.limen.presentation.screens.orderstatus.OrderStatusScreen
import io.github.harshk160.limen.presentation.screens.orderstatus.OrderStatusViewModel
import io.github.harshk160.limen.presentation.screens.paywall.PaywallScreen
import io.github.harshk160.limen.presentation.screens.paywall.PaywallViewModel
import io.github.harshk160.limen.presentation.screens.paywall.remotepaywall.RemotePaywallScreen
import io.github.harshk160.limen.presentation.screens.profile.ProfileScreen
import io.github.harshk160.limen.presentation.screens.profile.ProfileViewModel
import io.github.harshk160.limen.presentation.screens.shopdashboard.ShopDashboardScreen
import io.github.harshk160.limen.presentation.screens.shopdashboard.ShopDashboardViewModel
import io.github.harshk160.limen.presentation.screens.shopdetail.ShopDetailScreen
import io.github.harshk160.limen.presentation.screens.shopdetail.ShopDetailViewModel
import io.github.harshk160.limen.presentation.screens.shoplist.ShopListScreen
import io.github.harshk160.limen.presentation.screens.shoplist.ShopListViewModel
import io.github.harshk160.limen.presentation.screens.shoplogin.ShopLoginScreen
import io.github.harshk160.limen.presentation.screens.shoplogin.ShopLoginViewModel
import io.github.harshk160.limen.presentation.screens.shopmenu.ShopMenuViewModel
import io.github.harshk160.limen.presentation.screens.signin.SignInScreen
import io.github.harshk160.limen.presentation.screens.subscriptions.SubscriptionsScreen
import io.github.harshk160.limen.presentation.screens.subscriptions.SubscriptionsViewModel
import io.github.harshk160.limen.root.AppConfiguration
import io.github.harshk160.limen.util.Constants
import io.github.harshk160.limen.util.Platform
import io.github.harshk160.limen.util.extensions.isKeyboardOpen
import io.github.harshk160.limen.util.getPlatform
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Access the [Navigator] from any screen without threading it through every composable. */
val LocalNavigator = compositionLocalOf<Navigator> { error("No Navigator provided") }

// Tab switches should be instant — no enter/exit animation (unlike pushes, which animate).
private val noAnimationTransition = EnterTransition.None togetherWith ExitTransition.None
private val noAnimationMetadata =
    NavDisplay.transitionSpec { noAnimationTransition } +
        NavDisplay.popTransitionSpec { noAnimationTransition } +
        NavDisplay.predictivePopTransitionSpec { noAnimationTransition }

// Bottom-nav tabs, in display order. The keys are the routes; the values render the nav bar.
private val TOP_LEVEL_ROUTES: Map<TopLevelScreenRoute, BottomNavItem> = linkedMapOf(
    HomeScreenRoute to BottomNavItem(
        label = Res.string.bottom_nav_label_home,
        icon = UiRes.drawable.ic_home,
    ),
    GalleryScreenRoute to BottomNavItem(
        label = Res.string.bottom_nav_label_gallery,
        icon = UiRes.drawable.ic_gallery,
    ),
    AccountScreenRoute to BottomNavItem(
        label = Res.string.bottom_nav_label_profile,
        icon = UiRes.drawable.ic_profile,
    ),
)

/**
 * The single nav host: owns the [Navigator], renders the current back stack via [NavDisplay],
 * and shows the bottom nav bar only at a tab root (hidden on pushed screens and when the keyboard
 * is open). Starts on onboarding.
 */
@Composable
fun AppNavigation() {
    when (getPlatform()) {
        Platform.Desktop -> {
            ShopNavigation()
            return
        }

        Platform.Android -> {
            BuyerNavigation()
            return
        }

        Platform.Ios,
        Platform.Web,
        -> Unit
    }

    val navigationState = rememberNavigationState(
        startRoute = OnBoardingScreenRoute,
        topLevelRoutes = TOP_LEVEL_ROUTES.keys,
        primaryTopLevelRoute = HomeScreenRoute,
    )
    val navigator = remember(navigationState) { Navigator(navigationState) }

    val entryProvider = remember(navigator) { entryProvider { screens(navigator) } }

    val isAtRoot = navigationState.currentBackstack.size <= 1
    val activeTopLevel = navigationState.topLevelRoute
    val selectedTopLevelIndex = TOP_LEVEL_ROUTES.keys.indexOf(activeTopLevel).coerceAtLeast(0)
    val bottomNavItems = remember { TOP_LEVEL_ROUTES.values.toList() }
    val isBottomNavVisible = isAtRoot && activeTopLevel != null && !isKeyboardOpen()

    CompositionLocalProvider(LocalNavigator provides navigator) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                NavDisplay(
                    entries = navigationState.toDecoratedEntries(entryProvider),
                    onBack = { navigator.goBack() },
                )
            }
            AnimatedVisibility(isBottomNavVisible, enter = fadeIn(snap()), exit = fadeOut(snap())) {
                BottomNavigationBar(
                    modifier = Modifier.fillMaxWidth(),
                    items = bottomNavItems,
                    selectedIndex = selectedTopLevelIndex,
                ) { clickedItem ->
                    val targetRoute = TOP_LEVEL_ROUTES.entries
                        .firstOrNull { it.value === clickedItem }?.key ?: return@BottomNavigationBar
                    navigator.navigate(targetRoute)
                }
            }
        }
    }
}

// Maps each route to its screen. Every `entry<X>` wires the screen's navigation callbacks to the
// Navigator; ViewModels are obtained per-entry via koinViewModel<…>().
private fun EntryProviderScope<ScreenRoute>.screens(navigator: Navigator) {
    // ── Top-level (no animation when switching tabs) ────────────────────────────

    entry<HomeScreenRoute>(metadata = noAnimationMetadata) {
        val viewModel = koinViewModel<HomeViewModel>()
        HomeScreen(
            viewModel = viewModel,
            onPremiumRequired = { navigator.navigate(PaywallScreenRoute()) },
            onMoreCreditsNeeded = { navigator.navigate(CreditBalanceScreenRoute) },
            onAuthRequired = { navigator.navigate(SignInScreenRoute()) },
            onGenerationResult = { generationOutput ->
                navigator.navigate(GenerationResultScreenRoute(id = generationOutput.id))
            },
        )
    }

    entry<GalleryScreenRoute>(metadata = noAnimationMetadata) {
        val viewModel = koinViewModel<GalleryViewModel>()
        GalleryScreen(
            viewModel = viewModel,
            onNavigateToResult = { id -> navigator.navigate(GenerationResultScreenRoute(id = id)) },
            onNavigateToHome = { navigator.navigate(HomeScreenRoute) },
        )
    }

    entry<AccountScreenRoute>(metadata = noAnimationMetadata) {
        val viewModel = koinViewModel<AccountViewModel>()
        AccountScreen(
            viewModel = viewModel,
            onNavigateHelpAndSupport = { navigator.navigate(HelpAndSupportScreenRoute) },
            onNavigatePaywall = { navigator.navigate(PaywallScreenRoute()) },
            onNavigateSignIn = { navigator.navigate(SignInScreenRoute()) },
            onNavigateProfile = { navigator.navigate(ProfileScreenRoute) },
            onNavigateSubscriptions = { navigator.navigate(SubscriptionsScreenRoute) },
        )
    }

    // ── Pushed destinations ─────────────────────────────────────────────────────

    entry<OnBoardingScreenRoute> {
        val viewModel = koinViewModel<OnBoardingViewModel>()
        OnBoardingScreen(
            style = OnBoardingScreenStyle.STYLE1,
            viewModel = viewModel,
            onOnBoardingFinished = { isNewUser ->
                navigator.set(HomeScreenRoute)
                if (isNewUser && AppConfiguration.PREMIUM_FEATURES_ENABLED) {
                    navigator.navigate(
                        PaywallScreenRoute(placementId = Constants.PAYWALL_PLACEMENT_ONBOARDING),
                    )
                }
            },
        )
    }

    entry<ProfileScreenRoute> {
        val viewModel = koinViewModel<ProfileViewModel>()
        ProfileScreen(
            viewModel = viewModel,
            onSignInRequired = { navigator.replace(SignInScreenRoute()) },
            onNavigateToBack = { navigator.goBack() },
        )
    }

    entry<SignInScreenRoute> { key ->
        SignInScreen(
            isSignIn = key.isSignIn,
            onSuccessfulSignIn = { navigator.goBack() },
            onNavigateBack = { navigator.goBack() },
        )
    }

    entry<SubscriptionsScreenRoute> {
        val viewModel = koinViewModel<SubscriptionsViewModel>()
        SubscriptionsScreen(
            viewModel = viewModel,
            onClickBack = { navigator.goBack() },
            onNavigatePaywall = { navigator.navigate(PaywallScreenRoute()) },
        )
    }

    entry<HelpAndSupportScreenRoute> {
        HelpAndSupportScreen(onNavigateBack = { navigator.goBack() })
    }

    entry<CreditBalanceScreenRoute> {
        val viewModel = koinViewModel<CreditBalanceViewModel>()
        CreditBalanceScreen(
            viewModel = viewModel,
            onPurchaseRequired = { placementId ->
                navigator.navigate(PaywallScreenRoute(placementId = placementId))
            },
            onClickBack = { navigator.goBack() },
        )
    }

    entry<GenerationResultScreenRoute> { key ->
        val viewModel =
            koinViewModel<GenerationResultViewModel>(parameters = { parametersOf(key.id) })
        GenerationResultScreen(
            viewModel = viewModel,
            onNavigateToBack = { navigator.goBack() },
        )
    }

    // SHOW_REMOTE_PAYWALL flag picks the provider's hosted paywall UI vs. the app's custom one.
    entry<PaywallScreenRoute> { key ->
        val featureFlagManager = koinInject<FeatureFlagManager>()
        val viewModel = koinViewModel<PaywallViewModel>(
            parameters = { parametersOf(key.placementId) },
        )
        if (featureFlagManager.getBoolean(FeatureFlagManager.Keys.SHOW_REMOTE_PAYWALL)) {
            Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                RemotePaywallScreen(
                    viewModel = viewModel,
                    onDismiss = {
                        viewModel.onPaywallDismissActionHandled()
                        navigator.goBack()
                    },
                    onSignInRequired = { navigator.navigate(SignInScreenRoute()) },
                )
            }
        } else {
            PaywallScreen(
                viewModel = viewModel,
                onDismiss = {
                    viewModel.onPaywallDismissActionHandled()
                    navigator.goBack()
                },
                onSignInRequired = { navigator.navigate(SignInScreenRoute()) },
            )
        }
    }

    // Add new screen entries below — generate_screen.sh inserts here.
}

/**
 * Desktop-only shop counter navigation host. Registers only [ShopLoginScreenRoute] and
 * [ShopDashboardScreenRoute] so Koko's starter tabs are never reachable on Desktop.
 */
@Composable
private fun ShopNavigation() {
    val authRepository = koinInject<AuthRepository>()
    val backStack =
        rememberSerializable(serializer = SnapshotStateListSerializer<ScreenRoute>()) {
            mutableStateListOf<ScreenRoute>(ShopLoginScreenRoute())
        }

    fun replaceRoot(route: ScreenRoute) {
        if (backStack.isEmpty()) {
            backStack.add(route)
        } else {
            backStack[0] = route
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        }
    }

    LaunchedEffect(authRepository) {
        authRepository.sessionExpired.collect {
            replaceRoot(ShopLoginScreenRoute(sessionExpired = true))
        }
    }

    val saveableDecorator = rememberSaveableStateHolderNavEntryDecorator<ScreenRoute>()
    val viewModelDecorator = rememberViewModelStoreNavEntryDecorator<ScreenRoute>()
    val decorators: List<NavEntryDecorator<ScreenRoute>> =
        remember(saveableDecorator, viewModelDecorator) {
            listOf(saveableDecorator, viewModelDecorator)
        }

    val entryProvider =
        remember(authRepository) {
            entryProvider<ScreenRoute> {
                entry<ShopLoginScreenRoute> { key ->
                    val viewModel =
                        koinViewModel<ShopLoginViewModel>(
                            parameters = { parametersOf(key.sessionExpired) },
                        )
                    ShopLoginScreen(
                        viewModel = viewModel,
                        onLoginSuccess = { replaceRoot(ShopDashboardScreenRoute) },
                    )
                }

                entry<ShopDashboardScreenRoute> {
                    val viewModel = koinViewModel<ShopDashboardViewModel>()
                    val menuViewModel = koinViewModel<ShopMenuViewModel>()
                    ShopDashboardScreen(
                        viewModel = viewModel,
                        menuViewModel = menuViewModel,
                        onLoggedOut = { replaceRoot(ShopLoginScreenRoute()) },
                    )
                }
            }
        }

    val entries =
        rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators = decorators,
            entryProvider = entryProvider,
        )

    NavDisplay(
        entries = entries,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        },
    )
}

/**
 * Android-only buyer navigation host. Registers only buyer routes so Koko's starter tabs
 * are never reachable on Android.
 */
@Composable
private fun BuyerNavigation() {
    val authRepository = koinInject<AuthRepository>()
    val backStack =
        rememberSerializable(serializer = SnapshotStateListSerializer<ScreenRoute>()) {
            mutableStateListOf<ScreenRoute>(BuyerLoginScreenRoute())
        }

    fun replaceRoot(route: ScreenRoute) {
        if (backStack.isEmpty()) {
            backStack.add(route)
        } else {
            backStack[0] = route
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        }
    }

    LaunchedEffect(authRepository) {
        authRepository.sessionExpired.collect {
            replaceRoot(BuyerLoginScreenRoute(sessionExpired = true))
        }
    }

    val saveableDecorator = rememberSaveableStateHolderNavEntryDecorator<ScreenRoute>()
    val viewModelDecorator = rememberViewModelStoreNavEntryDecorator<ScreenRoute>()
    val decorators: List<NavEntryDecorator<ScreenRoute>> =
        remember(saveableDecorator, viewModelDecorator) {
            listOf(saveableDecorator, viewModelDecorator)
        }

    val entryProvider =
        remember(authRepository) {
            entryProvider<ScreenRoute> {
                entry<BuyerLoginScreenRoute> { key ->
                    val viewModel =
                        koinViewModel<BuyerLoginViewModel>(
                            parameters = { parametersOf(key.sessionExpired) },
                        )
                    BuyerLoginScreen(
                        viewModel = viewModel,
                        onLoginSuccess = { replaceRoot(ShopListScreenRoute) },
                    )
                }

                entry<ShopListScreenRoute> {
                    val viewModel = koinViewModel<ShopListViewModel>()
                    ShopListScreen(
                        viewModel = viewModel,
                        onShopClick = { shopId -> backStack.add(ShopDetailScreenRoute(shopId)) },
                        onMyOrdersClick = {
                            if (backStack.lastOrNull() != MyOrdersScreenRoute) {
                                backStack.add(MyOrdersScreenRoute)
                            }
                        },
                        onLoggedOut = { replaceRoot(BuyerLoginScreenRoute()) },
                    )
                }

                entry<ShopDetailScreenRoute> { key ->
                    val viewModel =
                        koinViewModel<ShopDetailViewModel>(
                            parameters = { parametersOf(key.shopId) },
                        )
                    ShopDetailScreen(
                        viewModel = viewModel,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeLastOrNull()
                            }
                        },
                        onViewCart = {
                            if (backStack.lastOrNull() != CartScreenRoute) {
                                backStack.add(CartScreenRoute)
                            }
                        },
                    )
                }

                entry<CartScreenRoute> {
                    val viewModel = koinViewModel<CartViewModel>()
                    CartScreen(
                        viewModel = viewModel,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeLastOrNull()
                            }
                        },
                        onBrowseShops = {
                            if (backStack.firstOrNull() == ShopListScreenRoute) {
                                while (backStack.size > 1) {
                                    backStack.removeLastOrNull()
                                }
                            } else {
                                replaceRoot(ShopListScreenRoute)
                            }
                        },
                        onOrderPlaced = { orderId ->
                            navigateToOrderStatusReplacingCart(backStack, orderId)
                        },
                    )
                }

                entry<OrderStatusScreenRoute> { key ->
                    val viewModel =
                        koinViewModel<OrderStatusViewModel>(
                            parameters = { parametersOf(key.orderId) },
                        )
                    OrderStatusScreen(
                        viewModel = viewModel,
                        onBackToShops = {
                            if (backStack.firstOrNull() == ShopListScreenRoute) {
                                while (backStack.size > 1) {
                                    backStack.removeLastOrNull()
                                }
                            } else {
                                replaceRoot(ShopListScreenRoute)
                            }
                        },
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeLastOrNull()
                            }
                        },
                    )
                }

                entry<MyOrdersScreenRoute> {
                    val viewModel = koinViewModel<MyOrdersViewModel>()
                    MyOrdersScreen(
                        viewModel = viewModel,
                        onBack = {
                            if (backStack.size > 1) {
                                backStack.removeLastOrNull()
                            }
                        },
                        onOrderClick = { orderId ->
                            backStack.add(OrderStatusScreenRoute(orderId))
                        },
                        onNavigateToCart = {
                            if (backStack.lastOrNull() != CartScreenRoute) {
                                backStack.add(CartScreenRoute)
                            }
                        },
                    )
                }
            }
        }

    val entries =
        rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators = decorators,
            entryProvider = entryProvider,
        )

    NavDisplay(
        entries = entries,
        onBack = {
            if (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        },
    )
}

/**
 * Replaces the cart (and any intermediate shop detail entry) so System Back from the order
 * status screen returns directly to [ShopListScreenRoute].
 */
internal fun navigateToOrderStatusReplacingCart(
    backStack: MutableList<ScreenRoute>,
    orderId: String,
) {
    if (backStack.isEmpty()) {
        backStack.add(ShopListScreenRoute)
    } else {
        backStack[0] = ShopListScreenRoute
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }
    backStack.add(OrderStatusScreenRoute(orderId))
}
