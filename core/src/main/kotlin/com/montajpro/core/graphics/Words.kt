package com.montajpro.core.graphics

/** Words drawn on the video itself, in the language of the match rather than of the phone. */
enum class Word(private val arabic: String, private val english: String) {
    HOME("الفريق الأول", "HOME"),
    AWAY("الفريق الثاني", "AWAY"),
    PLAYER("اسم اللاعب", "PLAYER NAME"),
    SECOND_PLAYER("اللاعب البديل", "SUBSTITUTE"),
    COMPETITION("البطولة", "COMPETITION"),
    HALF_TIME("نهاية الشوط الأول", "HALF TIME"),
    FULL_TIME("نهاية المباراة", "FULL TIME"),
    EXTRA_TIME("الوقت الإضافي", "EXTRA TIME"),
    RESULT("النتيجة", "RESULT"),
    GOAL("هدف", "GOAL"),
    GREAT_GOAL("هدف عالمي", "WONDER GOAL"),
    PENALTY_GOAL("هدف من ركلة جزاء", "PENALTY GOAL"),
    OWN_GOAL("هدف عكسي", "OWN GOAL"),
    YELLOW_CARD("بطاقة صفراء", "YELLOW CARD"),
    RED_CARD("بطاقة حمراء", "RED CARD"),
    SECOND_YELLOW("صفراء ثانية", "SECOND YELLOW"),
    SUBSTITUTION("تبديل", "SUBSTITUTION"),
    INJURY("إصابة", "INJURY"),
    PENALTY("ركلة جزاء", "PENALTY"),
    VAR_NO_GOAL("إلغاء الهدف", "NO GOAL"),
    VAR_GOAL("هدف صحيح", "GOAL CONFIRMED"),
    VAR_REVIEW("مراجعة الفيديو", "VAR REVIEW"),
    OFFSIDE("تسلل", "OFFSIDE"),
    SECOND_HALF("بداية الشوط الثاني", "SECOND HALF"),
    ADDED_TIME("الوقت بدل الضائع", "ADDED TIME"),
    IN("دخول", "IN"),
    OUT("خروج", "OUT"),
    MAN_OF_THE_MATCH("رجل المباراة", "MAN OF THE MATCH"),
    RATING("التقييم", "RATING"),
    GOALS("أهداف", "GOALS"),
    ASSISTS("صناعة", "ASSISTS"),
    CONTRIBUTIONS("مساهمات", "CONTRIBUTIONS"),
    NUMBER("الرقم", "NUMBER"),
    POSITION("المركز", "POSITION"),
    STAR("نجم المباراة", "STAR PLAYER"),
    LINEUP("التشكيلة", "LINE-UP"),
    SUBSTITUTES("البدلاء", "SUBSTITUTES"),
    STATISTICS("إحصائيات المباراة", "MATCH STATS"),
    FIRST_HALF_STATISTICS("إحصائيات الشوط الأول", "FIRST HALF STATS"),
    POSSESSION("الاستحواذ", "POSSESSION"),
    SHOTS("التسديدات", "SHOTS"),
    SHOTS_ON_TARGET("على المرمى", "ON TARGET"),
    CORNERS("الركنيات", "CORNERS"),
    FOULS("الأخطاء", "FOULS"),
    PASSES("التمريرات", "PASSES"),
    PASS_ACCURACY("دقة التمرير", "PASS ACCURACY"),
    YELLOW_CARDS("البطاقات الصفراء", "YELLOW CARDS"),
    RED_CARDS("البطاقات الحمراء", "RED CARDS"),
    OFFSIDES("التسلل", "OFFSIDES"),
    DISTANCE("المسافة (كم)", "DISTANCE (KM)"),
    PENALTIES("ركلات الترجيح", "PENALTIES"),
    AGGREGATE("المجموع", "AGGREGATE"),
    FIRST_LEG("الذهاب", "FIRST LEG"),
    SECOND_LEG("الإياب", "SECOND LEG"),
    VERSUS("ضد", "VS"),
    HIGHLIGHTS("ملخص المباراة", "MATCH HIGHLIGHTS"),
    ALL_GOALS("أهداف المباراة", "ALL THE GOALS"),
    COMEBACK("ريمونتادا", "COMEBACK"),
    FIERY("مباراة نارية", "ON FIRE"),
    FIRST_HALF_SUMMARY("ملخص الشوط الأول", "FIRST HALF"),
    SECOND_HALF_SUMMARY("ملخص الشوط الثاني", "SECOND HALF"),
    BEST_MOMENTS("أفضل لقطات المباراة", "BEST MOMENTS"),
    BEST_SAVES("أفضل التصديات", "BEST SAVES"),
    THE_END("نهاية المباراة", "THE END"),
    SEE_YOU("إلى اللقاء", "SEE YOU"),
    BEST_PLAYER("أفضل لاعب", "BEST PLAYER"),
    TOP_SCORER("هداف المباراة", "TOP SCORER"),
    ASSIST_MAKER("صاحب التمريرة الحاسمة", "ASSIST MAKER"),
    PLAYER_CARD("بطاقة اللاعب", "PLAYER CARD"),
    COMPARISON("مقارنة", "HEAD TO HEAD"),
    MINUTES("دقائق", "MINUTES"),
    FINAL_RESULT("النتيجة النهائية", "FINAL SCORE"),
    COACH_PICK("البدلاء", "BENCH"),
    ;

    fun of(language: GraphicLanguage): String = if (language == GraphicLanguage.ARABIC) arabic else english
}

val MatchEvent.word: Word
    get() = when (this) {
        MatchEvent.GOAL -> Word.GOAL
        MatchEvent.GREAT_GOAL -> Word.GREAT_GOAL
        MatchEvent.PENALTY_GOAL -> Word.PENALTY_GOAL
        MatchEvent.OWN_GOAL -> Word.OWN_GOAL
        MatchEvent.YELLOW_CARD -> Word.YELLOW_CARD
        MatchEvent.RED_CARD -> Word.RED_CARD
        MatchEvent.SECOND_YELLOW -> Word.SECOND_YELLOW
        MatchEvent.SUBSTITUTION -> Word.SUBSTITUTION
        MatchEvent.INJURY -> Word.INJURY
        MatchEvent.PENALTY -> Word.PENALTY
        MatchEvent.VAR_NO_GOAL -> Word.VAR_NO_GOAL
        MatchEvent.VAR_GOAL -> Word.VAR_GOAL
        MatchEvent.OFFSIDE -> Word.OFFSIDE
        MatchEvent.HALF_TIME -> Word.HALF_TIME
        MatchEvent.SECOND_HALF -> Word.SECOND_HALF
        MatchEvent.FULL_TIME -> Word.FULL_TIME
        MatchEvent.ADDED_TIME -> Word.ADDED_TIME
    }

val PlayerAward.word: Word
    get() = when (this) {
        PlayerAward.MAN_OF_THE_MATCH -> Word.MAN_OF_THE_MATCH
        PlayerAward.BEST_PLAYER -> Word.BEST_PLAYER
        PlayerAward.STAR -> Word.STAR
        PlayerAward.TOP_SCORER -> Word.TOP_SCORER
        PlayerAward.ASSIST_MAKER -> Word.ASSIST_MAKER
    }

val StatKind.word: Word
    get() = when (this) {
        StatKind.POSSESSION -> Word.POSSESSION
        StatKind.SHOTS -> Word.SHOTS
        StatKind.SHOTS_ON_TARGET -> Word.SHOTS_ON_TARGET
        StatKind.CORNERS -> Word.CORNERS
        StatKind.FOULS -> Word.FOULS
        StatKind.PASSES -> Word.PASSES
        StatKind.PASS_ACCURACY -> Word.PASS_ACCURACY
        StatKind.YELLOW_CARDS -> Word.YELLOW_CARDS
        StatKind.RED_CARDS -> Word.RED_CARDS
        StatKind.OFFSIDES -> Word.OFFSIDES
        StatKind.DISTANCE_KM -> Word.DISTANCE
    }
