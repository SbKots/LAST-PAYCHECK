package com.lastpaycheck.presentation.game

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.lastpaycheck.presentation.R

@Composable internal fun styleName(id: String): String = stringResource(
    when (id) {
        "front_original" -> R.string.style_front_original
        "rear_original" -> R.string.style_rear_original
        "wheels_original" -> R.string.style_wheels_original
        "spoiler_none" -> R.string.style_spoiler_none
        "wall_beige" -> R.string.style_wall_beige
        "wall_blue_gray" -> R.string.style_wall_blue_gray
        "wall_mint" -> R.string.style_wall_mint
        "wall_warm_gray" -> R.string.style_wall_warm_gray
        "wall_dark_green" -> R.string.style_wall_dark_green
        "wall_graphite" -> R.string.style_wall_graphite
        "floor_light_wood" -> R.string.style_floor_light_wood
        "floor_dark_wood" -> R.string.style_floor_dark_wood
        "floor_gray_laminate" -> R.string.style_floor_gray_laminate
        "floor_light_tile" -> R.string.style_floor_light_tile
        "floor_dark_tile" -> R.string.style_floor_dark_tile
        "face_calm" -> R.string.style_face_calm
        "face_smile" -> R.string.style_face_smile
        "face_freckles" -> R.string.style_face_freckles
        "skin_warm" -> R.string.style_skin_warm
        "skin_light" -> R.string.style_skin_light
        "skin_deep" -> R.string.style_skin_deep
        "shirt_hoodie" -> R.string.style_shirt_hoodie
        "shoes_dark" -> R.string.style_shoes_dark
        "accessory_ribbon" -> R.string.style_accessory_ribbon
        "bed_basic" -> R.string.style_bed_basic
        "bed_comfort" -> R.string.style_bed_comfort
        "desk_basic" -> R.string.style_desk_basic
        "desk_study" -> R.string.style_desk_study
        "computer" -> R.string.style_computer
        "television" -> R.string.style_television
        "wardrobe" -> R.string.style_wardrobe
        "plant" -> R.string.style_plant
        "lamp" -> R.string.style_lamp
        "poster" -> R.string.style_poster
        "rug" -> R.string.style_rug
        "decor" -> R.string.style_decor
        "hair_short" -> R.string.style_hair_short
        "hair_long" -> R.string.style_hair_long
        "hair_curls" -> R.string.style_hair_curls
        "hair_brown" -> R.string.style_hair_brown
        "hair_black" -> R.string.style_hair_black
        "hair_gold" -> R.string.style_hair_gold
        "hair_blue" -> R.string.style_hair_blue
        "shirt_basic" -> R.string.style_shirt_basic
        "shirt_work" -> R.string.style_shirt_work
        "shirt_gold" -> R.string.style_shirt_gold
        "shoes_basic" -> R.string.style_shoes_basic
        "shoes_white" -> R.string.style_shoes_white
        "hat_none" -> R.string.style_hat_none
        "hat_cap" -> R.string.style_hat_cap
        "hat_beanie" -> R.string.style_hat_beanie
        "accessory_none" -> R.string.style_accessory_none
        "accessory_glasses" -> R.string.style_accessory_glasses
        "accessory_bag" -> R.string.style_accessory_bag
        "paint_original" -> R.string.style_paint_original
        "paint_mint" -> R.string.style_paint_mint
        "paint_red" -> R.string.style_paint_red
        "paint_gold" -> R.string.style_paint_gold
        "paint_blue" -> R.string.style_paint_blue
        "front_sport" -> R.string.style_front_sport
        "front_chrome" -> R.string.style_front_chrome
        "rear_sport" -> R.string.style_rear_sport
        "rear_chrome" -> R.string.style_rear_chrome
        "wheels_sport" -> R.string.style_wheels_sport
        "wheels_gold" -> R.string.style_wheels_gold
        "spoiler_low" -> R.string.style_spoiler_low
        "spoiler_high" -> R.string.style_spoiler_high
        "car_stripe" -> R.string.style_car_stripe
        "car_lights" -> R.string.style_car_lights
        "garage_banner" -> R.string.style_garage_banner
        else -> R.string.style_unknown
    }
)
