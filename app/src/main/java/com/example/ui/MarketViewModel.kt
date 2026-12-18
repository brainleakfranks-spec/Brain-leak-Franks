package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.CartLineItem
import com.example.data.DeliveryLocationInfo
import com.example.data.MarketRepository
import com.example.data.OrderEntity
import com.example.data.SavedCustomerInfo
import com.example.data.ShopConfig
import com.example.data.ShopPreferences
import com.example.data.VegetableCategory
import com.example.data.VegetableEntity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    SHOP("Market"),
    TRACK("Orders"),
    PRICES("Prices")
}

data class MarketUiState(
    val vegetables: List<VegetableEntity> = emptyList(),
    val filteredVegetables: List<VegetableEntity> = emptyList(),
    val cartItems: List<CartLineItem> = emptyList(),
    val cartQtyByVegId: Map<Int, Double> = emptyMap(),
    val orders: List<OrderEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: VegetableCategory = VegetableCategory.ALL,
    val selectedTab: AppTab = AppTab.SHOP,
    val isCartOpen: Boolean = false,
    val isPriceEditorUnlocked: Boolean = false,
    val isCheckingLocation: Boolean = false,
    val deliveryLocation: DeliveryLocationInfo = DeliveryLocationInfo(),
    val savedCustomerInfo: SavedCustomerInfo = SavedCustomerInfo(),
    val shopConfig: ShopConfig = ShopConfig(),
    val lastPlacedOrder: OrderEntity? = null,
    val isLoading: Boolean = true
) {
    val cartItemCount: Int get() = cartItems.size
    val cartSubtotal: Int get() = cartItems.sumOf { it.lineTotal }
    val deliveryFee: Int get() = MarketRepository.deliveryFeeFor(cartSubtotal)
    val cartTotal: Int get() = cartSubtotal + deliveryFee
    val freeDeliveryRemaining: Int
        get() = (MarketRepository.FREE_DELIVERY_THRESHOLD - cartSubtotal).coerceAtLeast(0)
}

sealed interface MarketEvent {
    data class Toast(val message: String) : MarketEvent
    data class LaunchWhatsApp(val message: String, val phoneDigits: String) : MarketEvent
}

private data class LocalUiFlags(
    val searchQuery: String = "",
    val selectedCategory: VegetableCategory = VegetableCategory.ALL,
    val selectedTab: AppTab = AppTab.SHOP,
    val isCartOpen: Boolean = false,
    val isPriceEditorUnlocked: Boolean = false,
    val isCheckingLocation: Boolean = false,
    val lastPlacedOrder: OrderEntity? = null
)

class MarketViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val preferences = ShopPreferences(application)
    private val repository = MarketRepository(
        context = application,
        vegetableDao = database.vegetableDao(),
        cartDao = database.cartDao(),
        orderDao = database.orderDao(),
        preferences = preferences
    )

    private val localFlags = MutableStateFlow(LocalUiFlags())
    private val _events = MutableSharedFlow<MarketEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<MarketEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    private val coreDataFlow = combine(
        repository.vegetables,
        repository.cartItems,
        repository.orders,
        repository.deliveryLocation,
        repository.customerInfo
    ) { veggies, cart, orders, location, customer ->
        CoreDataBundle(veggies, cart, orders, location, customer)
    }

    val uiState: StateFlow<MarketUiState> = combine(
        coreDataFlow,
        repository.shopConfig,
        localFlags
    ) { data, config, flags ->
        val query = flags.searchQuery.trim()
        val filtered = data.vegetables.filter { veg ->
            val matchesCategory = flags.selectedCategory == VegetableCategory.ALL ||
                veg.category.equals(flags.selectedCategory.label, ignoreCase = true)
            val matchesQuery = query.isEmpty() ||
                veg.name.contains(query, ignoreCase = true) ||
                veg.tamilName.contains(query, ignoreCase = true) ||
                veg.category.contains(query, ignoreCase = true)
            matchesCategory && matchesQuery
        }
        MarketUiState(
            vegetables = data.vegetables,
            filteredVegetables = filtered,
            cartItems = data.cartItems,
            cartQtyByVegId = data.cartItems.associate { it.vegetable.id to it.quantityKg },
            orders = data.orders,
            searchQuery = flags.searchQuery,
            selectedCategory = flags.selectedCategory,
            selectedTab = flags.selectedTab,
            isCartOpen = flags.isCartOpen,
            isPriceEditorUnlocked = flags.isPriceEditorUnlocked,
            isCheckingLocation = flags.isCheckingLocation,
            deliveryLocation = data.deliveryLocation,
            savedCustomerInfo = data.customerInfo,
            shopConfig = config,
            lastPlacedOrder = flags.lastPlacedOrder,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MarketUiState()
    )

    private data class CoreDataBundle(
        val vegetables: List<VegetableEntity>,
        val cartItems: List<CartLineItem>,
        val orders: List<OrderEntity>,
        val deliveryLocation: DeliveryLocationInfo,
        val customerInfo: SavedCustomerInfo
    )

    fun selectTab(tab: AppTab) {
        localFlags.update { it.copy(selectedTab = tab) }
    }

    fun updateSearch(query: String) {
        localFlags.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: VegetableCategory) {
        localFlags.update { it.copy(selectedCategory = category) }
    }

    fun setCartOpen(open: Boolean) {
        localFlags.update { it.copy(isCartOpen = open) }
    }

    fun stepForVegetable(veg: VegetableEntity): Double {
        return when {
            veg.name in setOf("Curry Leaves", "Ginger", "Garlic", "Green Chilli") -> 0.25
            else -> 0.5
        }
    }

    fun incrementCart(veg: VegetableEntity) {
        viewModelScope.launch {
            val step = stepForVegetable(veg)
            val alreadyInCart = uiState.value.cartQtyByVegId.containsKey(veg.id)
            repository.adjustCartQuantity(veg.id, step)
            if (!alreadyInCart) {
                _events.tryEmit(MarketEvent.Toast("Added ${veg.name} to basket"))
            }
        }
    }

    fun decrementCart(veg: VegetableEntity) {
        viewModelScope.launch {
            val step = stepForVegetable(veg)
            repository.adjustCartQuantity(veg.id, -step)
        }
    }

    fun removeFromCart(vegetableId: Int) {
        viewModelScope.launch {
            repository.removeFromCart(vegetableId)
        }
    }

    fun savePhotoForVegetable(vegetable: VegetableEntity, uri: Uri) {
        viewModelScope.launch {
            val saved = repository.saveVegetablePhoto(vegetable.id, vegetable.customPhotoPath, uri)
            if (saved) {
                _events.tryEmit(MarketEvent.Toast("Saved photo for ${vegetable.name}"))
            } else {
                _events.tryEmit(MarketEvent.Toast("Could not load that image. Please try another."))
            }
        }
    }

    fun removePhotoForVegetable(vegetable: VegetableEntity) {
        viewModelScope.launch {
            repository.removeVegetablePhoto(vegetable.id, vegetable.customPhotoPath)
            _events.tryEmit(MarketEvent.Toast("Removed custom photo for ${vegetable.name}"))
        }
    }

    fun setCheckingLocation(checking: Boolean) {
        localFlags.update { it.copy(isCheckingLocation = checking) }
    }

    fun saveDeliveryLocation(message: String, areaLabel: String, inServiceArea: Boolean) {
        viewModelScope.launch {
            repository.saveDeliveryLocation(message, areaLabel, inServiceArea)
            localFlags.update { it.copy(isCheckingLocation = false) }
            _events.tryEmit(MarketEvent.Toast(if (inServiceArea) "Delivery available in your area!" else "Location saved"))
        }
    }

    fun placeOrderAndLaunchWhatsApp(name: String, phone: String, address: String) {
        val snapshot = uiState.value
        if (snapshot.cartItems.isEmpty()) {
            _events.tryEmit(MarketEvent.Toast("Add at least one vegetable first"))
            return
        }
        viewModelScope.launch {
            val order = repository.placeOrder(
                customerName = name,
                customerPhone = phone,
                customerAddress = address,
                cartLines = snapshot.cartItems,
                deliveryFee = snapshot.deliveryFee
            )
            localFlags.update {
                it.copy(
                    isCartOpen = false,
                    selectedTab = AppTab.TRACK,
                    lastPlacedOrder = order
                )
            }
            val message = repository.buildWhatsAppMessage(order)
            _events.tryEmit(MarketEvent.Toast("Order ${order.orderId} saved"))
            _events.tryEmit(
                MarketEvent.LaunchWhatsApp(
                    message = message,
                    phoneDigits = snapshot.shopConfig.whatsAppNumber
                )
            )
        }
    }

    fun resendOrderOnWhatsApp(order: OrderEntity) {
        val message = repository.buildWhatsAppMessage(order)
        _events.tryEmit(
            MarketEvent.LaunchWhatsApp(
                message = message,
                phoneDigits = uiState.value.shopConfig.whatsAppNumber
            )
        )
    }

    fun advanceOrderStatus(order: OrderEntity) {
        viewModelScope.launch {
            repository.advanceOrderStatus(order)
            _events.tryEmit(MarketEvent.Toast("Updated status for ${order.orderId}"))
        }
    }

    fun deleteOrder(order: OrderEntity) {
        viewModelScope.launch {
            repository.deleteOrder(order.orderId)
            _events.tryEmit(MarketEvent.Toast("Removed order ${order.orderId}"))
        }
    }

    fun createShopPassword(password: String, onResult: (Boolean, String?) -> Unit) {
        if (password.length < 4) {
            onResult(false, "Use at least 4 characters for your shop password.")
            return
        }
        viewModelScope.launch {
            repository.setShopPassword(password)
            localFlags.update { it.copy(isPriceEditorUnlocked = true) }
            onResult(true, null)
            _events.tryEmit(MarketEvent.Toast("Shop password created & unlocked"))
        }
    }

    fun unlockPriceEditor(password: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val ok = repository.verifyShopPassword(password)
            if (ok) {
                localFlags.update { it.copy(isPriceEditorUnlocked = true) }
                onResult(true, null)
            } else {
                onResult(false, "Incorrect password. Please try again.")
            }
        }
    }

    fun lockPriceEditor() {
        localFlags.update { it.copy(isPriceEditorUnlocked = false) }
    }

    fun saveAllPrices(prices: Map<Int, Int>) {
        viewModelScope.launch {
            repository.updatePrices(prices)
            _events.tryEmit(MarketEvent.Toast("All vegetable prices updated"))
        }
    }

    fun resetAllPrices() {
        viewModelScope.launch {
            repository.resetPricesToDefault()
            _events.tryEmit(MarketEvent.Toast("Restored sample market rates"))
        }
    }

    fun saveWhatsAppNumber(number: String) {
        viewModelScope.launch {
            repository.saveWhatsAppNumber(number)
            val cleaned = number.filter { it.isDigit() }
            val msg = if (cleaned.isEmpty()) "WhatsApp chooser enabled" else "Saved shop WhatsApp number"
            _events.tryEmit(MarketEvent.Toast(msg))
        }
    }
}
