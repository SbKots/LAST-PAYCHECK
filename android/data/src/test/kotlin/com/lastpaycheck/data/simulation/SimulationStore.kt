package com.lastpaycheck.data.simulation

import com.lastpaycheck.data.local.StoredGameSession
import com.lastpaycheck.data.local.toDomain
import com.lastpaycheck.data.local.toStored
import com.lastpaycheck.domain.model.CommittedOperation
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.FinancialTransaction
import com.lastpaycheck.domain.model.GameError
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OperationReceipt
import com.lastpaycheck.domain.model.SessionRevision
import com.lastpaycheck.domain.repository.CheckpointChoice
import com.lastpaycheck.domain.repository.GameSessionRepository
import kotlinx.serialization.json.Json

internal class SimulationStore : GameSessionRepository {
    private data class Snapshot(
        val json: String,
        val records: List<FinancialTransaction>,
        val receipts: Map<OperationKey, OperationReceipt>
    )
    private var current: Snapshot? = null
    private var previous: Snapshot? = null
    val snapshotJson get() = checkNotNull(current).json
    val records get() = current?.records.orEmpty()
    private fun Snapshot.session() = Json.decodeFromString<StoredGameSession>(json).toDomain()
    private fun snapshot(
        session: GameSession,
        records: List<FinancialTransaction>,
        receipts: Map<OperationKey, OperationReceipt>
    ): Snapshot {
        check(session.isValid()) { "Invalid simulation snapshot: $session" }
        val json = Json.encodeToString(StoredGameSession.serializer(), session.toStored())
        check(Json.decodeFromString<StoredGameSession>(json).toDomain() == session)
        return Snapshot(json, records, receipts)
    }
    override suspend fun load(choice: CheckpointChoice): DomainResult<GameSession> =
        (if (choice == CheckpointChoice.LATEST) current else previous)?.session()?.let {
            DomainResult.Success(it)
        } ?: DomainResult.Failure(GameError.NoSession)
    override suspend fun restorePrevious(checkpoint: SessionRevision): DomainResult<GameSession> {
        val old = previous ?: return DomainResult.Failure(GameError.NoSession)
        if (old.session().identity != checkpoint) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        val restored = old.session().copy(revision = current!!.session().revision + 1)
        current = snapshot(restored, old.records, old.receipts)
        previous = null
        return DomainResult.Success(restored)
    }
    override suspend fun replace(
        expected: SessionRevision?,
        session: GameSession
    ): DomainResult<GameSession> {
        if (current?.session()?.identity != expected) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        current = snapshot(session, emptyList(), emptyMap())
        previous = null
        return DomainResult.Success(current!!.session())
    }
    override suspend fun findReceipt(key: OperationKey): DomainResult<OperationReceipt?> =
        DomainResult.Success(current?.receipts?.get(key))
    override suspend fun commit(
        expected: SessionRevision,
        key: OperationKey,
        transition: GameTransition
    ): DomainResult<CommittedOperation> {
        val old = current ?: return DomainResult.Failure(GameError.NoSession)
        old.receipts[key]?.let {
            return DomainResult.Success(
                CommittedOperation(old.session(), it)
            )
        }
        if (old.session().identity != expected) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        val saved = transition.session.copy(revision = expected.revision + 1)
        val receipt = OperationReceipt(key, saved.revision, transition.effect)
        previous = old
        current = snapshot(
            saved, old.records + transition.transactions, old.receipts + (key to receipt)
        )
        return DomainResult.Success(CommittedOperation(current!!.session(), receipt))
    }
    override suspend fun checkpoint(
        expected: SessionRevision,
        session: GameSession
    ): DomainResult<GameSession> {
        val old = current ?: return DomainResult.Failure(GameError.NoSession)
        if (old.session().identity != expected) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        previous = old
        current = snapshot(
            session.copy(revision = expected.revision + 1), old.records, old.receipts
        )
        return DomainResult.Success(current!!.session())
    }
    override suspend fun readTransactions(
        revision: SessionRevision
    ): DomainResult<List<FinancialTransaction>> = if (current?.session()?.identity == revision) {
        DomainResult.Success(records)
    } else {
        DomainResult.Failure(GameError.RevisionConflict)
    }
}
