package com.lastpaycheck.domain.engine

import com.lastpaycheck.domain.model.GAME_HOUR_MILLIS
import com.lastpaycheck.domain.model.PlayerState
import com.lastpaycheck.domain.model.ShiftResult
import com.lastpaycheck.domain.model.WorkPay
import com.lastpaycheck.domain.model.WorkShift
import java.math.BigInteger

/**
 * Settles a shift using completed work, accuracy and mood. Integer arithmetic avoids fractional money;
 * wages pay outstanding rent debt first. This policy calculates values but does not persist them.
 */
internal class WagePolicy {
    fun settle(shift: WorkShift, player: PlayerState): Pair<PlayerState, ShiftResult> {
        val job = shift.job
        val wage = if (shift.work.version > 0) {
            WorkPay.preview(shift)
        } else {
            com.lastpaycheck.domain.model.WageIndexation(factor = shift.wageFactor)
                .apply(calculateWage(shift, player.needs.moodUnits))
        }
        val debtPaid = minOf(wage, player.rentDebtMinor)
        val totalTasks = shift.correct.toLong() + player.taskRemainder
        val experience = if (shift.work.version > 0) {
            val elapsed = job.durationHours * GAME_HOUR_MILLIS - shift.remainingGameMillis
            val completion = if (shift.correct >= 5) {
                (elapsed * 20 / (job.durationHours * GAME_HOUR_MILLIS)).toInt()
            } else {
                0
            }
            completion + shift.correct / 6 + shift.work.completedOrders / 3
        } else {
            (totalTasks / 10).toInt()
        }
        val next = player.copy(
            moneyMinor = Math.addExact(player.moneyMinor, wage - debtPaid),
            rentDebtMinor = player.rentDebtMinor - debtPaid,
            experience = Math.addExact(player.experience, experience),
            taskRemainder = (totalTasks % 10).toInt()
        )
        val result = ShiftResult(
            correct = shift.correct,
            errors = shift.errors,
            workedGameMillis = job.durationHours * GAME_HOUR_MILLIS - shift.remainingGameMillis,
            wageMinor = wage,
            debtPaidMinor = debtPaid,
            experienceGained = experience
        )
        return next to result
    }

    private fun calculateWage(shift: WorkShift, moodUnits: Long): Long {
        if (shift.correct == 0) return 0
        val job = shift.job
        val attempts = (shift.correct.toLong() + shift.errors).toBigInteger()
        val moodDivisor = if (moodUnits < 20 * GAME_HOUR_MILLIS) {
            BigInteger.valueOf(2)
        } else {
            BigInteger.ONE
        }
        val accuracyDenominator = attempts * moodDivisor
        val planCredit = minOf(shift.correct, shift.targetBoxes).toBigInteger()
        val base = job.basePayMinor.toBigInteger() * accuracyDenominator
        val bonus = job.bonusCapMinor.toBigInteger() * shift.correct.toBigInteger()
        val denominator = shift.targetBoxes.toBigInteger() * accuracyDenominator
        val result = (base + bonus) * planCredit / denominator
        if (result.bitLength() > 63) throw ArithmeticException("Wage exceeds Long range")
        return result.toLong()
    }
}
