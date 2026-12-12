# Persistent customization

Apartment, appearance, car styling and collections share `GameSession.customization`.
Room snapshot defaults supply starter items when reading older saves; the database schema
and existing money, garage, journal and Auth remain unchanged.

- Furniture: twelve items, six compatible positions, preview, move, replace and store.
  The comfortable bed adds 10% sleep recovery; the study desk adds 10% course XP.
  Bonuses apply only while placed and combine once with the relevant achievement.
- Character: layered hair, hair color, clothes, shoes, hats and accessories, shown in
  the editor, profile and apartment. Starter alternatives are free; other licenses
  are bought or earned through quests and parcels.
- Cars: separate hatchback, coupe and wagon silhouettes; paint, front/rear bumper,
  wheels, spoiler and decoration are equipped per owned car. Cosmetic licenses never
  change speed, condition or technical upgrade levels.
- Collections read owned licenses, garage and achievement stamps directly. The third
  car unlocks the garage banner. No duplicate collection database exists.

Purchases, ownership, journal entries and equipped layers use the existing coordinator
and durable operation receipts. Previews never mutate a save. Editing freezes game
time, while background/lifecycle and manual pause safeguards remain active.

Validation: 221 unit tests, 9 Room instrumentation tests and one actual emulator
customization scenario passed. The UI scenario buys and places furniture, combines
character layers, styles a car, recreates the activity and checks the same saved
inventory, car statistics and session identity. Real screenshots are kept outside Git
under `D:/tmp/lp24/screenshots/custom-*.png`.
