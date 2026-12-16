package com.lastpaycheck.presentation.game

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.presentation.R

@Composable
internal fun GameNotices(session: GameSession?, context: Context) {
    var previous by remember(session?.id) { mutableStateOf<GameSession?>(null) }
    LaunchedEffect(
        session?.bank?.entries?.lastOrNull()?.id,
        session?.clock?.day,
        session?.workRecords?.shifts,
        session?.player?.level
    ) {
        val now = session ?: return@LaunchedEffect
        val old = previous
        val messages = mutableListOf<Int>()
        if (old != null) {
            if (old.bank.entries.lastOrNull()?.id != now.bank.entries.lastOrNull()?.id) {
                now.bank.entries.lastOrNull()?.let { messages += bankEntryLabel(it.kind) }
            }
            if (now.clock.day != old.clock.day && now.bank.activeLoan?.payments?.any {
                    it.remaining > 0 && it.dueDay in now.clock.day..now.clock.day + 1
                } == true
            ) {
                messages += if (now.bank.activeLoan?.payments?.any {
                        it.remaining > 0 && it.dueDay <= now.clock.day
                    } == true
                ) {
                    R.string.bank_due_today
                } else {
                    R.string.bank_due_tomorrow
                }
            }
            if (now.player.level > old.player.level) messages += R.string.work_promotion_notice
            if (now.workRecords.highestWageMinor > old.workRecords.highestWageMinor) {
                messages += R.string.work_record_notice
            }
        }
        previous = now
        messages.forEach {
            Toast.makeText(
                context,
                context.getString(it),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
