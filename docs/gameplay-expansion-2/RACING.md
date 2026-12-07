# Racing expansion

Race simulation now stores continuous lateral position and steering target. Both touch
lane requests and normalized tilt targets move through the same bounded domain physics;
handling upgrades affect steering response. Collision and pickup checks use the actual
position during each simulation step, rather than a presentation animation.

The existing MotionSensorSource provides acceleration and display rotation. Race tilt
uses the existing stable calibration procedure, a dead zone, low-pass filtering, neutral
arming, sample validation and throttled commands. Lifecycle disposal, background and
manual pause stop collection. Touch steering and braking remain available. Race tilt
preference and calibration persist in DataStore independently of warehouse control mode.

Five events are available. Courier dash requires five tokens within 40 seconds on a
700 m course. Precision run requires a clean 1100 m finish, a streak of three and three
actual lane crossings within 90 seconds. Existing tracks retain their contracts.

Records retain attempts, fastest winning time, maximum tokens, streak, crossings and
distance per event. Finalization stores records, damage, result, counters and one prize
in the existing coordinator/Room boundary. Reopening results cannot issue a prize.
Old snapshots default position to their saved lane and records to an empty map; no
historical record times are invented, and existing cars and financial entries survive.

Integration also fixes quest tracking for new race finishes and prevents partial shifts
from farming full-shift/perfect-shift achievements. Existing earned achievements remain.
