package com.lastpaycheck.domain.model

/** Owned licenses and canonical placements. Collections derive directly from this state. */
data class CustomizationState(
    val owned: Set<String> =
        setOf(
            "bed_basic", "desk_basic", "hair_short", "hair_brown", "shirt_basic",
            "face_calm", "skin_warm", "shoes_basic", "hat_none", "accessory_none", "paint_original"
        ),
    val layout: Map<Int, String> = mapOf(0 to "bed_basic", 1 to "desk_basic"),
    val character: Map<String, String> =
        mapOf(
            "HAIR" to "hair_short",
            "HAIR_COLOR" to "hair_brown",
            "CLOTHES" to "shirt_basic",
            "SHOES" to "shoes_basic",
            "FACE" to "face_calm",
            "SKIN" to "skin_warm",
            "HAT" to "hat_none",
            "ACCESSORY" to "accessory_none"
        ),
    val cars: Map<String, Map<String, String>> = emptyMap(),
    val finishes: Map<String, String> = mapOf("WALL" to "wall_beige", "FLOOR" to "floor_light_wood")
) {
    fun isValid(): Boolean {
        fun equipped(slot: String, id: String) = StyleCatalog.find(id)?.let {
            it.kind.name == slot && StyleCatalog.owns(this, it)
        } == true
        return finishes.keys == setOf("WALL", "FLOOR") && finishes.all { (slot, id) ->
            StyleCatalog.find(id)?.let {
                it.kind.name == slot && StyleCatalog.owns(this, it)
            } == true
        } && owned.all { StyleCatalog.find(it) != null } &&
            layout.values.toSet().size == layout.size &&
            layout.all { (position, id) ->
                id in owned && position in StyleCatalog.positions(id)
            } && character.all { (slot, id) ->
                equipped(slot, id) && StyleCatalog.find(id)?.kind?.isCharacter == true
            } && cars.values.all { parts ->
                parts.all { (slot, id) ->
                    equipped(slot, id) && StyleCatalog.find(id)?.kind?.isCar == true
                }
            }
    }
}

enum class StyleKind {
    FURNITURE,
    WALL,
    FLOOR,
    FACE,
    SKIN,
    HAIR,
    HAIR_COLOR,
    CLOTHES,
    SHOES,
    HAT,
    ACCESSORY,
    PAINT,
    FRONT_BUMPER,
    REAR_BUMPER,
    WHEELS,
    SPOILER,
    CAR_DECOR,
    GARAGE;

    val isCharacter get() = this in setOf(
        FACE, SKIN, HAIR, HAIR_COLOR, CLOTHES, SHOES, HAT, ACCESSORY
    )
    val isCar get() = this in setOf(PAINT, FRONT_BUMPER, REAR_BUMPER, WHEELS, SPOILER, CAR_DECOR)
    val isFinish get() = this == WALL || this == FLOOR
}

data class StyleItem(val id: String, val kind: StyleKind, val variant: Int, val priceMinor: Long)

sealed interface CustomizationAction {
    data class Buy(val id: String) : CustomizationAction
    data class Equip(
        val id: String,
        val position: Int = 0,
        val carId: String? = null
    ) : CustomizationAction
    data class Store(val id: String) : CustomizationAction
}

object StyleCatalog {
    val items = listOf(
        StyleItem("wall_beige", StyleKind.WALL, 0, 0L),
        StyleItem("wall_blue_gray", StyleKind.WALL, 1, 1500L),
        StyleItem("wall_mint", StyleKind.WALL, 2, 1500L),
        StyleItem("wall_warm_gray", StyleKind.WALL, 3, 1500L),
        StyleItem("wall_dark_green", StyleKind.WALL, 4, 2000L),
        StyleItem("wall_graphite", StyleKind.WALL, 5, 2000L),
        StyleItem("floor_light_wood", StyleKind.FLOOR, 0, 0L),
        StyleItem("floor_dark_wood", StyleKind.FLOOR, 1, 2500L),
        StyleItem("floor_gray_laminate", StyleKind.FLOOR, 2, 2500L),
        StyleItem("floor_light_tile", StyleKind.FLOOR, 3, 3000L),
        StyleItem("floor_dark_tile", StyleKind.FLOOR, 4, 3000L),
        StyleItem("bed_basic", StyleKind.FURNITURE, 0, 0L),
        StyleItem("bed_comfort", StyleKind.FURNITURE, 1, 6000L),
        StyleItem("desk_basic", StyleKind.FURNITURE, 2, 0L),
        StyleItem("desk_study", StyleKind.FURNITURE, 3, 7500L),
        StyleItem("computer", StyleKind.FURNITURE, 4, 18000L),
        StyleItem("television", StyleKind.FURNITURE, 5, 14000L),
        StyleItem("wardrobe", StyleKind.FURNITURE, 6, 9000L),
        StyleItem("plant", StyleKind.FURNITURE, 7, 1500L),
        StyleItem("lamp", StyleKind.FURNITURE, 8, 2500L),
        StyleItem("poster", StyleKind.FURNITURE, 9, 1000L),
        StyleItem("rug", StyleKind.FURNITURE, 10, 3500L),
        StyleItem("decor", StyleKind.FURNITURE, 11, 2000L),
        StyleItem("face_calm", StyleKind.FACE, 0, 0L),
        StyleItem("face_smile", StyleKind.FACE, 1, 0L),
        StyleItem("face_freckles", StyleKind.FACE, 2, 0L),
        StyleItem("skin_warm", StyleKind.SKIN, 0, 0L),
        StyleItem("skin_light", StyleKind.SKIN, 1, 0L),
        StyleItem("skin_deep", StyleKind.SKIN, 2, 0L),
        StyleItem("shirt_hoodie", StyleKind.CLOTHES, 3, 0L),
        StyleItem("shoes_dark", StyleKind.SHOES, 2, 0L),
        StyleItem("accessory_ribbon", StyleKind.ACCESSORY, 3, 0L),
        StyleItem("hair_short", StyleKind.HAIR, 0, 0L),
        StyleItem("hair_long", StyleKind.HAIR, 1, 0L),
        StyleItem("hair_curls", StyleKind.HAIR, 2, 1000L),
        StyleItem("hair_brown", StyleKind.HAIR_COLOR, 0, 0L),
        StyleItem("hair_black", StyleKind.HAIR_COLOR, 1, 0L),
        StyleItem("hair_gold", StyleKind.HAIR_COLOR, 2, 500L),
        StyleItem("hair_blue", StyleKind.HAIR_COLOR, 3, 1000L),
        StyleItem("shirt_basic", StyleKind.CLOTHES, 0, 0L),
        StyleItem("shirt_work", StyleKind.CLOTHES, 1, 3000L),
        StyleItem("shirt_gold", StyleKind.CLOTHES, 2, 4000L),
        StyleItem("shoes_basic", StyleKind.SHOES, 0, 0L),
        StyleItem("shoes_white", StyleKind.SHOES, 1, 1000L),
        StyleItem("hat_none", StyleKind.HAT, 0, 0L),
        StyleItem("hat_cap", StyleKind.HAT, 1, 1000L),
        StyleItem("hat_beanie", StyleKind.HAT, 2, 1500L),
        StyleItem("accessory_none", StyleKind.ACCESSORY, 0, 0L),
        StyleItem("accessory_glasses", StyleKind.ACCESSORY, 1, 1500L),
        StyleItem("accessory_bag", StyleKind.ACCESSORY, 2, 2000L),
        StyleItem("paint_original", StyleKind.PAINT, 0, 0L),
        StyleItem("paint_mint", StyleKind.PAINT, 1, 2000L),
        StyleItem("paint_red", StyleKind.PAINT, 2, 2000L),
        StyleItem("paint_gold", StyleKind.PAINT, 3, 4000L),
        StyleItem("paint_blue", StyleKind.PAINT, 4, 2000L),
        StyleItem("front_original", StyleKind.FRONT_BUMPER, 0, 0L),
        StyleItem("rear_original", StyleKind.REAR_BUMPER, 0, 0L),
        StyleItem("wheels_original", StyleKind.WHEELS, 0, 0L),
        StyleItem("spoiler_none", StyleKind.SPOILER, 0, 0L),
        StyleItem("front_sport", StyleKind.FRONT_BUMPER, 1, 2500L),
        StyleItem("front_chrome", StyleKind.FRONT_BUMPER, 2, 3500L),
        StyleItem("rear_sport", StyleKind.REAR_BUMPER, 1, 2500L),
        StyleItem("rear_chrome", StyleKind.REAR_BUMPER, 2, 3500L),
        StyleItem("wheels_sport", StyleKind.WHEELS, 1, 4000L),
        StyleItem("wheels_gold", StyleKind.WHEELS, 2, 5000L),
        StyleItem("spoiler_low", StyleKind.SPOILER, 1, 3500L),
        StyleItem("spoiler_high", StyleKind.SPOILER, 2, 5000L),
        StyleItem("car_stripe", StyleKind.CAR_DECOR, 1, 1500L),
        StyleItem("car_lights", StyleKind.CAR_DECOR, 2, 2500L),
        StyleItem("garage_banner", StyleKind.GARAGE, 1, 0L)
    )
    fun find(id: String) = items.find { it.id == id }
    fun owns(state: CustomizationState, item: StyleItem) =
        item.id in state.owned || (item.kind.isFinish || item.kind.isCar) && item.priceMinor == 0L

    fun factoryPart(kind: StyleKind): String = when (kind) {
        StyleKind.PAINT -> "paint_original"
        StyleKind.FRONT_BUMPER -> "front_original"
        StyleKind.REAR_BUMPER -> "rear_original"
        StyleKind.WHEELS -> "wheels_original"
        StyleKind.SPOILER -> "spoiler_none"
        else -> ""
    }
    fun positions(id: String): Set<Int> = when (id) {
        "bed_basic", "bed_comfort" -> setOf(0, 2)
        "desk_basic", "desk_study", "computer" -> setOf(1, 3)
        "poster", "decor" -> setOf(5)
        "television" -> setOf(1, 3)
        "wardrobe" -> setOf(0, 2, 3)
        "plant", "lamp" -> setOf(2, 3, 4)
        "rug" -> setOf(2, 3)
        else -> emptySet()
    }
    fun unlocked(session: GameSession, item: StyleItem): Boolean = when (item.id) {
        "shirt_work" -> "perfect" in session.expansion.claimedQuests
        "garage_banner" -> "collector" in session.expansion.achievements
        else -> true
    }
    fun buyError(session: GameSession, item: StyleItem): GameError? = when {
        owns(session.customization, item) -> GameError.InvalidInput("alreadyOwned")
        !unlocked(session, item) -> GameError.InvalidInput("locked")
        item.kind.isCar && session.vehicles.garage.isEmpty() -> GameError.InvalidInput(
            "carRequired"
        )
        session.player.moneyMinor < session.stylePrice(item) ->
            GameError.InsufficientFunds(session.stylePrice(item), session.player.moneyMinor)
        else -> null
    }

    /** A draft can preview unowned items. CustomizeRules validates all persisted changes. */
    fun preview(
        state: CustomizationState,
        item: StyleItem,
        position: Int,
        carId: String?
    ): CustomizationState = when {
        item.kind.isFinish -> state.copy(finishes = state.finishes + (item.kind.name to item.id))
        item.kind == StyleKind.FURNITURE -> state.copy(
            layout = state.layout.filterValues {
                it != item.id
            } + (position to item.id)
        )
        item.kind.isCharacter -> state.copy(
            character = state.character + (item.kind.name to item.id)
        )
        item.kind.isCar && carId != null -> {
            val parts = state.cars[carId].orEmpty() + (item.kind.name to item.id)
            state.copy(cars = state.cars + (carId to parts))
        }
        else -> state
    }
}

fun GameSession.sleepBonusPercent(): Int = (if ("cozy" in expansion.achievements) 5 else 0) +
    (if ("bed_comfort" in customization.layout.values) 10 else 0)

fun GameSession.courseExperienceRate(): Long = 100L +
    (if ("scholar" in expansion.achievements) 5 else 0) +
    (if ("desk_study" in customization.layout.values) 10 else 0)
