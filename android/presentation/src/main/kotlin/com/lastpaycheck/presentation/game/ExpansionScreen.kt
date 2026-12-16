package com.lastpaycheck.presentation.game

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastpaycheck.domain.model.Achievements
import com.lastpaycheck.domain.model.ExpansionAction
import com.lastpaycheck.domain.model.GameSession
import com.lastpaycheck.domain.model.QuestStatus
import com.lastpaycheck.domain.model.QuickQuests
import com.lastpaycheck.presentation.R
import com.lastpaycheck.presentation.ui.components.LpBody
import com.lastpaycheck.presentation.ui.components.LpButton
import com.lastpaycheck.presentation.ui.components.LpButtonStyle
import com.lastpaycheck.presentation.ui.components.LpCaption
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun ExpansionScreen(
    session: GameSession,
    game: MainViewModel,
    hardware: com.lastpaycheck.presentation.hardware.HardwareViewModel,
    initialPage: Int = 0,
    back: () -> Unit
) {
    var page by rememberSaveable { mutableIntStateOf(initialPage.coerceIn(0, 3)) }
    val busy by game.sectionBusy.collectAsStateWithLifecycle()
    val progress = session.expansion
    val titles = listOf(
        R.string.exp_quests,
        R.string.exp_achievements,
        R.string.exp_gift,
        R.string.promo_title
    )
    SectionPage(
        stringResource(R.string.exp_title),
        gameTime(session.clock),
        session,
        back,
        footer = { GameBackButton(back) },
        screenTag = "screen.progression"
    ) {
        GamePauseNotice(session, game::togglePause, busy)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            titles.forEachIndexed { index, title ->
                LpButton(
                    stringResource(title),
                    { page = index },
                    style = if (page == index) LpButtonStyle.Primary else LpButtonStyle.Secondary
                )
            }
        }
        when (page) {
            0 -> QuickQuests.all.forEach { quest ->
                SectionCard(goalName(quest.id)) {
                    LpBody(
                        stringResource(
                            R.string.exp_condition,
                            if (quest.metric == "income") {
                                gameMoney(
                                    quest.target
                                )
                            } else {
                                quest.target.toString()
                            },
                            metricName(quest.metric)
                        )
                    )
                    LpCaption(
                        stringResource(
                            R.string.exp_progress,
                            if (quest.metric == "income") {
                                gameMoney(progress.count(quest.metric).coerceAtMost(quest.target))
                            } else {
                                progress.count(quest.metric).coerceAtMost(quest.target).toString()
                            },
                            if (quest.metric == "income") {
                                gameMoney(
                                    quest.target
                                )
                            } else {
                                quest.target.toString()
                            },
                            gameMoney(quest.rewardMinor)
                        )
                    )
                    LpCaption(
                        stringResource(
                            when (quest.status(progress)) {
                                QuestStatus.AVAILABLE -> R.string.exp_available
                                QuestStatus.IN_PROGRESS -> R.string.exp_active
                                QuestStatus.COMPLETED -> R.string.exp_complete
                                QuestStatus.CLAIMED -> R.string.exp_claimed
                            }
                        )
                    )
                    val claimed = quest.id in progress.claimedQuests
                    if (quest.rewardExperience > 0) {
                        LpCaption(stringResource(R.string.work_contract_xp, quest.rewardExperience))
                    }
                    LpButton(
                        stringResource(if (claimed) R.string.exp_claimed else R.string.exp_claim),
                        {
                            game.expansion(ExpansionAction.ClaimQuest(quest.id))
                        },
                        Modifier.fillMaxWidth(),
                        enabled = !claimed && !busy &&
                            !session.clock.isPaused && progress.count(quest.metric) >= quest.target
                    )
                }
            }
            1 -> Achievements.all.forEach { achievement ->
                SectionCard(goalName(achievement.id)) {
                    LpBody(
                        stringResource(
                            R.string.exp_condition,
                            achievement.target.toString(),
                            metricName(achievement.metric)
                        )
                    )
                    LpBody(achievementBonus(achievement.id))
                    LpCaption(
                        stringResource(
                            if (achievement.id in progress.achievements) {
                                R.string.exp_unlocked
                            } else {
                                R.string.exp_locked
                            },
                            progress.count(achievement.metric).coerceAtMost(achievement.target),
                            achievement.target
                        )
                    )
                }
            }
            2 -> {
                val day = LocalDate.now(ZoneOffset.UTC).toEpochDay()
                val opened = day <= progress.lastGiftDay
                val lift by animateFloatAsState(if (opened) 1f else 0f, label = "parcel")
                val description = stringResource(R.string.exp_gift)
                val mint = MaterialTheme.colorScheme.primary
                Canvas(
                    Modifier.fillMaxWidth().height(
                        180.dp
                    ).semantics { contentDescription = description }
                ) {
                    val pixel = size.height / 16
                    val left = center.x - pixel * 4
                    drawRect(Color(0xFFD9AD56), Offset(left, pixel * 7), Size(pixel * 8, pixel * 6))
                    drawRect(mint, Offset(center.x - pixel, pixel * 7), Size(pixel * 2, pixel * 6))
                    drawRect(
                        Color(0xFFEAC778),
                        Offset(left - pixel, pixel * (5 - lift * 3)),
                        Size(pixel * 10, pixel * 2)
                    )
                    drawRect(
                        mint,
                        Offset(center.x - pixel, pixel * (3 - lift * 3)),
                        Size(pixel * 2, pixel * 4)
                    )
                }
                LpBody(stringResource(R.string.exp_gift_info))
                if (progress.lastGiftReward.isNotEmpty()) {
                    if (progress.lastGiftReward.startsWith("item:")) {
                        LpBody(
                            stringResource(
                                R.string.style_received_item,
                                styleName(progress.lastGiftReward.removePrefix("item:"))
                            )
                        )
                    } else {
                        LpBody(
                            stringResource(
                                when (progress.lastGiftReward) {
                                    "money" -> R.string.exp_gift_money
                                    "food" -> R.string.exp_gift_food
                                    "money_small" -> R.string.style_gift_small
                                    else -> R.string.exp_gift_xp
                                }
                            )
                        )
                    }
                }
                LpButton(
                    stringResource(
                        if (opened) R.string.exp_gift_opened else R.string.exp_gift_open
                    ),
                    {
                        game.expansion(ExpansionAction.OpenGift(day))
                    },
                    Modifier.fillMaxWidth(),
                    enabled = !opened && !busy && !session.clock.isPaused
                )
            }
            3 -> PromoPanel(session, game, hardware)
        }
    }
}

@Composable internal fun goalName(id: String): String = stringResource(
    when (id) {
        "work-streak" -> R.string.work_contract_streak
        "work-orders" -> R.string.work_contract_orders
        "work-double" -> R.string.work_contract_double
        "work-speed" -> R.string.work_contract_speed
        "work-promotion" -> R.string.work_contract_promotion
        "boxes" -> R.string.exp_boxes
        "perfect" -> R.string.exp_perfect
        "groceries" -> R.string.exp_groceries
        "course" -> R.string.exp_course
        "race" -> R.string.exp_race
        "tokens" -> R.string.exp_tokens
        "income" -> R.string.exp_income
        "upgrade" -> R.string.exp_upgrade
        "veteran" -> R.string.exp_veteran
        "driver" -> R.string.exp_driver
        "scholar" -> R.string.exp_scholar
        "cozy" -> R.string.exp_cozy
        else -> R.string.exp_collector
    }
)

@Composable private fun metricName(id: String): String = stringResource(
    when (id) {
        "workStreak" -> R.string.work_contract_streak
        "workOrders" -> R.string.work_contract_orders
        "workDouble" -> R.string.work_contract_double
        "workSpeed" -> R.string.work_contract_speed
        "workPromotion" -> R.string.work_contract_promotion
        "boxes" -> R.string.exp_metric_boxes
        "perfect" -> R.string.exp_metric_perfect
        "groceries" -> R.string.exp_metric_groceries
        "courses" -> R.string.exp_metric_courses
        "races" -> R.string.exp_metric_races
        "tokens" -> R.string.exp_metric_tokens
        "income" -> R.string.exp_metric_income
        "upgrades" -> R.string.exp_metric_upgrades
        "shifts" -> R.string.exp_metric_shifts
        "cleanRaces" -> R.string.exp_metric_clean
        "furniture" -> R.string.exp_metric_furniture
        else -> R.string.exp_metric_cars
    }
)

@Composable private fun achievementBonus(id: String): String = stringResource(
    when (id) {
        "veteran" -> R.string.exp_bonus_wage
        "driver" -> R.string.exp_bonus_repair
        "scholar" -> R.string.exp_bonus_xp
        "cozy" -> R.string.exp_bonus_sleep
        else -> R.string.exp_bonus_garage
    }
)
