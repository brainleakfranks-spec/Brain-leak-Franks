package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class MarketRepository(
    private val context: Context,
    private val vegetableDao: VegetableDao,
    private val cartDao: CartDao,
    private val orderDao: OrderDao,
    private val preferences: ShopPreferences
) {
    val vegetables: Flow<List<VegetableEntity>> = vegetableDao.observeAll()
    val orders: Flow<List<OrderEntity>> = orderDao.observeAll()
    val customerInfo: Flow<SavedCustomerInfo> = preferences.customerInfoFlow
    val deliveryLocation: Flow<DeliveryLocationInfo> = preferences.deliveryLocationFlow
    val shopConfig: Flow<ShopConfig> = preferences.shopConfigFlow

    val cartItems: Flow<List<CartLineItem>> = combine(
        vegetableDao.observeAll(),
        cartDao.observeAll()
    ) { veggies, cartRows ->
        val map = veggies.associateBy { it.id }
        cartRows.mapNotNull { row ->
            map[row.vegetableId]?.let { veg -> CartLineItem(veg, row.quantityKg) }
        }.sortedBy { it.vegetable.name }
    }

    suspend fun ensureSeeded() {
        if (vegetableDao.count() == 0) {
            vegetableDao.insertAll(SeedCatalog.vegetables)
        }
    }

    suspend fun adjustCartQuantity(vegetableId: Int, deltaKg: Double) {
        val existing = cartDao.getById(vegetableId)?.quantityKg ?: 0.0
        val next = kotlin.math.round((existing + deltaKg) * 100) / 100.0
        if (next <= 0.01) {
            cartDao.deleteById(vegetableId)
        } else {
            cartDao.upsert(CartItemEntity(vegetableId, next.coerceAtMost(25.0)))
        }
    }

    suspend fun removeFromCart(vegetableId: Int) {
        cartDao.deleteById(vegetableId)
    }

    suspend fun clearCart() {
        cartDao.clearAll()
    }

    suspend fun saveVegetablePhoto(vegetableId: Int, oldPath: String?, uri: Uri): Boolean {
        val savedPath = ImageStorageHelper.savePickedPhoto(context, vegetableId, uri)
            ?: return false
        ImageStorageHelper.deletePhoto(oldPath)
        vegetableDao.updatePhotoPath(vegetableId, savedPath)
        return true
    }

    suspend fun removeVegetablePhoto(vegetableId: Int, currentPath: String?) {
        ImageStorageHelper.deletePhoto(currentPath)
        vegetableDao.updatePhotoPath(vegetableId, null)
    }

    suspend fun updatePrices(prices: Map<Int, Int>) {
        vegetableDao.updatePrices(prices)
    }

    suspend fun resetPricesToDefault() {
        vegetableDao.resetAllPricesToDefault()
    }

    suspend fun placeOrder(
        customerName: String,
        customerPhone: String,
        customerAddress: String,
        cartLines: List<CartLineItem>,
        deliveryFee: Int
    ): OrderEntity {
        val subtotal = cartLines.sumOf { it.lineTotal }
        val total = subtotal + deliveryFee
        val codeSuffix = Random.nextInt(1000, 9999)
        val orderId = "NGP-$codeSuffix"
        val snapshots = cartLines.map {
            OrderItemSnapshot(
                vegetableId = it.vegetable.id,
                name = it.vegetable.name,
                tamilName = it.vegetable.tamilName,
                quantityKg = it.quantityKg,
                pricePerKg = it.vegetable.pricePerKg
            )
        }
        val order = OrderEntity(
            orderId = orderId,
            customerName = customerName.trim(),
            customerPhone = customerPhone.trim(),
            customerAddress = customerAddress.trim(),
            itemsJson = OrderItemsCodec.encode(snapshots),
            subtotalInr = subtotal,
            deliveryFeeInr = deliveryFee,
            totalInr = total,
            statusCode = OrderStatus.PLACED.code,
            createdAtMillis = System.currentTimeMillis()
        )
        orderDao.insert(order)
        preferences.saveCustomerInfo(customerName, customerPhone, customerAddress)
        cartDao.clearAll()
        return order
    }

    suspend fun advanceOrderStatus(order: OrderEntity) {
        val next = OrderStatus.fromCode(order.statusCode).next() ?: return
        orderDao.updateStatus(order.orderId, next.code)
    }

    suspend fun deleteOrder(orderId: String) {
        orderDao.deleteById(orderId)
    }

    suspend fun saveDeliveryLocation(message: String, areaLabel: String, inServiceArea: Boolean) {
        preferences.saveDeliveryLocation(message, areaLabel, inServiceArea)
    }

    suspend fun setShopPassword(password: String) = preferences.setShopPassword(password)
    suspend fun verifyShopPassword(password: String) = preferences.verifyShopPassword(password)
    suspend fun saveWhatsAppNumber(number: String) = preferences.saveWhatsAppNumber(number)

    fun buildWhatsAppMessage(order: OrderEntity): String {
        val items = OrderItemsCodec.decode(order.itemsJson)
        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
            .format(Date(order.createdAtMillis))
        return buildString {
            appendLine("🥬 *Nagapattinam Fresh Order*")
            appendLine("Order ID: *${order.orderId}*")
            appendLine("Date: $dateStr")
            appendLine()
            appendLine("*Items:*")
            items.forEach { item ->
                appendLine("• ${item.name} (${item.tamilName}) — ${formatQuantityKg(item.quantityKg)} × ₹${item.pricePerKg} = ₹${item.lineTotal}")
            }
            appendLine()
            appendLine("Subtotal: ₹${order.subtotalInr}")
            appendLine("Delivery: ${if (order.deliveryFeeInr == 0) "FREE" else "₹${order.deliveryFeeInr}"}")
            appendLine("*Total: ₹${order.totalInr}*")
            appendLine()
            appendLine("*Delivery Details:*")
            appendLine("Name: ${order.customerName}")
            appendLine("Phone: ${order.customerPhone}")
            appendLine("Address: ${order.customerAddress}")
        }
    }

    companion object {
        const val FREE_DELIVERY_THRESHOLD = 300
        const val STANDARD_DELIVERY_FEE = 25

        fun deliveryFeeFor(subtotal: Int): Int =
            if (subtotal <= 0 || subtotal >= FREE_DELIVERY_THRESHOLD) 0 else STANDARD_DELIVERY_FEE
    }
}
