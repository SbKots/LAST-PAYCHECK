package com.lastpaycheck.presentation.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.BankAction
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.LoanQuotation
import com.lastpaycheck.domain.usecase.ParseBankAmount
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpCaption
import com.lastpaycheck.presentation.ui.components.LpTextField

@Composable
internal fun BankScreen(session: GameSession, game: MainViewModel, back: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var amount by rememberSaveable(page) { mutableStateOf("") }
    var weeks by rememberSaveable { mutableIntStateOf(4) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    val blocked = busy || session.clock.isPaused || session.activeActivity != null ||
        session.vehicles.race != null
    val bank = session.bank
    val value = ParseBankAmount()(amount)
    val quote = value?.let { LoanQuotation.create(bank, it, weeks, session.clock.day) }
    val titles = listOf(
        R.string.bank_title,
        R.string.bank_deposit,
        R.string.bank_withdraw,
        R.string.bank_borrow,
        R.string.bank_schedule,
        R.string.bank_history,
        R.string.bank_credit_history,
        R.string.bank_repay
    )
    fun leave() {
        if (page == 0) back() else page = 0
    }
    BackHandler(page != 0 && !confirming) { page = 0 }
    SectionPage(
        stringResource(titles[page]),
        gameTime(session.clock),
        session,
        ::leave,
        footer = {},
        screenTag = "screen.bank.$page"
    ) {
        GamePauseNotice(session, game::togglePause, busy)
        if (session.activeActivity != null || session.vehicles.race != null) {
            LpCaption(stringResource(R.string.game_busy))
        }
        if (!bank.opened) {
            LpBody(stringResource(R.string.bank_open_hint))
            LpButton(
                stringResource(R.string.bank_open),
                { game.bank(BankAction.Open) },
                Modifier.fillMaxWidth().testTag("bank.open"),
                enabled = !blocked
            )
        } else {
            when (page) {
                0 -> {
                    SectionCard(stringResource(R.string.bank_balances)) {
                        LpBody(
                            stringResource(R.string.bank_cash, gameMoney(session.player.moneyMinor))
                        )
                        LpBody(stringResource(R.string.bank_account, gameMoney(bank.balanceMinor)))
                        LpBody(
                            stringResource(
                                R.string.bank_total,
                                gameMoney(bank.totalFunds(session.player.moneyMinor))
                            )
                        )
                        LpBody(stringResource(R.string.bank_debt, gameMoney(bank.debtMinor)))
                        LpBody(
                            stringResource(
                                R.string.bank_net,
                                gameMoney(
                                    bank.netWorth(
                                        session.player.moneyMinor,
                                        session.player.rentDebtMinor
                                    )
                                )
                            )
                        )
                        LpCaption(stringResource(R.string.bank_score, bank.displayScore))
                    }
                    bank.activeLoan?.payments?.firstOrNull { it.remaining > 0 }?.let {
                        LpBody(
                            stringResource(
                                R.string.bank_payment,
                                it.dueDay,
                                gameMoney(it.remaining)
                            )
                        )
                        if (it.dueDay <= session.clock.day + 1) {
                            LpCaption(stringResource(R.string.bank_payment_warning))
                        }
                    }
                    for (destination in 1..7) {
                        LpButton(
                            stringResource(titles[destination]),
                            { page = destination },
                            Modifier.fillMaxWidth().testTag("bank.page.$destination")
                        )
                    }
                    bank.entries.takeLast(3).reversed().forEach {
                        LpCaption(
                            stringResource(bankEntryLabel(it.kind)) + " · " +
                                gameMoney(it.amountMinor)
                        )
                    }
                }
                1, 2, 7 -> {
                    if (page == 7) {
                        bank.activeLoan?.let {
                            LpBody(
                                stringResource(
                                    R.string.bank_early_quote,
                                    gameMoney(it.payoffMinor(session.clock.day))
                                )
                            )
                        }
                    }
                    LpCaption(
                        stringResource(
                            R.string.bank_source,
                            gameMoney(
                                if (page == 1) session.player.moneyMinor else bank.balanceMinor
                            )
                        )
                    )
                    LpTextField(
                        amount,
                        { amount = it },
                        stringResource(R.string.bank_amount),
                        Modifier.testTag("bank.amount")
                    )
                    LpButton(
                        stringResource(titles[page]),
                        { confirming = true },
                        Modifier.fillMaxWidth().testTag("bank.submit"),
                        enabled = value != null && !blocked
                    )
                    LpCaption(stringResource(R.string.bank_transfer_hint))
                }
                3 -> {
                    LpCaption(
                        stringResource(R.string.bank_limit, gameMoney(bank.availableLoanMinor))
                    )
                    LpTextField(
                        amount,
                        { amount = it },
                        stringResource(R.string.bank_amount),
                        Modifier.testTag("bank.amount")
                    )
                    for (term in listOf(2, 4, 8, 12).filter { it <= bank.maxWeeks }) {
                        LpButton(stringResource(R.string.bank_weeks, term), { weeks = term })
                    }
                    quote?.let {
                        LpBody(
                            stringResource(
                                R.string.bank_quote,
                                weeks,
                                gameAmount(it.weeklyRateBps.toLong()),
                                gameMoney(it.totalRepayable)
                            )
                        )
                        it.payments.forEach { payment ->
                            LpCaption(
                                stringResource(
                                    R.string.bank_payment,
                                    payment.dueDay,
                                    gameMoney(payment.remaining)
                                )
                            )
                        }
                        LpCaption(stringResource(R.string.bank_payment_warning))
                        LpCaption(stringResource(R.string.bank_terms_hint))
                    }
                    LpButton(
                        stringResource(R.string.bank_borrow),
                        { confirming = true },
                        Modifier.fillMaxWidth().testTag("bank.submit"),
                        enabled = quote != null && !blocked
                    )
                }
                4 -> {
                    if (bank.activeLoan == null) LpBody(stringResource(R.string.bank_no_loan))
                    bank.activeLoan?.payments?.forEach {
                        SectionCard(
                            stringResource(
                                R.string.bank_payment,
                                it.dueDay,
                                gameMoney(it.remaining)
                            )
                        ) {
                            LpCaption(
                                stringResource(
                                    if (it.overdue && it.remaining > 0) {
                                        R.string.bank_overdue
                                    } else if (it.remaining == 0L) {
                                        R.string.bank_paid
                                    } else {
                                        R.string.bank_pending
                                    }
                                )
                            )
                        }
                    }
                }
                5 -> bank.entries.reversed().forEach {
                    SectionCard(stringResource(bankEntryLabel(it.kind))) {
                        LpBody(gameMoney(it.amountMinor))
                    }
                }
                6 -> {
                    LpBody(stringResource(R.string.bank_score, bank.displayScore))
                    LpCaption(stringResource(R.string.bank_load_hint))
                    LpCaption(
                        stringResource(
                            R.string.bank_score_hint,
                            bank.onTimePayments,
                            bank.latePayments,
                            bank.closedLoans
                        )
                    )
                    bank.loans.reversed().forEach {
                        SectionCard(stringResource(R.string.bank_debt, gameMoney(it.remaining))) {
                            LpCaption(
                                stringResource(
                                    if (it.closed) R.string.bank_closed else R.string.bank_pending
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    if (confirming && value != null) {
        GameConfirmation(
            stringResource(titles[page]),
            if (page == 3 && quote != null) {
                stringResource(
                    R.string.bank_quote,
                    weeks,
                    gameAmount(quote.weeklyRateBps.toLong()),
                    gameMoney(quote.totalRepayable)
                )
            } else {
                gameMoney(
                    if (page == 7) {
                        bank.activeLoan?.repaymentQuote(value, session.clock.day) ?: value
                    } else {
                        value
                    }
                )
            },
            stringResource(R.string.bank_confirm),
            { confirming = false },
            confirm@{
                if (!confirming) return@confirm
                confirming = false
                val command = when (page) {
                    1 -> BankAction.Deposit(value)
                    2 -> BankAction.Withdraw(value)
                    3 -> BankAction.Borrow(value, weeks, bank.rateBps)
                    else -> BankAction.Repay(value)
                }
                page = 0
                game.bank(command)
            }
        )
    }
}

internal fun bankEntryLabel(kind: com.lastpaycheck.domain.model.BankEntryKind): Int = when (kind) {
    com.lastpaycheck.domain.model.BankEntryKind.PURCHASE -> R.string.bank_buy_account
    com.lastpaycheck.domain.model.BankEntryKind.DEPOSIT -> R.string.bank_deposit
    com.lastpaycheck.domain.model.BankEntryKind.WITHDRAWAL -> R.string.bank_withdraw
    com.lastpaycheck.domain.model.BankEntryKind.LOAN -> R.string.bank_loan_received
    com.lastpaycheck.domain.model.BankEntryKind.PRINCIPAL -> R.string.bank_repayment
    com.lastpaycheck.domain.model.BankEntryKind.INTEREST -> R.string.bank_interest
    com.lastpaycheck.domain.model.BankEntryKind.OVERDUE -> R.string.bank_overdue
    com.lastpaycheck.domain.model.BankEntryKind.CLOSED -> R.string.bank_closed
}
