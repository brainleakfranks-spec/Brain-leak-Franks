package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

enum class VegetableCategory(val label: String, val emoji: String) {
    ALL("All vegetables", "🧺"),
    LEAFY_GREENS("Leafy greens", "🥬"),
    EVERYDAY("Everyday", "🍅"),
    SEASONAL("Seasonal", "🌽");

    companion object {
        fun fromLabel(label: String): VegetableCategory =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: EVERYDAY
    }
}

enum class OrderStatus(
    val code: String,
    val title: String,
    val subtitle: String,
    val stepIndex: Int
) {
    PLACED(
        code = "PLACED",
        title = "Order placed",
        subtitle = "Shared on WhatsApp · awaiting shop confirmation",
        stepIndex = 0
    ),
    PACKED(
        code = "PACKED",
        title = "Packed fresh",
        subtitle = "Handpicked and weighed at Nagapattinam market",
        stepIndex = 1
    ),
    OUT_FOR_DELIVERY(
        code = "OUT_FOR_DELIVERY",
        title = "Out for delivery",
        subtitle = "Rider heading to your doorstep",
        stepIndex = 2
    ),
    DELIVERED(
        code = "DELIVERED",
        title = "Delivered",
        subtitle = "Enjoy your fresh vegetables!",
        stepIndex = 3
    );

    fun next(): OrderStatus? = when (this) {
        PLACED -> PACKED
        PACKED -> OUT_FOR_DELIVERY
        OUT_FOR_DELIVERY -> DELIVERED
        DELIVERED -> null
    }

    companion object {
        fun fromCode(code: String): OrderStatus =
            entries.firstOrNull { it.code == code } ?: PLACED
    }
}

@Entity(tableName = "vegetables")
data class VegetableEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val tamilName: String,
    val category: String,
    val emoji: String,
    val pricePerKg: Int,
    val defaultPricePerKg: Int,
    val accentHex: Long,
    val badge: String = "",
    val customPhotoPath: String? = null
)

@Entity(tableName = "cart_items")
data class CartItemEntity(
    @PrimaryKey val vegetableId: Int,
    val quantityKg: Double
)

@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val orderId: String,
    val customerName: String,
    val customerPhone: String,
    val customerAddress: String,
    val itemsJson: String,
    val subtotalInr: Int,
    val deliveryFeeInr: Int,
    val totalInr: Int,
    val statusCode: String,
    val createdAtMillis: Long
)

data class OrderItemSnapshot(
    val vegetableId: Int,
    val name: String,
    val tamilName: String,
    val quantityKg: Double,
    val pricePerKg: Int
) {
    val lineTotal: Int get() = kotlin.math.round(quantityKg * pricePerKg).toInt()
}

data class CartLineItem(
    val vegetable: VegetableEntity,
    val quantityKg: Double
) {
    val lineTotal: Int get() = kotlin.math.round(quantityKg * vegetable.pricePerKg).toInt()
}

object OrderItemsCodec {
    fun encode(items: List<OrderItemSnapshot>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.vegetableId)
                    put("name", item.name)
                    put("tamilName", item.tamilName)
                    put("qty", item.quantityKg)
                    put("price", item.pricePerKg)
                }
            )
        }
        return array.toString()
    }

    fun decode(json: String): List<OrderItemSnapshot> {
        return runCatching {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        OrderItemSnapshot(
                            vegetableId = obj.getInt("id"),
                            name = obj.getString("name"),
                            tamilName = obj.optString("tamilName", ""),
                            quantityKg = obj.getDouble("qty"),
                            pricePerKg = obj.getInt("price")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

fun formatQuantityKg(kg: Double): String {
    val rounded = kotlin.math.round(kg * 100) / 100.0
    return if (rounded % 1.0 == 0.0) {
        "${rounded.toInt()} kg"
    } else if ((rounded * 10) % 1.0 == 0.0) {
        "${"%.1f".format(rounded)} kg"
    } else {
        "${"%.2f".format(rounded)} kg"
    }
}
