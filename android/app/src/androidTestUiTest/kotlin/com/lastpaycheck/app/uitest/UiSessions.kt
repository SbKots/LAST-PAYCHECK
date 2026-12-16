package com.lastpaycheck.app.uitest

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

internal class UiSessions(initial: GameSession? = null) : GameSessionRepository {
    private data class Stored(
        val session: GameSession,
        val transactions: List<FinancialTransaction> = emptyList(),
        val receipts: Map<OperationKey, OperationReceipt> = emptyMap()
    )

    @Volatile private var latest = initial?.let { Stored(it) }
    private var previous: Stored? = null
    var loadError: GameError? = null
    var writeError: GameError? = null
    var journalError: GameError? = null
    var receiptError: GameError? = null
    var corruptLatest = false
    var writes = 0
        private set
    val persisted get() = latest?.session
    val transactions get() = latest?.transactions.orEmpty()

    override suspend fun load(choice: CheckpointChoice): DomainResult<GameSession> {
        loadError?.let { return DomainResult.Failure(it) }
        if (choice == CheckpointChoice.LATEST && corruptLatest) {
            return DomainResult.Failure(GameError.InvalidSnapshot(previous != null))
        }
        val selected = if (choice == CheckpointChoice.LATEST) latest else previous
        return selected?.session?.let { DomainResult.Success(it) }
            ?: DomainResult.Failure(GameError.NoSession)
    }

    override suspend fun restorePrevious(checkpoint: SessionRevision): DomainResult<GameSession> {
        writeError?.let { return DomainResult.Failure(it) }
        val selected = previous ?: return DomainResult.Failure(GameError.NoSession)
        if (selected.session.identity != checkpoint) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        val revision = maxOf(latest?.session?.revision ?: 0, selected.session.revision) + 1
        val restored = selected.copy(session = selected.session.copy(revision = revision))
        latest = restored
        previous = null
        corruptLatest = false
        writes++
        return DomainResult.Success(restored.session)
    }

    override suspend fun replace(
        expected: SessionRevision?,
        session: GameSession
    ): DomainResult<GameSession> {
        writeError?.let { return DomainResult.Failure(it) }
        if (latest?.session?.identity != expected) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        previous = null
        latest = Stored(session)
        corruptLatest = false
        writes++
        return DomainResult.Success(session)
    }

    override suspend fun findReceipt(key: OperationKey): DomainResult<OperationReceipt?> {
        receiptError?.let { return DomainResult.Failure(it) }
        return DomainResult.Success(latest?.receipts?.get(key))
    }

    override suspend fun commit(
        expected: SessionRevision,
        key: OperationKey,
        transition: GameTransition
    ): DomainResult<CommittedOperation> {
        val old = latest ?: return DomainResult.Failure(GameError.NoSession)
        old.receipts[key]?.let { return DomainResult.Success(CommittedOperation(old.session, it)) }
        writeError?.let { return DomainResult.Failure(it) }
        if (old.session.identity != expected) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        val session = transition.session.copy(revision = old.session.revision + 1)
        val receipt = OperationReceipt(key, session.revision, transition.effect)
        store(
            Stored(
                session,
                old.transactions + transition.transactions,
                old.receipts + (key to receipt)
            )
        )
        return DomainResult.Success(CommittedOperation(session, receipt))
    }

    override suspend fun checkpoint(
        expected: SessionRevision,
        session: GameSession
    ): DomainResult<GameSession> {
        writeError?.let { return DomainResult.Failure(it) }
        val old = latest ?: return DomainResult.Failure(GameError.NoSession)
        if (old.session.identity != expected) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        val next = session.copy(revision = old.session.revision + 1)
        store(old.copy(session = next))
        return DomainResult.Success(next)
    }

    override suspend fun readTransactions(
        revision: SessionRevision
    ): DomainResult<List<FinancialTransaction>> {
        journalError?.let { return DomainResult.Failure(it) }
        if (latest?.session?.identity != revision) {
            return DomainResult.Failure(
                GameError.RevisionConflict
            )
        }
        return DomainResult.Success(transactions)
    }

    fun seedTransactions(records: List<FinancialTransaction>) {
        val stored = checkNotNull(latest)
        latest = stored.copy(transactions = records)
    }

    fun backupRestorer(): () -> Unit {
        val saved = checkNotNull(latest)
        return {
            val revision = maxOf(latest?.session?.revision ?: 0, saved.session.revision) + 1
            latest = saved.copy(session = saved.session.copy(revision = revision))
            previous = null
            writes++
        }
    }

    private fun store(snapshot: Stored) {
        previous = latest
        latest = snapshot
        writes++
    }
}
