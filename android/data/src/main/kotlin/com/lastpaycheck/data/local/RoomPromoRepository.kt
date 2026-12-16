package com.lastpaycheck.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import com.lastpaycheck.data.promo.SignedPromoVerifier
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.PromoCheck
import com.lastpaycheck.domain.model.PromoFailure
import com.lastpaycheck.domain.repository.PromoRedemption
import com.lastpaycheck.domain.repository.PromoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Entity(tableName = "promo_redemption")
@kotlinx.serialization.Serializable
internal data class PromoRow(
    @PrimaryKey val campaignId: String,
    val sessionId: String,
    val amountMinor: Long,
    val gameMillis: Long
)

@Dao internal interface PromoDao {
    @Query("SELECT * FROM promo_redemption WHERE campaignId = :id")
    suspend fun find(id: String): PromoRow?

    @Insert suspend fun insert(row: PromoRow)

    @Query("SELECT * FROM promo_redemption ORDER BY gameMillis DESC, campaignId")
    suspend fun all(): List<PromoRow>
}

internal class RoomPromoRepository(
    private val context: Context,
    private val dao: PromoDao
) : PromoRepository {
    private val verifier by lazy {
        SignedPromoVerifier(
            context.assets.open("promos/issuer-public.pem").bufferedReader().use {
                it.readText()
            }
        )
    }
    override suspend fun verify(raw: String): PromoCheck = try {
        withContext(Dispatchers.IO) {
            val text = raw.trim()
            val token = if (text.uppercase(java.util.Locale.ROOT) == "WELCOME100") {
                context.assets.open(
                    "promos/WELCOME100.token.txt"
                ).bufferedReader().use { it.readText() }
            } else {
                text
            }
            val result = verifier.verify(token, System.currentTimeMillis())
            if (result is PromoCheck.Verified && dao.find(result.campaign.id) != null) {
                PromoCheck.Rejected(PromoFailure.ALREADY_USED)
            } else {
                result
            }
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: java.io.IOException) {
        PromoCheck.Rejected(PromoFailure.UNAVAILABLE)
    } catch (_: android.database.sqlite.SQLiteException) {
        PromoCheck.Rejected(PromoFailure.UNAVAILABLE)
    }
    override suspend fun history(): DomainResult<List<PromoRedemption>> = try {
        DomainResult.Success(
            dao.all().map {
                PromoRedemption(it.campaignId, it.sessionId, it.amountMinor, it.gameMillis)
            }
        )
    } catch (_: android.database.sqlite.SQLiteException) {
        DomainResult.Failure(GameError.StorageFailure)
    }
}
