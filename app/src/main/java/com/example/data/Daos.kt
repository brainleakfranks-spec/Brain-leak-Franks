package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface VegetableDao {
    @Query("SELECT * FROM vegetables ORDER BY id ASC")
    fun observeAll(): Flow<List<VegetableEntity>>

    @Query("SELECT COUNT(*) FROM vegetables")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<VegetableEntity>)

    @Query("UPDATE vegetables SET pricePerKg = :price WHERE id = :id")
    suspend fun updatePrice(id: Int, price: Int)

    @Query("UPDATE vegetables SET customPhotoPath = :path WHERE id = :id")
    suspend fun updatePhotoPath(id: Int, path: String?)

    @Query("UPDATE vegetables SET pricePerKg = defaultPricePerKg")
    suspend fun resetAllPricesToDefault()

    @Transaction
    suspend fun updatePrices(prices: Map<Int, Int>) {
        prices.forEach { (id, price) ->
            updatePrice(id, price.coerceAtLeast(1))
        }
    }
}

@Dao
interface CartDao {
    @Query("SELECT * FROM cart_items")
    fun observeAll(): Flow<List<CartItemEntity>>

    @Query("SELECT * FROM cart_items WHERE vegetableId = :id LIMIT 1")
    suspend fun getById(id: Int): CartItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CartItemEntity)

    @Query("DELETE FROM cart_items WHERE vegetableId = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM cart_items")
    suspend fun clearAll()
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<OrderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(order: OrderEntity)

    @Query("UPDATE orders SET statusCode = :statusCode WHERE orderId = :orderId")
    suspend fun updateStatus(orderId: String, statusCode: String)

    @Query("DELETE FROM orders WHERE orderId = :orderId")
    suspend fun deleteById(orderId: String)
}
