package com.montajpro.core.library

/**
 * Ready searches. The services index their works in English, so each button shows a word in the
 * user's language and sends the English one.
 */
enum class StockSuggestion(val query: String, val types: Set<StockType>) {
    NATURE("nature", setOf(StockType.PHOTO, StockType.SOUND)),
    CITY("city", setOf(StockType.PHOTO, StockType.SOUND)),
    CARS("car", setOf(StockType.PHOTO, StockType.SOUND)),
    FOOTBALL("football stadium", setOf(StockType.PHOTO, StockType.SOUND)),
    EARTH("earth from space", setOf(StockType.VIDEO, StockType.PHOTO)),
    MOON("moon", setOf(StockType.VIDEO, StockType.PHOTO)),
    SUN("sun", setOf(StockType.VIDEO, StockType.PHOTO)),
    ROCKET("rocket launch", setOf(StockType.VIDEO, StockType.PHOTO, StockType.SOUND)),
    CALM("calm", setOf(StockType.MUSIC)),
    EPIC("epic", setOf(StockType.MUSIC)),
    HAPPY("happy", setOf(StockType.MUSIC)),
    CINEMATIC("cinematic", setOf(StockType.MUSIC)),
    WHOOSH("whoosh", setOf(StockType.SOUND)),
    APPLAUSE("applause", setOf(StockType.SOUND)),
    RAIN("rain", setOf(StockType.SOUND)),
    ;

    companion object {
        fun forType(type: StockType) = entries.filter { type in it.types }
    }
}
