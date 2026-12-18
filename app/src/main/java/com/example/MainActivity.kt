package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeliveryDining
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.VegetableEntity
import com.example.ui.AppTab
import com.example.ui.MarketEvent
import com.example.ui.MarketViewModel
import com.example.ui.components.MarketTopBar
import com.example.ui.screens.CartBottomSheet
import com.example.ui.screens.PriceManagerScreen
import com.example.ui.screens.ShopScreen
import com.example.ui.screens.TrackingScreen
import com.example.ui.theme.NagapattinamFreshTheme
import com.example.util.DeviceHelpers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MarketViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NagapattinamFreshTheme {
                NagapattinamFreshApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun NagapattinamFreshApp(viewModel: MarketViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingPhotoTarget by remember { mutableStateOf<VegetableEntity?>(null) }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingPhotoTarget
        pendingPhotoTarget = null
        if (uri != null && target != null) {
            viewModel.savePhotoForVegetable(target, uri)
        }
    }

    val runLocationCheck: () -> Unit = {
        viewModel.setCheckingLocation(true)
        scope.launch {
            val result = DeviceHelpers.checkDeliveryLocation(context)
            viewModel.saveDeliveryLocation(
                message = result.message,
                areaLabel = result.areaLabel,
                inServiceArea = result.inServiceArea
            )
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            runLocationCheck()
        } else {
            viewModel.saveDeliveryLocation(
                message = "Location permission skipped. Enter your Nagapattinam street address at checkout.",
                areaLabel = "",
                inServiceArea = false
            )
        }
    }

    val requestLocationCheck: () -> Unit = {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            runLocationCheck()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Back handling for secondary tabs
    BackHandler(enabled = uiState.selectedTab != AppTab.SHOP && !uiState.isCartOpen) {
        viewModel.selectTab(AppTab.SHOP)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is MarketEvent.Toast -> {
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short
                    )
                }
                is MarketEvent.LaunchWhatsApp -> {
                    val launched = DeviceHelpers.launchWhatsAppOrder(
                        context = context,
                        message = event.message,
                        phoneDigits = event.phoneDigits
                    )
                    if (!launched) {
                        snackbarHostState.showSnackbar("WhatsApp not available — order saved in Orders tab.")
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                MarketTopBar(
                    cartCount = uiState.cartItemCount,
                    onOpenCart = { viewModel.setCartOpen(true) },
                    onOpenTrack = { viewModel.selectTab(AppTab.TRACK) }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        orderCount = uiState.orders.size
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.padding(top = 12.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIcon(
                                        tab = tab,
                                        selected = selected,
                                        orderCount = uiState.orders.size
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (uiState.selectedTab) {
                        AppTab.SHOP -> ShopScreen(
                            uiState = uiState,
                            onSearchChange = viewModel::updateSearch,
                            onSelectCategory = viewModel::selectCategory,
                            onUseLocation = requestLocationCheck,
                            onIncrementCart = viewModel::incrementCart,
                            onDecrementCart = viewModel::decrementCart,
                            onPickPhoto = { veg ->
                                pendingPhotoTarget = veg
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRemovePhoto = viewModel::removePhotoForVegetable,
                            onOpenCart = { viewModel.setCartOpen(true) },
                            onOpenPrices = { viewModel.selectTab(AppTab.PRICES) }
                        )
                        AppTab.TRACK -> TrackingScreen(
                            orders = uiState.orders,
                            onResendWhatsApp = viewModel::resendOrderOnWhatsApp,
                            onAdvanceStatus = viewModel::advanceOrderStatus,
                            onDeleteOrder = viewModel::deleteOrder,
                            onGoToShop = { viewModel.selectTab(AppTab.SHOP) }
                        )
                        AppTab.PRICES -> PriceManagerScreen(
                            uiState = uiState,
                            onCreatePassword = viewModel::createShopPassword,
                            onUnlock = viewModel::unlockPriceEditor,
                            onLock = viewModel::lockPriceEditor,
                            onSavePrices = viewModel::saveAllPrices,
                            onResetPrices = viewModel::resetAllPrices,
                            onSaveWhatsAppNumber = viewModel::saveWhatsAppNumber
                        )
                    }
                }
            }
        }
    }

    if (uiState.isCartOpen) {
        CartBottomSheet(
            uiState = uiState,
            onDismiss = { viewModel.setCartOpen(false) },
            onIncrement = viewModel::incrementCart,
            onDecrement = viewModel::decrementCart,
            onRemove = viewModel::removeFromCart,
            onPlaceOrder = viewModel::placeOrderAndLaunchWhatsApp
        )
    }
}

@Composable
private fun TabIcon(
    tab: AppTab,
    selected: Boolean,
    orderCount: Int
) {
    val icon = when (tab) {
        AppTab.SHOP -> if (selected) Icons.Rounded.Storefront else Icons.Outlined.Storefront
        AppTab.TRACK -> if (selected) Icons.Rounded.DeliveryDining else Icons.Outlined.DeliveryDining
        AppTab.PRICES -> if (selected) Icons.Rounded.Key else Icons.Outlined.Key
    }
    if (tab == AppTab.TRACK && orderCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(orderCount.toString()) }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
