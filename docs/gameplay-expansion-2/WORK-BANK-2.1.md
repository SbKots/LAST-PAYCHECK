# Work & Banking 2.1

## Work and career

New warehouse contracts use 90 seconds of foreground, unpaused real time. Completing
24 boxes no longer finishes a new shift. The dispatcher has a 250 ms cooldown and
receipt/box-ID protection; a mistake resets the streak, not the premium already earned.
Old active shifts retain their original contract and completion rules.

The helper sorts A/B/C cargo. The picker builds ordered lists of 2–4 items, with an
extra premium for a complete order. The senior handles a queue of up to five cargo
items: arrivals every three real seconds, priority cargo pays double, overflow loses
the oldest item and resets the streak. Touch and existing calibrated tilt share the
same domain commands.

New shift pay is elapsed base pay, scaled by `min(correct, 10) / 10`, plus the sum of
correct-dispatch premiums. Each premium starts at `bonusCap / 100`; streak tiers are
1–4 ×1, 5–9 ×1.2, 10–14 ×1.5, 15+ ×2. Completed orders add three premium units.
The veteran achievement adds 10% once. Rent debt is settled before cash is credited.
An idle shift earns no pay or XP. The displayed forecast uses the same domain policy.

Previously correct boxes earned one XP per ten tasks: roughly two XP per capped shift,
requiring about fifty shifts per 100-XP level. A course could instead grant a full level.
The new policy grants up to 20 completion XP when at least five boxes are correct,
plus `correct / 6` and `completedOrders / 3`. Courses grant 35 XP for 4,000 minor units.
Five work contracts integrate money, XP and a cosmetic reward into existing quick quests;
claims are idempotent. Records track completed shifts, boxes, wages, streak and errors.

The local catalog is `training-3`. `training-1` and `training-2` remain available.
Upgrading changes catalog references, never cash or in-flight shift/course terms.

## Accounts and accounting

| Operation | Account |
|---|---|
| Wages, race prizes, quests, achievements, gifts | Cash |
| Food, courses, rent, ordinary purchases, repairs | Cash |
| Vehicle purchase and upgrades | Explicit cash or bank selection |
| Loan proceeds, scheduled and early repayments | Bank |
| Deposit / withdrawal | Explicit transfer between own accounts |

The existing money field remains cash; a missing bank field defaults to an unopened,
zero-balance account. Transfers preserve total funds and are stored in bank history,
not earned-income/consumption totals. Loan principal received and repaid is financing;
interest is an expense. The cash-flow graph starts from cash plus bank funds.
Net monetary worth subtracts loan obligations and rent debt; property value is separate.

Bank actions use the existing coordinator and repository. Receipts, snapshots and
financial entries share the existing Room transaction; no second database or destructive
migration is introduced. Arrears-only changes also force durable persistence.

## Loans

One active loan is allowed. At issue, principal, weekly rate and dates are fixed.
The term is 2–12 game weeks depending on credit history. Principal remainders are
distributed exactly. Each installment initially contains
`ceil(originalPrincipal * rateBps / 10,000)` interest and is due at issue day + 7, 14, … .
Money uses integer minor units throughout.

Interest is assessed on scheduled weekly dates. Early repayment pays accrued interest
and principal; future interest is reduced in proportion to remaining principal, rounded
up from the original contractual rate. Splitting a payment cannot erase extra interest.
Before the first due date no interest is accrued. The confirmation shows the actual
payoff quote; repayment never exceeds it. This is a simplified flat-rate game loan.

Due installments execute once from bank funds when game time crosses their dates.
Insufficient funds mark each installment overdue once, without compounding fines or
negative bank balances. Depositing funds retries unpaid installments. Pauses/background
time do not move the game clock. Restart/replay does not repeat completed payments.

Persistent scores range from 300 to 850: timely payments +5, first arrears per installment
−30, closure +20. Immediate issue/closure cannot farm the closure bonus: the loan must
have existed for seven game days. Outstanding principal temporarily reduces the displayed
score by up to 40 points. History affects new limits, rates and terms; arrears can recover.
Bank history retains 200 operations; a session currently permits up to 100 contracts.

## Economic simulation

`WorkBankEconomySimulationTest` runs actual domain commands, needs, prices, quests and
loan handling. It checks every step against the ledger and snapshot invariants. It covers
5/10/15/30/60 real minutes and game days 7/14/30, with eight deterministic profiles.
Novice and average profiles reach the second job at 521 seconds and the first level at 435 seconds.
Expert and perfect profiles reach the second job at 346 and 196 seconds respectively;
their first levels take 285 and 195 seconds. Skilled play is deliberately faster.
The third job takes 871 seconds for the average player and 1,246 seconds for the novice.
These are model outcomes, not a guarantee of human play speed.

| Profile | Cash after 60 min, minor units | Bank | Loan debt | Late installments |
|---|---:|---:|---:|---:|
| Novice | 260324 | 0 | 0 | 0 |
| Average | 297640 | 0 | 0 | 0 |
| Expert | 461818 | 0 | 0 | 0 |
| Veteran | 483856 | 0 | 0 | 0 |
| Perfect | 496623 | 0 | 0 | 0 |
| Borrower | 297790 | 7950 | 15900 | 0 |
| Arrears | 321640 | 0 | 31800 | 2 |
| No credit | 297640 | 0 | 0 | 0 |

Full checkpoints are in [work-bank-economy.csv](work-bank-economy.csv). By day 30 the
funded borrower closes the loan; the unfunded borrower owes the original 31,800 minor
units, with four late installments and no infinite penalties. All profiles fund food,
rent and education. Credit enables an earlier bed purchase but is not required.

## Validation

The final Gradle run passes 247 JVM tests: domain 153, data 35, presentation 59.
Debug APK assembly and ktlint pass. Android Lint reports zero errors and 37 existing
warnings in the app report; dependency/SDK updates are outside this update.

All 19 native data tests pass on Android 10/API 29 and Android 16/API 36, including
Room snapshots, bank/loan/work round trips, receipt replay, settings and protected Auth.
Safe UI scenarios cover timed work beyond 24 boxes, streak reset, orders, queue overflow,
bank transfers and loan forms, duplicate confirmation callbacks, process restart,
calibrated virtual accelerometer input, rotation, window resize, RU/EN, both themes,
and the tablet layout at 200% font scale. No user save is replaced by a fixture.

Device checks also caught and fixed an adaptive-window regression in the Android 10
context workaround: `CompositionLocalProvider` returns `Unit`, so the window class
must be read inside its content rather than from the provider's return value.
The Activity context remains scoped to window measurement; localized UI resources stay intact.
Physical tilt feel still needs human evaluation on a handheld device; virtual-sensor
mapping, calibration, hold suppression and lifecycle behavior are tested automatically.
