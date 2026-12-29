package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.security.MessageDigest

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val avatarIconIndex: Int = 0,
    val avatarColorIndex: Int = 0,
    val pinHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastActiveAt: Long = System.currentTimeMillis()
) {
    val isPinLocked: Boolean
        get() = !pinHash.isNullOrBlank()
}

data class ProfileWithBookCount(
    @Embedded val profile: UserProfileEntity,
    val bookCount: Int
)

object ProfilePinHasher {
    private const val SALT_PREFIX = "inkwell_profile_pin_v1"

    fun hashPin(pin: String, saltToken: Long): String {
        val cleaned = pin.trim()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$SALT_PREFIX:$saltToken:$cleaned".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, saltToken: Long, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return true
        val candidate = hashPin(pin, saltToken)
        return MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }
}
