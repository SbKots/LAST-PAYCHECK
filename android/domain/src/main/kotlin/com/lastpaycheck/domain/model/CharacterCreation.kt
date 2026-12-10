package com.lastpaycheck.domain.model

import com.lastpaycheck.domain.usecase.ValidateCharacterName

data class CharacterCreation(
    val name: String,
    val age: Int = 25,
    val appearance: Map<String, String> = CustomizationState().character
) {
    fun isValid(): Boolean = ValidateCharacterName()(name) == null && age in 18..65 &&
        appearance.keys == CustomizationState().character.keys &&
        appearance.all { (slot, id) ->
            StyleCatalog.find(id)?.let {
                it.kind.isCharacter && it.kind.name == slot && it.priceMinor == 0L
            } == true
        }

    fun customization(): CustomizationState = CustomizationState().let {
        it.copy(owned = it.owned + appearance.values, character = appearance)
    }
}
