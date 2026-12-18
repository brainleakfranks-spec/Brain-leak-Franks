package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

private val Context.shopDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nagapattinam_fresh_prefs"
)

data class SavedCustomerInfo(
    val name: String = "",
    val phone: String = "",
    val address: String = ""
)

data class DeliveryLocationInfo(
    val message: String = "Set your delivery area to check availability.",
    val areaLabel: String = "",
    val isInServiceArea: Boolean? = null
)

data class ShopConfig(
    val hasPasswordSet: Boolean = false,
    val whatsAppNumber: String = ""
)

class ShopPreferences(private val context: Context) {
    private object Keys {
        val PASSWORD_HASH = stringPreferencesKey("shop_password_hash")
        val PASSWORD_SALT = stringPreferencesKey("shop_password_salt")
        val WHATSAPP_NUMBER = stringPreferencesKey("shop_whatsapp_number")
        val CUSTOMER_NAME = stringPreferencesKey("customer_name")
        val CUSTOMER_PHONE = stringPreferencesKey("customer_phone")
        val CUSTOMER_ADDRESS = stringPreferencesKey("customer_address")
        val LOCATION_MESSAGE = stringPreferencesKey("location_message")
        val LOCATION_AREA = stringPreferencesKey("location_area")
        val LOCATION_VERIFIED = booleanPreferencesKey("location_verified")
        val LOCATION_HAS_CHECKED = booleanPreferencesKey("location_has_checked")
    }

    val customerInfoFlow: Flow<SavedCustomerInfo> = context.shopDataStore.data.map { prefs ->
        SavedCustomerInfo(
            name = prefs[Keys.CUSTOMER_NAME].orEmpty(),
            phone = prefs[Keys.CUSTOMER_PHONE].orEmpty(),
            address = prefs[Keys.CUSTOMER_ADDRESS].orEmpty()
        )
    }

    val deliveryLocationFlow: Flow<DeliveryLocationInfo> = context.shopDataStore.data.map { prefs ->
        val checked = prefs[Keys.LOCATION_HAS_CHECKED] ?: false
        DeliveryLocationInfo(
            message = prefs[Keys.LOCATION_MESSAGE] ?: "Set your delivery area to check availability.",
            areaLabel = prefs[Keys.LOCATION_AREA].orEmpty(),
            isInServiceArea = if (checked) prefs[Keys.LOCATION_VERIFIED] ?: false else null
        )
    }

    val shopConfigFlow: Flow<ShopConfig> = context.shopDataStore.data.map { prefs ->
        ShopConfig(
            hasPasswordSet = !prefs[Keys.PASSWORD_HASH].isNullOrEmpty(),
            whatsAppNumber = prefs[Keys.WHATSAPP_NUMBER].orEmpty()
        )
    }

    suspend fun saveCustomerInfo(name: String, phone: String, address: String) {
        context.shopDataStore.edit { prefs ->
            prefs[Keys.CUSTOMER_NAME] = name.trim()
            prefs[Keys.CUSTOMER_PHONE] = phone.trim()
            prefs[Keys.CUSTOMER_ADDRESS] = address.trim()
        }
    }

    suspend fun saveDeliveryLocation(message: String, areaLabel: String, inServiceArea: Boolean) {
        context.shopDataStore.edit { prefs ->
            prefs[Keys.LOCATION_MESSAGE] = message
            prefs[Keys.LOCATION_AREA] = areaLabel
            prefs[Keys.LOCATION_VERIFIED] = inServiceArea
            prefs[Keys.LOCATION_HAS_CHECKED] = true
        }
    }

    suspend fun saveWhatsAppNumber(number: String) {
        val digitsOnly = number.filter { it.isDigit() }
        context.shopDataStore.edit { prefs ->
            prefs[Keys.WHATSAPP_NUMBER] = digitsOnly
        }
    }

    suspend fun setShopPassword(rawPassword: String) {
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = hashPassword(rawPassword, salt)
        context.shopDataStore.edit { prefs ->
            prefs[Keys.PASSWORD_SALT] = salt
            prefs[Keys.PASSWORD_HASH] = hash
        }
    }

    suspend fun verifyShopPassword(rawPassword: String): Boolean {
        val prefs = context.shopDataStore.data.first()
        val storedHash = prefs[Keys.PASSWORD_HASH] ?: return false
        val storedSalt = prefs[Keys.PASSWORD_SALT] ?: return false
        val computed = hashPassword(rawPassword, storedSalt)
        return MessageDigest.isEqual(
            storedHash.toByteArray(Charsets.UTF_8),
            computed.toByteArray(Charsets.UTF_8)
        )
    }

    private fun hashPassword(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$password".toByteArray(Charsets.UTF_8)
        val hashed = digest.digest(input)
        return Base64.encodeToString(hashed, Base64.NO_WRAP)
    }
}
