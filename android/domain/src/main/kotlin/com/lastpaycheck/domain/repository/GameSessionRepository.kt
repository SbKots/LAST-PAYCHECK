package com.lastpaycheck.domain.repository

import com.lastpaycheck.domain.model.CommittedOperation
import com.lastpaycheck.domain.model.DomainResult
import com.lastpaycheck.domain.model.FinancialTransaction
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.GameTransition
import com.lastpaycheck.domain.model.OperationKey
import com.lastpaycheck.domain.model.OperationReceipt
import com.lastpaycheck.domain.model.SessionRevision

enum class CheckpointChoice { LATEST, PREVIOUS }

/**
 * Durable snapshot and financial-journal boundary. Implementations must atomically commit the snapshot,
 * receipt and journal entries, compare expected revisions, and replay an existing operation key without
 * applying it again. Corrupt snapshots must be reported, never silently replaced by a new game.
 */
interface GameSessionRepository {
    /** Reads the requested checkpoint without changing it; corruption is a failure, not NoSession. */
    suspend fun load(choice: CheckpointChoice): DomainResult<GameSession>

    /** Promotes the explicitly selected previous revision without silently choosing another save. */
    suspend fun restorePrevious(checkpoint: SessionRevision): DomainResult<GameSession>

    /** Replaces only [expected]; null is permitted only when no game exists. */
    suspend fun replace(expected: SessionRevision?, session: GameSession): DomainResult<GameSession>

    /** Finds a durable receipt for retry deduplication; success with null means not yet committed. */
    suspend fun findReceipt(key: OperationKey): DomainResult<OperationReceipt?>

    /**
     * Commits [transition] and its journal atomically, guarded by [expected].
     * Replaying [key] returns its existing receipt without another monetary operation.
     */
    suspend fun commit(
        expected: SessionRevision,
        key: OperationKey,
        transition: GameTransition
    ): DomainResult<CommittedOperation>

    /** Persists clock/state progress with a revision check and without inventing journal entries. */
    suspend fun checkpoint(
        expected: SessionRevision,
        session: GameSession
    ): DomainResult<GameSession>

    /** Returns the journal only when [revision] is still current, otherwise RevisionConflict. */
    suspend fun readTransactions(
        revision: SessionRevision
    ): DomainResult<List<FinancialTransaction>>
}
