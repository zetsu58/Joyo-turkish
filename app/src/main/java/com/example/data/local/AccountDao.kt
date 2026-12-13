package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Transaction
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeUserWithInterests(userId: String): Flow<UserWithInterests?>

    @Transaction
    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserWithInterests(userId: String): UserWithInterests?

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE googleId = :googleId LIMIT 1")
    suspend fun getUserByGoogleId(googleId: String): UserEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertInterests(interests: List<InterestEntity>)

    @Query("DELETE FROM user_interests WHERE userId = :userId")
    suspend fun clearUserInterests(userId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserInterests(crossRefs: List<UserInterestCrossRef>)

    @Transaction
    suspend fun replaceUserInterests(userId: String, interestNames: List<String>) {
        val entities = interestNames.map { name ->
            InterestEntity(id = name.lowercase(), name = name)
        }
        if (entities.isNotEmpty()) {
            insertInterests(entities)
        }
        clearUserInterests(userId)
        if (entities.isNotEmpty()) {
            insertUserInterests(
                entities.map { UserInterestCrossRef(userId = userId, interestId = it.id) }
            )
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerificationCode(code: VerificationCodeEntity)

    @Query(
        "SELECT * FROM verification_codes " +
            "WHERE userId = :userId AND purpose = :purpose AND consumed = 0 " +
            "ORDER BY expiresAtMillis DESC LIMIT 1"
    )
    suspend fun getLatestVerificationCode(userId: String, purpose: String): VerificationCodeEntity?

    @Query("UPDATE verification_codes SET consumed = 1 WHERE id = :codeId")
    suspend fun markVerificationCodeConsumed(codeId: String)

    @Query("UPDATE verification_codes SET attempts = attempts + 1 WHERE id = :codeId")
    suspend fun incrementVerificationAttempts(codeId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: SessionEntity)

    @Query("SELECT * FROM active_sessions WHERE userId = :userId LIMIT 1")
    suspend fun getActiveSession(userId: String): SessionEntity?

    @Query("DELETE FROM active_sessions WHERE userId = :userId")
    suspend fun deleteActiveSession(userId: String)

    @Query("DELETE FROM users WHERE status = 'PENDING_DELETION' AND deletionScheduledAtMillis IS NOT NULL AND deletionScheduledAtMillis <= :nowMillis")
    suspend fun purgeExpiredDeletions(nowMillis: Long): Int
}
