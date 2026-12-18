package com.montajpro.core.templates

import com.montajpro.core.model.AspectRatio
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.VisualEffect

private const val WHITE = 0xFFFFFFFF
private const val BLACK = 0xFF000000
private const val INK = 0xFF16161C
private const val YELLOW = 0xFFFFE14D
private const val GOLD = 0xFFF4C860
private const val RED = 0xFFE53935
private const val BLUE = 0xFF0B5ED7
private const val GREEN = 0xFF0F8A4B
private const val VIOLET = 0xFF7C3AED
private const val SHADE = 0xC0000000

/** A very large line with an outline, readable over any picture. */
private fun big(y: Int, size: Int = 110, color: Long = WHITE, second: Long = 0) = TextStyleSpec(
    sizePermille = size,
    posYPermille = y,
    colorArgb = color,
    gradientArgb = second,
    strokeColorArgb = BLACK,
    strokePermille = 40,
)

private fun line(y: Int, size: Int = 56, color: Long = WHITE) =
    TextStyleSpec(sizePermille = size, posYPermille = y, colorArgb = color, strokeColorArgb = BLACK, strokePermille = 30)

/** A line on a rounded label. */
private fun tag(y: Int, fill: Long, color: Long = WHITE, size: Int = 56) = TextStyleSpec(
    sizePermille = size,
    posYPermille = y,
    colorArgb = color,
    shadow = false,
    backgroundArgb = fill,
    backgroundRadiusPermille = 500,
    backgroundPaddingPermille = 320,
)

private fun fx(effect: VisualEffect, intensity: Int) = ClipEffect(effect, intensity = intensity)

private fun slot(
    id: String,
    label: Said,
    sample: Said,
    moment: Moment,
    style: TextStyleSpec,
    enter: EdgeMotion = EdgeMotion.FADE,
    loop: LoopMotion = LoopMotion.NONE,
    delayMs: Int = 150,
) = TextSlot(id, label, sample, moment, style, enter = enter, loop = loop, delayMs = delayMs)

private val TITLE = Said("العنوان", "Title")
private val SUBTITLE = Said("سطر تحت العنوان", "Line under the title")
private val ENDING = Said("جملة الختام", "Closing line")
private val CONTACT = Said("وسيلة التواصل", "How to reach you")
private val FROM = Said("اسم المهنّئ", "Greeting from")

/** One line for each of the first [count] shots. */
private fun numbered(
    prefix: String,
    count: Int,
    label: Said,
    samples: List<Said>,
    style: TextStyleSpec,
    enter: EdgeMotion,
) = (0 until count).map { i ->
    slot("$prefix${i + 1}", Said("${label.ar} ${i + 1}", "${label.en} ${i + 1}"), samples[i], Moment.Shot(i), style, enter)
}

private val social = listOf(
    MontageTemplate(
        id = "social.hook",
        category = TemplateCategory.SOCIAL,
        name = Said("افتتاحية تشدّ المشاهد", "Scroll stopper"),
        about = Said("جملة قوية في البداية، قطعات سريعة، ودعوة للمتابعة.", "A strong opening line, quick cuts and a call to follow."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 8,
        styles = listOf(
            ShotStyle(1600, TransitionKind.FLASH, 300, LoopMotion.KEN_BURNS_IN, 50, ColorFilter.PUNCHY),
            ShotStyle(1400, TransitionKind.ZOOM, 400, LoopMotion.KEN_BURNS_IN, 40, ColorFilter.PUNCHY),
            ShotStyle(1400, TransitionKind.WHIP_PAN, 400, LoopMotion.KEN_BURNS_OUT, 40, ColorFilter.PUNCHY),
        ),
        texts = listOf(
            slot("hook", TITLE, Said("انتبه قبل أن تفوتك", "Wait, don't miss this"), Moment.Opening, big(300, 104, YELLOW), EdgeMotion.POP, delayMs = 0),
            slot("watch", SUBTITLE, Said("شاهد حتى النهاية", "Watch to the end"), Moment.Shot(1), line(740), EdgeMotion.SLIDE_UP),
            slot("cta", ENDING, Said("تابعني للمزيد", "Follow for more"), Moment.Closing, tag(760, RED), EdgeMotion.BOUNCE),
        ),
        topArgb = 0xFFFF5F6D,
        bottomArgb = 0xFF3A1C71,
    ),
    MontageTemplate(
        id = "social.top",
        category = TemplateCategory.SOCIAL,
        name = Said("قائمة الأفضل", "Top list"),
        about = Said("عنوان ثابت، ورقم واسم لكل لقطة.", "A fixed title, with a number and name on each shot."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 5,
        styles = listOf(ShotStyle(2600, TransitionKind.SLIDE_UP, 450, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.VIVID)),
        texts = listOf(
            slot("title", TITLE, Said("أفضل الاختيارات", "Our top picks"), Moment.Whole, tag(150, YELLOW, INK, 62)),
        ) + numbered(
            "item", 5, Said("العنصر", "Item"),
            listOf(
                Said("١. الأول", "1. First"), Said("٢. الثاني", "2. Second"), Said("٣. الثالث", "3. Third"),
                Said("٤. الرابع", "4. Fourth"), Said("٥. الخامس", "5. Fifth"),
            ),
            big(730, 82), EdgeMotion.SLIDE_LEFT,
        ),
        topArgb = 0xFFF7971E,
        bottomArgb = 0xFF6A1B9A,
    ),
    MontageTemplate(
        id = "social.fast",
        category = TemplateCategory.SOCIAL,
        name = Said("إيقاع سريع", "Fast beat"),
        about = Said("لقطات خاطفة بانتقالات حادّة.", "Very short shots with sharp changes."),
        aspect = AspectRatio.R9_16,
        minShots = 4,
        maxShots = 15,
        styles = listOf(
            ShotStyle(700, TransitionKind.GLITCH, 200, LoopMotion.KEN_BURNS_IN, 60, ColorFilter.VIVID),
            ShotStyle(700, TransitionKind.ZOOM, 200, LoopMotion.KEN_BURNS_OUT, 60, ColorFilter.VIVID),
            ShotStyle(700, TransitionKind.SHAKE, 200, LoopMotion.KEN_BURNS_IN, 60, ColorFilter.VIVID),
            ShotStyle(700, TransitionKind.FLASH, 200, LoopMotion.KEN_BURNS_OUT, 60, ColorFilter.VIVID),
        ),
        texts = listOf(
            slot("start", TITLE, Said("جاهز؟", "Ready?"), Moment.Opening, big(470, 150), EdgeMotion.POP, delayMs = 0),
            slot("end", ENDING, Said("المزيد قريباً", "More soon"), Moment.Closing, big(470, 100, YELLOW), EdgeMotion.ZOOM_IN, delayMs = 0),
        ),
        topArgb = 0xFF00F5A0,
        bottomArgb = 0xFF0B1026,
    ),
    MontageTemplate(
        id = "social.cinematic",
        category = TemplateCategory.SOCIAL,
        name = Said("مشهد سينمائي", "Cinematic scene"),
        about = Said("عرض أفقي هادئ بشريطين سينمائيين وذوبان بين اللقطات.", "A calm wide film with cinema bars and dissolves."),
        aspect = AspectRatio.R16_9,
        minShots = 2,
        maxShots = 8,
        styles = listOf(
            ShotStyle(
                3500, TransitionKind.MIX_DISSOLVE, 1000, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.CINEMA, 90,
                listOf(fx(VisualEffect.LETTERBOX, 50)),
            ),
        ),
        texts = listOf(
            slot("title", TITLE, Said("حكاية يوم", "A day's story"), Moment.Opening, line(470, 100), delayMs = 400),
            slot("subtitle", SUBTITLE, Said("فيلم قصير", "A short film"), Moment.Opening, line(660, 60, GOLD), delayMs = 900),
            slot("end", ENDING, Said("النهاية", "The end"), Moment.Closing, line(500, 80), delayMs = 900),
        ),
        topArgb = 0xFF2C5364,
        bottomArgb = 0xFF0F2027,
    ),
    MontageTemplate(
        id = "social.fitness",
        category = TemplateCategory.SOCIAL,
        name = Said("تمرين اليوم", "Workout of the day"),
        about = Said("إيقاع قوي مع اهتزاز عند كل قطعة.", "A hard beat that shakes on every cut."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 8,
        styles = listOf(ShotStyle(1400, TransitionKind.SHAKE, 300, LoopMotion.KEN_BURNS_IN, 50, ColorFilter.DRAMA)),
        texts = listOf(
            slot("title", TITLE, Said("تمرين اليوم", "Today's workout"), Moment.Opening, big(220, 112, WHITE, 0xFFFF5252), EdgeMotion.BOUNCE, delayMs = 0),
            slot("sets", Said("تفاصيل التمرين", "Workout details"), Said("٣ جولات × ١٢", "3 sets × 12"), Moment.Shot(1), tag(760, RED), EdgeMotion.POP),
            slot("end", ENDING, Said("لا تتوقف", "Keep going"), Moment.Closing, big(500, 130, YELLOW), EdgeMotion.ZOOM_OUT),
        ),
        topArgb = 0xFF434343,
        bottomArgb = 0xFF7F0000,
    ),
)

private val business = listOf(
    MontageTemplate(
        id = "biz.offer",
        category = TemplateCategory.BUSINESS,
        name = Said("عرض خاص", "Special offer"),
        about = Said("شارة ثابتة، قيمة العرض بخط كبير، ورقم التواصل.", "A badge, the offer in large type and your contact."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 6,
        styles = listOf(ShotStyle(2400, TransitionKind.MIX_PUSH_LEFT, 600, LoopMotion.KEN_BURNS_IN, 35, ColorFilter.BRIGHT)),
        texts = listOf(
            slot("badge", Said("الشارة", "Badge"), Said("عرض خاص", "Special offer"), Moment.Whole, tag(130, RED, WHITE, 62)),
            slot("deal", Said("قيمة العرض", "The offer"), Said("خصم ٣٠٪", "30% off"), Moment.Opening, big(480, 150, YELLOW), EdgeMotion.POP),
            slot("terms", Said("تفاصيل العرض", "Details"), Said("لفترة محدودة", "Limited time"), Moment.Opening, line(620), EdgeMotion.SLIDE_UP, delayMs = 500),
            slot("contact", CONTACT, Said("للتواصل: اكتب رقمك", "Call: your number"), Moment.Closing, tag(790, WHITE, INK), EdgeMotion.SLIDE_UP),
        ),
        topArgb = 0xFFED213A,
        bottomArgb = 0xFF93291E,
    ),
    MontageTemplate(
        id = "biz.car",
        category = TemplateCategory.BUSINESS,
        name = Said("خدمة سيارات", "Car service"),
        about = Said("إعلان مركز صيانة أو تغيير زيت: الخدمات والعرض والعنوان.", "For a service or oil change centre: services, offer, address."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 6,
        styles = listOf(ShotStyle(2400, TransitionKind.MIX_WIPE, 600, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.CRISP)),
        texts = listOf(
            slot("brand", Said("اسم المركز", "Centre name"), Said("اسم المركز", "Your centre"), Moment.Whole, tag(130, BLUE, WHITE, 60)),
            slot("headline", TITLE, Said("حان وقت تغيير الزيت؟", "Time for an oil change?"), Moment.Opening, big(690, 84), EdgeMotion.SLIDE_UP),
            slot("services", Said("الخدمات", "Services"), Said("زيت · فلاتر · فحص", "Oil · Filters · Check"), Moment.Shot(1), big(690, 70, YELLOW), EdgeMotion.SLIDE_LEFT),
            slot("price", Said("العرض أو السعر", "Offer or price"), Said("اكتب عرضك هنا", "Your offer here"), Moment.Shot(2), tag(690, YELLOW, INK, 62), EdgeMotion.POP),
            slot("visit", Said("العنوان والرقم", "Address and number"), Said("زورونا: العنوان والرقم", "Visit us: address, number"), Moment.Closing, tag(800, SHADE, WHITE, 50), EdgeMotion.SLIDE_UP, delayMs = 500),
        ),
        topArgb = 0xFF1D4ED8,
        bottomArgb = 0xFF0B1220,
    ),
    MontageTemplate(
        id = "biz.product",
        category = TemplateCategory.BUSINESS,
        name = Said("منتج جديد", "New product"),
        about = Said("مربع للمنشورات: اسم المنتج وميزته وزر الطلب.", "Square: the product, what makes it good, how to order."),
        aspect = AspectRatio.R1_1,
        minShots = 2,
        maxShots = 5,
        styles = listOf(ShotStyle(2800, TransitionKind.MIX_ZOOM, 700, LoopMotion.KEN_BURNS_IN, 40, ColorFilter.CLEAN)),
        texts = listOf(
            slot("new", Said("الشارة", "Badge"), Said("جديد", "New"), Moment.Opening, tag(130, INK, GOLD, 64), EdgeMotion.BOUNCE),
            slot("product", Said("اسم المنتج", "Product name"), Said("اسم المنتج", "Product name"), Moment.Opening, big(820, 96), EdgeMotion.SLIDE_UP),
            slot("feature", Said("أهم ميزة", "Main feature"), Said("ميزة تهم عميلك", "Why they'll love it"), Moment.Shot(1), line(750, 60), EdgeMotion.WORDS),
            slot("order", Said("دعوة للطلب", "Call to order"), Said("اطلبه الآن", "Order now"), Moment.Closing, tag(900, GREEN), EdgeMotion.POP, delayMs = 500),
        ),
        topArgb = 0xFFE6DADA,
        bottomArgb = 0xFF274046,
    ),
    MontageTemplate(
        id = "biz.services",
        category = TemplateCategory.BUSINESS,
        name = Said("قائمة خدماتنا", "Our services"),
        about = Said("خدمة لكل لقطة، ثم رقم التواصل.", "One service per shot, then your contact."),
        aspect = AspectRatio.R4_5,
        minShots = 3,
        maxShots = 6,
        styles = listOf(ShotStyle(2200, TransitionKind.WIPE, 500, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.FRESH)),
        texts = listOf(
            slot("title", TITLE, Said("خدماتنا", "Our services"), Moment.Whole, tag(100, VIOLET, WHITE, 66)),
        ) + numbered(
            "service", 6, Said("الخدمة", "Service"),
            listOf(
                Said("الخدمة الأولى", "First service"), Said("الخدمة الثانية", "Second service"),
                Said("الخدمة الثالثة", "Third service"), Said("الخدمة الرابعة", "Fourth service"),
                Said("الخدمة الخامسة", "Fifth service"), Said("الخدمة السادسة", "Sixth service"),
            ),
            tag(770, SHADE, WHITE, 60), EdgeMotion.SLIDE_LEFT,
        ) + slot("contact", CONTACT, Said("اتصل بنا: اكتب رقمك", "Call: your number"), Moment.Closing, line(900, 52, YELLOW), delayMs = 600),
        topArgb = 0xFF11998E,
        bottomArgb = 0xFF0B3D2E,
    ),
    MontageTemplate(
        id = "biz.opening",
        category = TemplateCategory.BUSINESS,
        name = Said("افتتاح جديد", "Grand opening"),
        about = Said("إعلان افتتاح بالاسم والتاريخ والموقع، مع قصاصات ملوّنة.", "Name, date and place of your opening, with confetti."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 6,
        styles = listOf(
            ShotStyle(2600, TransitionKind.CURTAIN, 600, LoopMotion.KEN_BURNS_OUT, 35, ColorFilter.WARM, effects = listOf(fx(VisualEffect.CONFETTI, 45))),
            ShotStyle(2400, TransitionKind.CURTAIN, 600, LoopMotion.KEN_BURNS_IN, 35, ColorFilter.WARM),
        ),
        texts = listOf(
            slot("soon", TITLE, Said("قريباً الافتتاح", "Opening soon"), Moment.Opening, big(310, 96), EdgeMotion.BOUNCE),
            slot("name", Said("اسم المتجر", "Shop name"), Said("اسم متجرك", "Your shop"), Moment.Opening, big(450, 110, WHITE, GOLD), EdgeMotion.POP, delayMs = 500),
            slot("date", Said("التاريخ", "Date"), Said("اكتب التاريخ", "The date"), Moment.Closing, tag(640, GOLD, INK, 60), EdgeMotion.SLIDE_UP),
            slot("place", Said("الموقع", "Place"), Said("اكتب الموقع", "The place"), Moment.Closing, line(750), EdgeMotion.SLIDE_UP, delayMs = 500),
        ),
        topArgb = 0xFFF7B733,
        bottomArgb = 0xFF7B1F1F,
    ),
)

private val vlog = listOf(
    MontageTemplate(
        id = "vlog.day",
        category = TemplateCategory.VLOG,
        name = Said("يوم معي", "A day with me"),
        about = Said("من الصباح إلى المساء، بدفع للأعلى بين اللقطات.", "Morning to evening, each shot pushing the last one up."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 10,
        styles = listOf(ShotStyle(2200, TransitionKind.MIX_PUSH_UP, 600, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.BRIGHT)),
        texts = listOf(
            slot("title", TITLE, Said("يوم معي", "A day with me"), Moment.Opening, big(260, 120), EdgeMotion.WORDS),
            slot("morning", Said("اللقطة الأولى", "First shot"), Said("الصباح", "Morning"), Moment.Shot(0), tag(760, WHITE, INK), EdgeMotion.SLIDE_RIGHT, delayMs = 400),
            slot("noon", Said("اللقطة الثانية", "Second shot"), Said("الظهيرة", "Midday"), Moment.Shot(1), tag(760, WHITE, INK), EdgeMotion.SLIDE_RIGHT),
            slot("evening", Said("اللقطة الأخيرة", "Last shot"), Said("المساء", "Evening"), Moment.Closing, tag(760, WHITE, INK), EdgeMotion.SLIDE_RIGHT),
        ),
        topArgb = 0xFF56CCF2,
        bottomArgb = 0xFF2F80ED,
    ),
    MontageTemplate(
        id = "vlog.travel",
        category = TemplateCategory.VLOG,
        name = Said("رحلة سفر", "Travel"),
        about = Said("اسم المدينة بخط كبير، وانتقالات دائرية وذوبان بألوان صيفية.", "The city in large type, circles and dissolves in summer colours."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 10,
        styles = listOf(
            ShotStyle(2600, TransitionKind.MIX_DISSOLVE, 700, LoopMotion.KEN_BURNS_OUT, 35, ColorFilter.SUMMER),
            ShotStyle(2600, TransitionKind.MIX_CIRCLE, 700, LoopMotion.KEN_BURNS_IN, 35, ColorFilter.SUMMER),
        ),
        texts = listOf(
            slot("city", Said("اسم المكان", "Place"), Said("اسم المدينة", "City name"), Moment.Opening, big(420, 130), EdgeMotion.ZOOM_OUT),
            slot("note", SUBTITLE, Said("رحلة لا تُنسى", "A trip to remember"), Moment.Opening, line(550, 60, YELLOW), delayMs = 700),
            slot("end", ENDING, Said("إلى لقاء قريب", "See you soon"), Moment.Closing, line(500, 76), delayMs = 600),
        ),
        topArgb = 0xFFFF9966,
        bottomArgb = 0xFF005C97,
    ),
    MontageTemplate(
        id = "vlog.memories",
        category = TemplateCategory.VLOG,
        name = Said("ألبوم ذكريات", "Memory album"),
        about = Said("ملمس فيلم قديم مع احتراق الشريط بين الصور.", "An old film look with film burns between pictures."),
        aspect = AspectRatio.R4_5,
        minShots = 3,
        maxShots = 12,
        styles = listOf(
            ShotStyle(
                3000, TransitionKind.FILM_BURN, 600, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.VINTAGE,
                effects = listOf(fx(VisualEffect.GRAIN, 35)),
            ),
        ),
        texts = listOf(
            slot("title", TITLE, Said("ذكرياتنا", "Our memories"), Moment.Opening, big(780, 112, 0xFFFFF2D8), EdgeMotion.FADE, delayMs = 400),
            slot("year", Said("السنة أو المناسبة", "Year or occasion"), Said("اكتب السنة", "The year"), Moment.Opening, line(900, 52), delayMs = 900),
            slot("end", ENDING, Said("وللحكاية بقية", "To be continued"), Moment.Closing, line(850, 64, 0xFFFFF2D8), delayMs = 600),
        ),
        topArgb = 0xFFC9A46A,
        bottomArgb = 0xFF4A3426,
    ),
)

private val learn = listOf(
    MontageTemplate(
        id = "learn.steps",
        category = TemplateCategory.LEARN,
        name = Said("خطوة بخطوة", "Step by step"),
        about = Said("شرح بعنوان ثابت وجملة لكل خطوة.", "A how-to with a fixed title and a line per step."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 6,
        styles = listOf(ShotStyle(3000, TransitionKind.WIPE, 500, filter = ColorFilter.CLEAN)),
        texts = listOf(
            slot("title", TITLE, Said("طريقة العمل", "How it's done"), Moment.Whole, tag(130, VIOLET, WHITE, 62)),
        ) + numbered(
            "step", 6, Said("الخطوة", "Step"),
            listOf(
                Said("١. الخطوة الأولى", "1. First step"), Said("٢. الخطوة الثانية", "2. Second step"),
                Said("٣. الخطوة الثالثة", "3. Third step"), Said("٤. الخطوة الرابعة", "4. Fourth step"),
                Said("٥. الخطوة الخامسة", "5. Fifth step"), Said("٦. الخطوة السادسة", "6. Sixth step"),
            ),
            tag(760, WHITE, INK, 58), EdgeMotion.SLIDE_UP,
        ),
        topArgb = 0xFF8E2DE2,
        bottomArgb = 0xFF1F1147,
    ),
    MontageTemplate(
        id = "learn.compare",
        category = TemplateCategory.LEARN,
        name = Said("قبل وبعد", "Before and after"),
        about = Said("لقطتان: يمسح «بعد» «قبل» ببطء.", "Two shots: after slowly wipes over before."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 2,
        styles = listOf(
            ShotStyle(3000, loop = LoopMotion.KEN_BURNS_IN, loopPercent = 20),
            ShotStyle(3400, TransitionKind.MIX_WIPE, 1400, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.VIVID),
        ),
        texts = listOf(
            slot("title", TITLE, Said("شاهد الفرق", "See the difference"), Moment.Whole, big(140, 84)),
            slot("before", Said("اسم اللقطة الأولى", "First label"), Said("قبل", "Before"), Moment.Shot(0), tag(780, SHADE, WHITE, 76), EdgeMotion.POP),
            slot("after", Said("اسم اللقطة الثانية", "Second label"), Said("بعد", "After"), Moment.Shot(1), tag(780, GREEN, WHITE, 76), EdgeMotion.POP, delayMs = 1200),
        ),
        topArgb = 0xFF616161,
        bottomArgb = 0xFF0F8A4B,
    ),
    MontageTemplate(
        id = "learn.fact",
        category = TemplateCategory.LEARN,
        name = Said("هل تعلم؟", "Did you know?"),
        about = Said("معلومة تظهر كلمة كلمة فوق صورة أو مقطع.", "A fact that appears word by word."),
        aspect = AspectRatio.R9_16,
        minShots = 1,
        maxShots = 3,
        styles = listOf(ShotStyle(4500, TransitionKind.MIX_DISSOLVE, 700, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.DEEP)),
        texts = listOf(
            slot("head", TITLE, Said("هل تعلم؟", "Did you know?"), Moment.Whole, tag(220, YELLOW, INK, 78), EdgeMotion.BOUNCE),
            slot(
                "fact", Said("المعلومة", "The fact"),
                Said("اكتب المعلومة هنا في سطر أو سطرين", "Write your fact here in a line or two"),
                Moment.Whole, tag(480, SHADE, WHITE, 60).copy(backgroundRadiusPermille = 200, maxWidthPercent = 84),
                EdgeMotion.WORDS, delayMs = 600,
            ),
            slot("follow", ENDING, Said("تابع للمزيد", "Follow for more"), Moment.Closing, line(780), delayMs = 2500),
        ),
        topArgb = 0xFF0F3460,
        bottomArgb = 0xFF16A085,
    ),
)

private fun greeting(
    id: String,
    name: Said,
    about: Said,
    headline: Said,
    wish: Said,
    shot: ShotStyle,
    headlineStyle: TextStyleSpec,
    wishStyle: TextStyleSpec,
    maxShots: Int,
    top: Long,
    bottom: Long,
    category: TemplateCategory = TemplateCategory.OCCASION,
) = MontageTemplate(
    id = id,
    category = category,
    name = name,
    about = about,
    aspect = AspectRatio.R9_16,
    minShots = 1,
    maxShots = maxShots,
    styles = listOf(shot),
    texts = listOf(
        slot("headline", TITLE, headline, Moment.Opening, headlineStyle, EdgeMotion.ZOOM_IN, delayMs = 300),
        slot("wish", SUBTITLE, wish, Moment.Opening, wishStyle, EdgeMotion.SLIDE_UP, delayMs = 900),
        slot("from", FROM, Said("من: اكتب اسمك", "From: your name"), Moment.Closing, tag(770, SHADE, WHITE, 52), EdgeMotion.FADE, delayMs = 1400),
    ),
    topArgb = top,
    bottomArgb = bottom,
)

private val occasions = listOf(
    greeting(
        id = "occ.eid",
        name = Said("تهنئة العيد", "Eid greeting"),
        about = Said("«عيدكم مبارك» بالذهبي مع لمعات.", "A golden Eid greeting with sparkles."),
        headline = Said("عيدكم مبارك", "Eid Mubarak"),
        wish = Said("تقبّل الله منا ومنكم", "Blessings to you and yours"),
        shot = ShotStyle(
            3200, TransitionKind.MIX_CIRCLE, 800, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.GOLD_TONE, 60,
            listOf(fx(VisualEffect.SPARKLE, 45)),
        ),
        headlineStyle = big(380, 130, 0xFFFFF0C2, GOLD),
        wishStyle = line(520, 58),
        maxShots = 5,
        top = 0xFF0F3443,
        bottom = 0xFF34E89E,
    ),
    greeting(
        id = "occ.ramadan",
        name = Said("رمضان كريم", "Ramadan greeting"),
        about = Said("إضاءة دافئة وأضواء ناعمة.", "Warm light and soft glowing dots."),
        headline = Said("رمضان كريم", "Ramadan Kareem"),
        wish = Said("كل عام وأنتم بخير", "Wishing you a blessed month"),
        shot = ShotStyle(
            3200, TransitionKind.MIX_DISSOLVE, 900, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.CANDLE, 80,
            listOf(fx(VisualEffect.BOKEH_LIGHTS, 40)),
        ),
        headlineStyle = big(360, 112, GOLD).copy(glowArgb = 0xFFF4A93B),
        wishStyle = line(500, 60),
        maxShots = 5,
        top = 0xFF1A1A40,
        bottom = 0xFF7A4B16,
    ),
    greeting(
        id = "occ.national",
        name = Said("اليوم الوطني", "National day"),
        about = Said("تهنئة باليوم الوطني السعودي مع ألعاب نارية.", "A Saudi National Day greeting with fireworks."),
        headline = Said("دام عزك يا وطن", "Long live our nation"),
        wish = Said("اليوم الوطني السعودي", "Saudi National Day"),
        shot = ShotStyle(
            2600, TransitionKind.MIX_BLINDS, 600, LoopMotion.KEN_BURNS_IN, 30,
            effects = listOf(fx(VisualEffect.FIREWORKS, 45)),
        ),
        headlineStyle = big(370, 104),
        wishStyle = tag(520, GREEN, WHITE, 58),
        maxShots = 6,
        top = 0xFF006C35,
        bottom = 0xFF02210F,
    ),
    MontageTemplate(
        id = "occ.invite",
        category = TemplateCategory.OCCASION,
        name = Said("دعوة مناسبة", "Invitation"),
        about = Said("دعوة بالمناسبة واليوم والمكان.", "The occasion, the day and the place."),
        aspect = AspectRatio.R4_5,
        minShots = 1,
        maxShots = 4,
        styles = listOf(ShotStyle(3500, TransitionKind.MIX_DOORS, 800, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.SOFT)),
        texts = listOf(
            slot("invite", SUBTITLE, Said("يسرّنا دعوتكم", "You are invited"), Moment.Whole, line(140, 58), delayMs = 200),
            slot("event", Said("اسم المناسبة", "Occasion"), Said("اسم المناسبة", "The occasion"), Moment.Whole, big(300, 100, 0xFFFFF0C2, GOLD), EdgeMotion.ZOOM_IN, delayMs = 600),
            slot("date", Said("اليوم والتاريخ", "Day and date"), Said("اليوم والتاريخ", "Day and date"), Moment.Closing, tag(780, WHITE, INK), EdgeMotion.SLIDE_UP, delayMs = 900),
            slot("place", Said("المكان", "Place"), Said("اكتب المكان", "The place"), Moment.Closing, line(895), EdgeMotion.SLIDE_UP, delayMs = 1300),
        ),
        topArgb = 0xFF8E6E8E,
        bottomArgb = 0xFF2B1B3D,
    ),
    MontageTemplate(
        id = "occ.quote",
        category = TemplateCategory.OCCASION,
        name = Said("اقتباس", "Quote"),
        about = Said("مربع هادئ: الاقتباس يظهر كلمة كلمة واسم صاحبه.", "A calm square: the quote word by word, then its author."),
        aspect = AspectRatio.R1_1,
        minShots = 1,
        maxShots = 3,
        styles = listOf(
            ShotStyle(
                4500, TransitionKind.MIX_DISSOLVE, 900, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.FADE, 80,
                listOf(fx(VisualEffect.VIGNETTE, 60)),
            ),
        ),
        texts = listOf(
            slot(
                "quote", Said("الاقتباس", "Quote"),
                Said("اكتب هنا الاقتباس الذي يلهمك", "Write the line that inspires you"),
                Moment.Whole, line(430, 76).copy(maxWidthPercent = 82), EdgeMotion.WORDS, delayMs = 300,
            ),
            slot("author", Said("صاحب الاقتباس", "Author"), Said("— اسم القائل", "— Author"), Moment.Whole, line(740, 46, GOLD), delayMs = 1800),
        ),
        topArgb = 0xFF485563,
        bottomArgb = 0xFF14181F,
    ),
)

private val channel = listOf(
    MontageTemplate(
        id = "ch.intro",
        category = TemplateCategory.CHANNEL,
        name = Said("مقدمة قناة", "Channel intro"),
        about = Said("مقدمة أفقية قصيرة باسم القناة وشعارها.", "A short wide opener with your channel's name."),
        aspect = AspectRatio.R16_9,
        minShots = 2,
        maxShots = 4,
        styles = listOf(
            ShotStyle(1500, TransitionKind.MIX_BLINDS, 400, LoopMotion.KEN_BURNS_IN, 60, ColorFilter.VIVID),
            ShotStyle(1500, TransitionKind.MIX_ZOOM, 400, LoopMotion.KEN_BURNS_OUT, 60, ColorFilter.VIVID),
        ),
        texts = listOf(
            slot("name", Said("اسم القناة", "Channel name"), Said("اسم قناتك", "Your channel"), Moment.Whole, big(450, 150), EdgeMotion.POP),
            slot("tagline", Said("شعار القناة", "Tagline"), Said("شعار القناة هنا", "Your tagline"), Moment.Whole, tag(690, RED, WHITE, 55), EdgeMotion.SLIDE_UP, delayMs = 700),
        ),
        topArgb = 0xFFCB2D3E,
        bottomArgb = 0xFF23074D,
    ),
    MontageTemplate(
        id = "ch.outro",
        category = TemplateCategory.CHANNEL,
        name = Said("خاتمة وشكر", "Outro"),
        about = Said("خلفية ضبابية وشكر ودعوة للاشتراك.", "A blurred background, thanks and a call to subscribe."),
        aspect = AspectRatio.R16_9,
        minShots = 1,
        maxShots = 3,
        styles = listOf(
            ShotStyle(
                4500, TransitionKind.MIX_DISSOLVE, 800, LoopMotion.KEN_BURNS_OUT, 20, ColorFilter.DEEP,
                effects = listOf(fx(VisualEffect.BLUR, 35)),
            ),
        ),
        texts = listOf(
            slot("thanks", TITLE, Said("شكراً للمشاهدة", "Thanks for watching"), Moment.Whole, big(330, 120), EdgeMotion.ZOOM_IN),
            slot("subscribe", Said("دعوة للاشتراك", "Call to subscribe"), Said("اشترك وفعّل الجرس", "Subscribe for more"), Moment.Whole, tag(580, RED, WHITE, 66), EdgeMotion.POP, LoopMotion.PULSE, delayMs = 600),
            slot("next", ENDING, Said("انتظرونا في الحلقة القادمة", "See you next episode"), Moment.Closing, line(810, 60), delayMs = 1500),
        ),
        topArgb = 0xFF373B44,
        bottomArgb = 0xFF4286F4,
    ),
    MontageTemplate(
        id = "ch.review",
        category = TemplateCategory.CHANNEL,
        name = Said("مراجعة منتج", "Product review"),
        about = Said("عرض أفقي: المميزات ثم العيوب ثم الخلاصة.", "Wide: the good, the bad, then the verdict."),
        aspect = AspectRatio.R16_9,
        minShots = 3,
        maxShots = 6,
        styles = listOf(ShotStyle(3000, TransitionKind.MIX_PUSH_LEFT, 500, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.CLEAN)),
        texts = listOf(
            slot("product", Said("اسم المنتج", "Product"), Said("اسم المنتج", "Product name"), Moment.Whole, tag(110, INK, WHITE, 56)),
            slot("intro", TITLE, Said("مراجعة سريعة", "Quick review"), Moment.Opening, big(820, 100), EdgeMotion.SLIDE_UP),
            slot("good", Said("المميزات", "The good"), Said("أبرز المميزات", "What's good"), Moment.Shot(1), tag(840, GREEN, WHITE, 62), EdgeMotion.SLIDE_RIGHT),
            slot("bad", Said("العيوب", "The bad"), Said("أبرز العيوب", "What's not"), Moment.Shot(2), tag(840, RED, WHITE, 62), EdgeMotion.SLIDE_RIGHT),
            slot("verdict", ENDING, Said("الخلاصة والتقييم", "The verdict"), Moment.Closing, big(500, 104, YELLOW), EdgeMotion.POP, delayMs = 900),
        ),
        topArgb = 0xFF757F9A,
        bottomArgb = 0xFF1F2937,
    ),
)

private const val PINK = 0xFFFF80AB
private const val CYAN = 0xFF00E5FF
private const val CREAM = 0xFFFFF0C2

private val sports = listOf(
    MontageTemplate(
        id = "sport.goal",
        category = TemplateCategory.SPORTS,
        name = Said("لحظة الهدف", "Goal moment"),
        about = Said("نتيجة ثابتة، «هدف!» كبيرة، واسم صاحب الهدف.", "A fixed score, a big \"Goal!\" and the scorer's name."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 6,
        styles = listOf(
            ShotStyle(1800, TransitionKind.FLASH, 250, LoopMotion.KEN_BURNS_IN, 55, ColorFilter.EPIC, effects = listOf(fx(VisualEffect.SPEED_LINES, 35))),
            ShotStyle(2200, TransitionKind.ZOOM, 300, LoopMotion.KEN_BURNS_OUT, 45, ColorFilter.EPIC),
        ),
        texts = listOf(
            slot("score", Said("النتيجة", "Score"), Said("الفريق أ ٢ - ١ الفريق ب", "Team A 2 - 1 Team B"), Moment.Whole, tag(110, INK, WHITE, 52)),
            slot("goal", TITLE, Said("هدف!", "Goal!"), Moment.Opening, big(460, 170, YELLOW), EdgeMotion.POP, delayMs = 0),
            slot("scorer", Said("صاحب الهدف", "Scorer"), Said("اسم اللاعب", "Player name"), Moment.Shot(1), line(600, 66), EdgeMotion.SLIDE_LEFT),
            slot("cta", ENDING, Said("اشترك لملخصات أكثر", "Subscribe for more highlights"), Moment.Closing, tag(800, RED), EdgeMotion.BOUNCE),
        ),
        topArgb = 0xFF0B8457,
        bottomArgb = 0xFF04293A,
    ),
    MontageTemplate(
        id = "sport.lineup",
        category = TemplateCategory.SPORTS,
        name = Said("تشكيلة المباراة", "Match lineup"),
        about = Said("عنوان ثابت واسم لاعب على كل لقطة.", "A fixed title and a player's name on each shot."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 11,
        styles = listOf(ShotStyle(1500, TransitionKind.SLIDE_UP, 350, LoopMotion.PAN_RIGHT, 30, ColorFilter.CRISP)),
        texts = listOf(
            slot("title", TITLE, Said("التشكيلة الأساسية", "Starting eleven"), Moment.Whole, tag(130, GREEN, WHITE, 60)),
        ) + numbered(
            "player", 5, Said("اللاعب", "Player"),
            listOf(
                Said("الحارس", "Goalkeeper"), Said("قلب الدفاع", "Centre back"), Said("الظهير", "Full back"),
                Said("الوسط", "Midfielder"), Said("المهاجم", "Striker"),
            ),
            big(760, 84), EdgeMotion.SLIDE_RIGHT,
        ),
        topArgb = 0xFF1E5128,
        bottomArgb = 0xFF191A19,
    ),
    MontageTemplate(
        id = "sport.skills",
        category = TemplateCategory.SPORTS,
        name = Said("مهارات لاعب", "Player skills"),
        about = Said("قطعات خاطفة مع خطوط سرعة واسم اللاعب ورقمه.", "Quick cuts with speed lines, the player's name and number."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 10,
        styles = listOf(
            ShotStyle(1200, TransitionKind.WHIP_PAN, 250, LoopMotion.KEN_BURNS_IN, 50, ColorFilter.TEAL_ORANGE, effects = listOf(fx(VisualEffect.MOTION_BLUR, 25))),
            ShotStyle(1200, TransitionKind.GLITCH, 250, LoopMotion.KEN_BURNS_OUT, 50, ColorFilter.TEAL_ORANGE),
        ),
        texts = listOf(
            slot("name", Said("اسم اللاعب", "Player name"), Said("اسم اللاعب", "Player name"), Moment.Opening, big(300, 120, WHITE, CYAN), EdgeMotion.ZOOM_IN, delayMs = 0),
            slot("number", Said("الرقم", "Number"), Said("رقم ١٠", "Number 10"), Moment.Opening, tag(470, BLUE), EdgeMotion.POP, delayMs = 400),
            slot("end", ENDING, Said("موهبة استثنائية", "A rare talent"), Moment.Closing, big(500, 110, YELLOW), EdgeMotion.ZOOM_OUT),
        ),
        topArgb = 0xFF0F4C75,
        bottomArgb = 0xFF1B262C,
    ),
    MontageTemplate(
        id = "sport.match",
        category = TemplateCategory.SPORTS,
        name = Said("موعد المباراة", "Match day"),
        about = Said("الفريقان والموعد والملعب على إضاءة ملعب.", "Both teams, the time and the stadium under stage lights."),
        aspect = AspectRatio.R1_1,
        minShots = 1,
        maxShots = 3,
        styles = listOf(ShotStyle(3500, TransitionKind.MIX_ZOOM, 700, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.DRAMA, effects = listOf(fx(VisualEffect.STAGE_LIGHTS, 40)))),
        texts = listOf(
            slot("teams", Said("الفريقان", "Teams"), Said("الفريق أ × الفريق ب", "Team A vs Team B"), Moment.Whole, big(300, 88), EdgeMotion.ZOOM_IN),
            slot("when", Said("الموعد", "When"), Said("الجمعة ٩ مساءً", "Friday 9 PM"), Moment.Whole, tag(590, RED, WHITE, 58), EdgeMotion.SLIDE_UP, delayMs = 600),
            slot("place", Said("الملعب", "Stadium"), Said("اسم الملعب", "Stadium name"), Moment.Closing, line(700), delayMs = 900),
        ),
        topArgb = 0xFF2D4263,
        bottomArgb = 0xFF191919,
    ),
)

private val religion = listOf(
    MontageTemplate(
        id = "rel.verse",
        category = TemplateCategory.RELIGION,
        name = Said("آية وتدبّر", "A verse to reflect on"),
        about = Said("الآية تظهر كلمة كلمة على إضاءة هادئة، ثم اسم السورة.", "The verse appears word by word on calm light, then its reference."),
        aspect = AspectRatio.R9_16,
        minShots = 1,
        maxShots = 4,
        styles = listOf(ShotStyle(5000, TransitionKind.MIX_DISSOLVE, 1200, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.CALM, effects = listOf(fx(VisualEffect.FIREFLIES, 30)))),
        texts = listOf(
            slot("verse", Said("الآية", "Verse"), Said("﴿ اكتب الآية هنا ﴾", "Write the verse here"), Moment.Whole, line(430, 70, CREAM).copy(maxWidthPercent = 84), EdgeMotion.WORDS, delayMs = 300),
            slot("ref", Said("السورة والآية", "Reference"), Said("سورة ... الآية ...", "Surah ..., verse ..."), Moment.Whole, line(700, 44, GOLD), delayMs = 2000),
            slot("reflect", ENDING, Said("تدبّر", "Reflect"), Moment.Closing, tag(820, SHADE, WHITE, 50), delayMs = 1500),
        ),
        topArgb = 0xFF134E5E,
        bottomArgb = 0xFF0B2027,
    ),
    MontageTemplate(
        id = "rel.hadith",
        category = TemplateCategory.RELIGION,
        name = Said("حديث شريف", "Hadith"),
        about = Said("مربع هادئ: الحديث كلمة كلمة ثم راويه.", "A calm square: the hadith word by word, then its source."),
        aspect = AspectRatio.R1_1,
        minShots = 1,
        maxShots = 3,
        styles = listOf(ShotStyle(4500, TransitionKind.MIX_CIRCLE, 900, LoopMotion.KEN_BURNS_OUT, 20, ColorFilter.SOFT, 80, listOf(fx(VisualEffect.VIGNETTE, 55)))),
        texts = listOf(
            slot("header", Said("المقدمة", "Opening"), Said("قال رسول الله ﷺ", "The Prophet ﷺ said"), Moment.Whole, tag(150, GREEN, WHITE, 52), delayMs = 200),
            slot("hadith", Said("نص الحديث", "Hadith text"), Said("اكتب نص الحديث هنا", "Write the hadith here"), Moment.Whole, line(450, 62).copy(maxWidthPercent = 82), EdgeMotion.WORDS, delayMs = 700),
            slot("source", Said("الراوي", "Source"), Said("رواه ...", "Narrated by ..."), Moment.Whole, line(760, 42, GOLD), delayMs = 2200),
        ),
        topArgb = 0xFF2C3E50,
        bottomArgb = 0xFF0E1A12,
    ),
    MontageTemplate(
        id = "rel.dhikr",
        category = TemplateCategory.RELIGION,
        name = Said("ذكر وتسبيح", "Dhikr"),
        about = Said("ذكر بالذهبي يكبر ببطء مع أضواء ناعمة.", "A golden remembrance that grows slowly among soft lights."),
        aspect = AspectRatio.R9_16,
        minShots = 1,
        maxShots = 5,
        styles = listOf(ShotStyle(3000, TransitionKind.MIX_DOORS, 800, LoopMotion.FLOAT, 30, ColorFilter.GOLD_TONE, 70, listOf(fx(VisualEffect.ORBS, 35)))),
        texts = listOf(
            slot("dhikr", TITLE, Said("سبحان الله وبحمده", "Glory and praise be to Allah"), Moment.Opening, big(420, 120, CREAM, GOLD), EdgeMotion.ZOOM_IN, delayMs = 300),
            slot("count", Said("العدد", "Count"), Said("١٠٠ مرة", "100 times"), Moment.Opening, tag(580, SHADE, WHITE, 52), EdgeMotion.SLIDE_UP, delayMs = 900),
            slot("second", ENDING, Said("سبحان الله العظيم", "Glory be to Allah the Almighty"), Moment.Shot(1), big(500, 100, CREAM, GOLD), EdgeMotion.ZOOM_IN, delayMs = 300),
        ),
        topArgb = 0xFF3E2C1C,
        bottomArgb = 0xFF0D0D0D,
    ),
    saying(
        id = "rel.morning",
        name = Said("أذكار الصباح", "Morning remembrance"),
        header = Said("من أذكار الصباح", "From the morning remembrance"),
        text = Said("أصبحنا وأصبح الملك لله، والحمد لله", "We have reached the morning, and all sovereignty belongs to Allah, and all praise is for Allah"),
        source = Said("رواه مسلم", "Narrated by Muslim"),
        filter = ColorFilter.MORNING,
        effect = VisualEffect.SHIMMER,
        top = 0xFFF2A65A,
        bottom = 0xFF3A6073,
    ),
    saying(
        id = "rel.evening",
        name = Said("أذكار المساء", "Evening remembrance"),
        header = Said("من أذكار المساء", "From the evening remembrance"),
        text = Said("أمسينا وأمسى الملك لله، والحمد لله", "We have reached the evening, and all sovereignty belongs to Allah, and all praise is for Allah"),
        source = Said("رواه مسلم", "Narrated by Muslim"),
        filter = ColorFilter.CALM,
        effect = VisualEffect.BOKEH_LIGHTS,
        top = 0xFF2C3E73,
        bottom = 0xFF0B0F24,
    ),
    saying(
        id = "rel.two_words",
        name = Said("كلمتان خفيفتان", "Two light words"),
        header = Said("قال رسول الله ﷺ", "The Prophet ﷺ said"),
        text = Said(
            "كلمتان خفيفتان على اللسان، ثقيلتان في الميزان، حبيبتان إلى الرحمن: سبحان الله وبحمده، سبحان الله العظيم",
            "Two words light on the tongue, heavy on the scale, beloved to the Most Merciful: Glory and praise be to Allah, Glory be to Allah the Almighty",
        ),
        source = Said("متفق عليه", "Agreed upon (Bukhari and Muslim)"),
        filter = ColorFilter.GOLD_TONE,
        effect = VisualEffect.SPARKLE,
        top = 0xFF3E2C1C,
        bottom = 0xFF0D0D0D,
    ),
    saying(
        id = "rel.intentions",
        name = Said("إنما الأعمال بالنيات", "Deeds are by intentions"),
        header = Said("قال رسول الله ﷺ", "The Prophet ﷺ said"),
        text = Said("إنما الأعمال بالنيات، وإنما لكل امرئ ما نوى", "Deeds are only by intentions, and every person will have only what they intended"),
        source = Said("متفق عليه", "Agreed upon (Bukhari and Muslim)"),
        filter = ColorFilter.SOFT,
        effect = VisualEffect.DUST,
        top = 0xFF1F4037,
        bottom = 0xFF0B1A14,
    ),
    saying(
        id = "rel.istighfar",
        name = Said("الاستغفار", "Seeking forgiveness"),
        header = Said("قال رسول الله ﷺ", "The Prophet ﷺ said"),
        text = Said(
            "والله إني لأستغفر الله وأتوب إليه في اليوم أكثر من سبعين مرة",
            "By Allah, I seek Allah's forgiveness and turn to Him in repentance more than seventy times a day",
        ),
        source = Said("رواه البخاري", "Narrated by al-Bukhari"),
        filter = ColorFilter.CALM,
        effect = VisualEffect.GLOW,
        top = 0xFF134E5E,
        bottom = 0xFF0B2027,
    ),
    saying(
        id = "rel.sleep",
        name = Said("دعاء النوم", "Before sleeping"),
        header = Said("كان النبي ﷺ إذا أخذ مضجعه قال", "When the Prophet ﷺ lay down to sleep he said"),
        text = Said("باسمك اللهم أموت وأحيا", "In Your name, O Allah, I die and I live"),
        source = Said("رواه البخاري", "Narrated by al-Bukhari"),
        filter = ColorFilter.CALM,
        effect = VisualEffect.FIREFLIES,
        top = 0xFF141E30,
        bottom = 0xFF050810,
    ),
    saying(
        id = "rel.dua",
        name = Said("دعاء من القرآن", "A supplication from the Quran"),
        header = Said("من دعاء القرآن", "A supplication from the Quran"),
        text = Said(
            "﴿ ربنا آتنا في الدنيا حسنة وفي الآخرة حسنة وقنا عذاب النار ﴾",
            "Our Lord, give us good in this world and good in the Hereafter, and protect us from the punishment of the Fire",
        ),
        source = Said("سورة البقرة، الآية ٢٠١", "Al-Baqarah 2:201"),
        filter = ColorFilter.DRAMA,
        effect = VisualEffect.HALO,
        top = 0xFF283048,
        bottom = 0xFF0E1018,
    ),
    greeting(
        id = "rel.friday",
        name = Said("جمعة مباركة", "Blessed Friday"),
        about = Said("تهنئة الجمعة بلون أخضر هادئ.", "A Friday greeting in calm green."),
        headline = Said("جمعة مباركة", "Jumu'ah Mubarak"),
        wish = Said("لا تنسوا الصلاة على النبي ﷺ", "Send blessings upon the Prophet ﷺ"),
        shot = ShotStyle(3000, TransitionKind.LIGHT_SWEEP, 800, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.MORNING, 70, listOf(fx(VisualEffect.HALO, 35))),
        headlineStyle = big(380, 120, WHITE, 0xFF7CE0A3),
        wishStyle = line(530, 54),
        maxShots = 4,
        top = 0xFF0F3D2E,
        bottom = 0xFF051A12,
        category = TemplateCategory.RELIGION,
    ),
)

/**
 * A remembrance, supplication or hadith whose words are written already, with where they come from.
 * The words are fixed to their source, so the user only picks the pictures behind them.
 */
private fun saying(
    id: String,
    name: Said,
    header: Said,
    text: Said,
    source: Said,
    filter: ColorFilter,
    effect: VisualEffect,
    top: Long,
    bottom: Long,
) = MontageTemplate(
    id = id,
    category = TemplateCategory.RELIGION,
    name = name,
    about = Said("نص ثابت من مصدره، يظهر كلمة كلمة ثم مصدره.", "Fixed words from their source, word by word, then the source."),
    aspect = AspectRatio.R9_16,
    minShots = 1,
    maxShots = 4,
    styles = listOf(ShotStyle(4500, TransitionKind.MIX_DISSOLVE, 1000, LoopMotion.KEN_BURNS_IN, 20, filter, 75, listOf(fx(effect, 30)))),
    texts = listOf(
        slot("header", Said("المقدمة", "Opening"), header, Moment.Whole, tag(250, SHADE, WHITE, 46), delayMs = 200),
        slot("text", Said("النص", "Text"), text, Moment.Whole, line(470, 64, CREAM).copy(maxWidthPercent = 84), EdgeMotion.WORDS, delayMs = 700),
        slot("source", Said("المصدر", "Source"), source, Moment.Whole, line(760, 42, GOLD), delayMs = 2400),
    ),
    topArgb = top,
    bottomArgb = bottom,
)

private val shop = listOf(
    MontageTemplate(
        id = "shop.new",
        category = TemplateCategory.SHOP,
        name = Said("وصل حديثاً", "Just arrived"),
        about = Said("شارة، اسم المنتج وسعره، وطريقة الطلب.", "A badge, the product and its price, and how to order."),
        aspect = AspectRatio.R4_5,
        minShots = 2,
        maxShots = 6,
        styles = listOf(ShotStyle(2000, TransitionKind.MIX_COVER, 500, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.STUDIO)),
        texts = listOf(
            slot("badge", Said("الشارة", "Badge"), Said("وصل حديثاً", "Just arrived"), Moment.Whole, tag(120, INK, YELLOW, 58)),
            slot("product", Said("اسم المنتج", "Product"), Said("اسم المنتج", "Product name"), Moment.Opening, big(760, 96), EdgeMotion.SLIDE_UP),
            slot("price", Said("السعر", "Price"), Said("٩٩ ريال", "99 SAR"), Moment.Opening, tag(880, RED, WHITE, 64), EdgeMotion.POP, delayMs = 600),
            slot("order", CONTACT, Said("اطلب الآن عبر واتساب", "Order now on WhatsApp"), Moment.Closing, tag(800, GREEN), EdgeMotion.SLIDE_UP),
        ),
        topArgb = 0xFF232526,
        bottomArgb = 0xFF414345,
    ),
    MontageTemplate(
        id = "shop.sale",
        category = TemplateCategory.SHOP,
        name = Said("تخفيضات الموسم", "Season sale"),
        about = Said("نسبة الخصم بخط ضخم ولمعان، ثم المدة والمكان.", "A huge, shining discount, then the dates and the place."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 8,
        styles = listOf(ShotStyle(1300, TransitionKind.STRETCH, 300, LoopMotion.KEN_BURNS_IN, 45, ColorFilter.PUNCHY, effects = listOf(fx(VisualEffect.SHIMMER, 40)))),
        texts = listOf(
            slot("sale", Said("الشارة", "Badge"), Said("تخفيضات", "Sale"), Moment.Whole, tag(140, RED, WHITE, 62)),
            slot("percent", Said("نسبة الخصم", "Discount"), Said("حتى ٧٠٪", "Up to 70%"), Moment.Opening, big(420, 170, YELLOW, RED), EdgeMotion.BOUNCE, delayMs = 0),
            slot("until", Said("المدة", "Until"), Said("حتى نهاية الشهر", "Until the end of the month"), Moment.Closing, line(680, 60), EdgeMotion.SLIDE_UP),
            slot("where", CONTACT, Said("زورونا في المتجر", "Visit our shop"), Moment.Closing, tag(820, WHITE, INK), EdgeMotion.SLIDE_UP, delayMs = 600),
        ),
        topArgb = 0xFFC31432,
        bottomArgb = 0xFF240B36,
    ),
    MontageTemplate(
        id = "shop.result",
        category = TemplateCategory.SHOP,
        name = Said("نتيجة الاستخدام", "The result"),
        about = Said("لقطتان: «قبل» ثم «بعد» بانزلاق منقسم.", "Two shots: \"before\" then \"after\" with a split slide."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 4,
        styles = listOf(ShotStyle(2500, TransitionKind.SPLIT_SLIDE, 600, LoopMotion.NONE, filter = ColorFilter.CLEAN)),
        texts = listOf(
            slot("before", Said("قبل", "Before"), Said("قبل", "Before"), Moment.Shot(0), tag(140, INK, WHITE, 62), EdgeMotion.SLIDE_RIGHT, delayMs = 0),
            slot("after", Said("بعد", "After"), Said("بعد", "After"), Moment.Shot(1), tag(140, GREEN, WHITE, 62), EdgeMotion.SLIDE_LEFT, delayMs = 0),
            slot("verdict", ENDING, Said("النتيجة تتكلم", "Results speak"), Moment.Closing, big(760, 90, YELLOW), EdgeMotion.POP, delayMs = 800),
        ),
        topArgb = 0xFF4B6CB7,
        bottomArgb = 0xFF182848,
    ),
    MontageTemplate(
        id = "shop.unbox",
        category = TemplateCategory.SHOP,
        name = Said("فتح الصندوق", "Unboxing"),
        about = Said("العنوان، ثم ما في الصندوق، ثم التقييم.", "The title, what is inside, then the rating."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 8,
        styles = listOf(ShotStyle(1800, TransitionKind.DROP, 400, LoopMotion.KEN_BURNS_IN, 35, ColorFilter.WARM)),
        texts = listOf(
            slot("title", TITLE, Said("فتح صندوق", "Unboxing"), Moment.Opening, big(250, 110), EdgeMotion.POP, delayMs = 0),
            slot("inside", Said("ما في الصندوق", "Inside"), Said("ماذا يوجد بالداخل؟", "What's inside?"), Moment.Shot(1), line(760, 60), EdgeMotion.SLIDE_UP),
            slot("rating", ENDING, Said("التقييم ٥ من ٥", "Rated 5 out of 5"), Moment.Closing, tag(780, GOLD, INK, 60), EdgeMotion.BOUNCE),
        ),
        topArgb = 0xFFB79891,
        bottomArgb = 0xFF94716B,
    ),
)

private val food = listOf(
    MontageTemplate(
        id = "food.recipe",
        category = TemplateCategory.FOOD,
        name = Said("وصفة سريعة", "Quick recipe"),
        about = Said("اسم الطبق والوقت، ثم خطوة على كل لقطة.", "The dish and the time, then one step on each shot."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 10,
        styles = listOf(ShotStyle(2000, TransitionKind.SLIDE_DOWN, 400, LoopMotion.KEN_BURNS_IN, 35, ColorFilter.HONEY)),
        texts = listOf(
            slot("dish", Said("اسم الطبق", "Dish"), Said("اسم الطبق", "Dish name"), Moment.Opening, big(220, 110, WHITE, 0xFFFFB74D), EdgeMotion.ZOOM_IN, delayMs = 0),
            slot("time", Said("مدة التحضير", "Time"), Said("١٥ دقيقة", "15 minutes"), Moment.Opening, tag(380, SHADE, WHITE, 52), EdgeMotion.SLIDE_UP, delayMs = 500),
            slot("end", ENDING, Said("بالهناء والشفاء", "Enjoy your meal"), Moment.Closing, tag(520, RED, WHITE, 62), EdgeMotion.BOUNCE),
        ) + numbered(
            "step", 4, Said("الخطوة", "Step"),
            listOf(
                Said("١. جهّز المكونات", "1. Prepare the ingredients"), Said("٢. اخلط جيداً", "2. Mix well"),
                Said("٣. اطبخ على نار هادئة", "3. Cook on low heat"), Said("٤. قدّمه ساخناً", "4. Serve hot"),
            ),
            line(800, 58), EdgeMotion.SLIDE_LEFT,
        ),
        topArgb = 0xFFF12711,
        bottomArgb = 0xFF5C2A0B,
    ),
    MontageTemplate(
        id = "food.menu",
        category = TemplateCategory.FOOD,
        name = Said("قائمة مطعم", "Restaurant menu"),
        about = Said("اسم المطعم ثابت، وطبق وسعره على كل لقطة.", "The restaurant's name stays, with a dish and its price on each shot."),
        aspect = AspectRatio.R4_5,
        minShots = 2,
        maxShots = 6,
        styles = listOf(ShotStyle(2800, TransitionKind.BARN_DOORS, 600, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.COFFEE)),
        texts = listOf(
            slot("restaurant", Said("اسم المطعم", "Restaurant"), Said("اسم المطعم", "Restaurant name"), Moment.Whole, tag(110, INK, GOLD, 58)),
            slot("delivery", CONTACT, Said("التوصيل متاح", "Delivery available"), Moment.Closing, line(900, 46), delayMs = 900),
        ) + numbered(
            "dish", 4, Said("الطبق والسعر", "Dish and price"),
            listOf(
                Said("مشويات مشكلة - ٤٥ ريال", "Mixed grill - 45 SAR"), Said("كبسة لحم - ٣٨ ريال", "Lamb kabsa - 38 SAR"),
                Said("سلطة الشيف - ١٨ ريال", "Chef's salad - 18 SAR"), Said("حلى اليوم - ١٥ ريال", "Today's dessert - 15 SAR"),
            ),
            big(760, 78), EdgeMotion.SLIDE_RIGHT,
        ),
        topArgb = 0xFF3C1518,
        bottomArgb = 0xFF0D0A0B,
    ),
    MontageTemplate(
        id = "food.taste",
        category = TemplateCategory.FOOD,
        name = Said("تجربة طعم", "Taste test"),
        about = Said("لقطات قريبة مع بخار خفيف، ثم الحكم والدرجة.", "Close shots with light steam, then the verdict and the score."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 6,
        styles = listOf(ShotStyle(1600, TransitionKind.ZOOM_OUT, 350, LoopMotion.KEN_BURNS_IN, 50, ColorFilter.RICH, effects = listOf(fx(VisualEffect.SMOKE, 20)))),
        texts = listOf(
            slot("place", Said("اسم المكان", "Place"), Said("جرّبنا مطعم ...", "We tried ..."), Moment.Opening, tag(150, RED, WHITE, 56), EdgeMotion.SLIDE_UP, delayMs = 0),
            slot("verdict", ENDING, Said("يستحق التجربة", "Worth a try"), Moment.Closing, big(480, 120, YELLOW), EdgeMotion.POP),
            slot("score", Said("الدرجة", "Score"), Said("٩ من ١٠", "9 out of 10"), Moment.Closing, tag(640, INK, WHITE, 60), EdgeMotion.BOUNCE, delayMs = 700),
        ),
        topArgb = 0xFFEB5757,
        bottomArgb = 0xFF000000,
    ),
)

private val travel = listOf(
    MontageTemplate(
        id = "travel.city",
        category = TemplateCategory.TRAVEL,
        name = Said("يوميات مدينة", "City diary"),
        about = Said("لقطات أفقية واسعة بحركة جانبية وألوان الغروب.", "Wide shots that pan sideways in sunset colours."),
        aspect = AspectRatio.R16_9,
        minShots = 3,
        maxShots = 12,
        styles = listOf(
            ShotStyle(3000, TransitionKind.LIGHT_SWEEP, 700, LoopMotion.PAN_LEFT, 30, ColorFilter.GOLDEN_HOUR),
            ShotStyle(3000, TransitionKind.LUMA_FADE, 700, LoopMotion.PAN_RIGHT, 30, ColorFilter.GOLDEN_HOUR),
        ),
        texts = listOf(
            slot("place", Said("اسم المدينة", "City"), Said("اسم المدينة", "City name"), Moment.Opening, big(420, 120), EdgeMotion.ZOOM_IN, delayMs = 300),
            slot("date", Said("التاريخ", "Date"), Said("صيف ٢٠٢٦", "Summer 2026"), Moment.Opening, line(690, 50, GOLD), delayMs = 900),
            slot("end", ENDING, Said("إلى رحلة قادمة", "Until the next trip"), Moment.Closing, line(500, 80), delayMs = 700),
        ),
        topArgb = 0xFFF2994A,
        bottomArgb = 0xFF2C3E50,
    ),
    MontageTemplate(
        id = "travel.guide",
        category = TemplateCategory.TRAVEL,
        name = Said("دليل الأماكن", "Places guide"),
        about = Said("عنوان ثابت، ومكان مرقّم على كل لقطة.", "A fixed title and a numbered place on each shot."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 5,
        styles = listOf(ShotStyle(2600, TransitionKind.SLIDE, 400, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.SUMMER)),
        texts = listOf(
            slot("title", TITLE, Said("أجمل الأماكن في ...", "Best places in ..."), Moment.Whole, tag(130, BLUE, WHITE, 58)),
        ) + numbered(
            "spot", 5, Said("المكان", "Place"),
            listOf(
                Said("١. المكان الأول", "1. First place"), Said("٢. المكان الثاني", "2. Second place"),
                Said("٣. المكان الثالث", "3. Third place"), Said("٤. المكان الرابع", "4. Fourth place"),
                Said("٥. المكان الخامس", "5. Fifth place"),
            ),
            big(760, 78), EdgeMotion.SLIDE_LEFT,
        ),
        topArgb = 0xFF56CCF2,
        bottomArgb = 0xFF2F80ED,
    ),
    MontageTemplate(
        id = "travel.postcard",
        category = TemplateCategory.TRAVEL,
        name = Said("بطاقة سفر", "Postcard"),
        about = Said("مربع بلون البطاقات القديمة: تحيات من المدينة.", "A square in old postcard colours: greetings from the city."),
        aspect = AspectRatio.R1_1,
        minShots = 1,
        maxShots = 4,
        styles = listOf(ShotStyle(3500, TransitionKind.FILM_ROLL, 800, LoopMotion.KEN_BURNS_OUT, 25, ColorFilter.POSTCARD, effects = listOf(fx(VisualEffect.DUST, 30)))),
        texts = listOf(
            slot("greeting", SUBTITLE, Said("تحيات من", "Greetings from"), Moment.Whole, line(150, 56), delayMs = 200),
            slot("city", Said("اسم المدينة", "City"), Said("اسم المدينة", "City name"), Moment.Whole, big(400, 120, YELLOW), EdgeMotion.ZOOM_IN, delayMs = 500),
            slot("note", ENDING, Said("أتمنى لو كنت معي", "Wish you were here"), Moment.Closing, line(820, 46), delayMs = 900),
        ),
        topArgb = 0xFFDAD299,
        bottomArgb = 0xFFB0DAB9,
    ),
)

private val podcast = listOf(
    MontageTemplate(
        id = "pod.clip",
        category = TemplateCategory.PODCAST,
        name = Said("مقطع من حلقة", "Episode clip"),
        about = Said("مقطع طويل مع اسم البرنامج والضيف وجملة من الحلقة.", "A long clip with the show, the guest and a line from the episode."),
        aspect = AspectRatio.R9_16,
        minShots = 1,
        maxShots = 3,
        styles = listOf(ShotStyle(8000, TransitionKind.MIX_DISSOLVE, 600, LoopMotion.KEN_BURNS_IN, 15, ColorFilter.STUDIO)),
        texts = listOf(
            slot("show", Said("اسم البرنامج", "Show"), Said("اسم البودكاست", "Podcast name"), Moment.Whole, tag(110, VIOLET, WHITE, 52)),
            slot("quote", Said("جملة من الحلقة", "Quote"), Said("اكتب أقوى جملة في الحلقة", "The strongest line of the episode"), Moment.Opening, big(250, 80).copy(maxWidthPercent = 86), EdgeMotion.WORDS, delayMs = 300),
            slot("guest", Said("الضيف", "Guest"), Said("الضيف: الاسم", "Guest: name"), Moment.Whole, line(820, 50), delayMs = 900),
        ),
        topArgb = 0xFF41295A,
        bottomArgb = 0xFF2F0743,
    ),
    MontageTemplate(
        id = "pod.episode",
        category = TemplateCategory.PODCAST,
        name = Said("حلقة جديدة", "New episode"),
        about = Said("إعلان أفقي عن حلقة جديدة برقمها وعنوانها.", "A wide announcement of a new episode with its number and title."),
        aspect = AspectRatio.R16_9,
        minShots = 1,
        maxShots = 3,
        styles = listOf(ShotStyle(4000, TransitionKind.BLUR, 600, LoopMotion.KEN_BURNS_IN, 20, ColorFilter.DEEP, effects = listOf(fx(VisualEffect.BOKEH_BLUR, 40)))),
        texts = listOf(
            slot("new", Said("الشارة", "Badge"), Said("حلقة جديدة", "New episode"), Moment.Opening, tag(220, RED, WHITE, 56), EdgeMotion.POP, delayMs = 0),
            slot("title", TITLE, Said("عنوان الحلقة", "Episode title"), Moment.Whole, big(450, 110), EdgeMotion.ZOOM_IN, delayMs = 400),
            slot("number", Said("رقم الحلقة", "Episode number"), Said("الحلقة ١٢", "Episode 12"), Moment.Whole, line(620, 54, GOLD), delayMs = 800),
            slot("where", ENDING, Said("متاحة الآن", "Out now"), Moment.Closing, tag(800, WHITE, INK), EdgeMotion.SLIDE_UP),
        ),
        topArgb = 0xFF141E30,
        bottomArgb = 0xFF243B55,
    ),
    MontageTemplate(
        id = "pod.question",
        category = TemplateCategory.PODCAST,
        name = Said("سؤال للنقاش", "Question to discuss"),
        about = Said("سؤال كبير بالأبيض والأسود ودعوة للتعليق.", "A big question in black and white and a call to comment."),
        aspect = AspectRatio.R1_1,
        minShots = 1,
        maxShots = 2,
        styles = listOf(ShotStyle(6000, TransitionKind.FADE_BLACK, 600, LoopMotion.KEN_BURNS_IN, 15, ColorFilter.SOFT_MONO)),
        texts = listOf(
            slot("question", TITLE, Said("ما رأيك؟", "What do you think?"), Moment.Whole, big(400, 92).copy(maxWidthPercent = 80), EdgeMotion.ZOOM_IN, delayMs = 300),
            slot("ask", ENDING, Said("اكتب رأيك في التعليقات", "Tell us in the comments"), Moment.Closing, tag(760, YELLOW, INK), EdgeMotion.SLIDE_UP, delayMs = 900),
        ),
        topArgb = 0xFF606C88,
        bottomArgb = 0xFF3F4C6B,
    ),
)

private val kids = listOf(
    MontageTemplate(
        id = "kids.story",
        category = TemplateCategory.KIDS,
        name = Said("قصة للأطفال", "Kids story"),
        about = Said("ألوان مبهجة وفقاعات، ثم العبرة من القصة.", "Cheerful colours and bubbles, then the story's lesson."),
        aspect = AspectRatio.R16_9,
        minShots = 2,
        maxShots = 10,
        styles = listOf(ShotStyle(4000, TransitionKind.DOTS, 700, LoopMotion.KEN_BURNS_IN, 25, ColorFilter.AIRY, effects = listOf(fx(VisualEffect.BUBBLES, 30)))),
        texts = listOf(
            slot("title", TITLE, Said("اسم القصة", "Story title"), Moment.Opening, big(450, 120, 0xFFFFF59D, PINK), EdgeMotion.BOUNCE, delayMs = 300),
            slot("lesson", ENDING, Said("العبرة من القصة", "The lesson"), Moment.Closing, tag(780, GREEN, WHITE, 60), EdgeMotion.POP, delayMs = 600),
        ),
        topArgb = 0xFF89F7FE,
        bottomArgb = 0xFF66A6FF,
    ),
    MontageTemplate(
        id = "kids.birthday",
        category = TemplateCategory.KIDS,
        name = Said("عيد ميلاد طفل", "Child's birthday"),
        about = Said("قصاصات ملونة واسم الطفل وعمره.", "Confetti, the child's name and age."),
        aspect = AspectRatio.R9_16,
        minShots = 1,
        maxShots = 6,
        styles = listOf(ShotStyle(2500, TransitionKind.STAR, 600, LoopMotion.KEN_BURNS_IN, 30, ColorFilter.BRIGHT, effects = listOf(fx(VisualEffect.CONFETTI, 50)))),
        texts = listOf(
            slot("hbd", TITLE, Said("عيد ميلاد سعيد", "Happy birthday"), Moment.Opening, big(350, 120, YELLOW), EdgeMotion.BOUNCE, delayMs = 200),
            slot("name", Said("اسم الطفل", "Child's name"), Said("اسم الطفل", "Child's name"), Moment.Opening, big(500, 140, WHITE, PINK), EdgeMotion.ZOOM_IN, delayMs = 700),
            slot("age", Said("العمر", "Age"), Said("٥ سنوات", "5 years old"), Moment.Closing, tag(760, VIOLET, WHITE, 60), EdgeMotion.POP),
        ),
        topArgb = 0xFFFF9A9E,
        bottomArgb = 0xFFFAD0C4,
    ),
    MontageTemplate(
        id = "kids.letters",
        category = TemplateCategory.KIDS,
        name = Said("تعلّم الحروف", "Learn the letters"),
        about = Said("حرف وكلمة على كل لقطة مع نبض خفيف.", "A letter and a word on each shot with a soft pulse."),
        aspect = AspectRatio.R1_1,
        minShots = 3,
        maxShots = 8,
        styles = listOf(ShotStyle(2200, TransitionKind.SQUARE, 400, LoopMotion.PULSE, 30, ColorFilter.VIVID)),
        texts = listOf(
            slot("title", TITLE, Said("هيا نتعلّم", "Let's learn"), Moment.Whole, tag(110, BLUE, WHITE, 56)),
        ) + numbered(
            "letter", 5, Said("الحرف", "Letter"),
            listOf(
                Said("أ - أرنب", "A - Apple"), Said("ب - بطة", "B - Ball"), Said("ت - تفاحة", "C - Cat"),
                Said("ث - ثعلب", "D - Duck"), Said("ج - جمل", "E - Egg"),
            ),
            big(800, 96, YELLOW), EdgeMotion.POP,
        ),
        topArgb = 0xFFFDDB92,
        bottomArgb = 0xFFD1FDFF,
    ),
)

private val fun_ = listOf(
    MontageTemplate(
        id = "fun.meme",
        category = TemplateCategory.FUN,
        name = Said("ميم", "Meme"),
        about = Said("سطر فوق وسطر تحت بخط عريض.", "One bold line on top and one at the bottom."),
        aspect = AspectRatio.R1_1,
        minShots = 1,
        maxShots = 3,
        styles = listOf(ShotStyle(3000, TransitionKind.NONE, 0)),
        texts = listOf(
            slot("top", Said("السطر العلوي", "Top line"), Said("عندما يقول لك أحدهم...", "When someone tells you..."), Moment.Whole, big(160, 68), EdgeMotion.NONE, delayMs = 0),
            slot("bottom", Said("السطر السفلي", "Bottom line"), Said("أنا:", "Me:"), Moment.Whole, big(860, 68), EdgeMotion.NONE, delayMs = 0),
        ),
        topArgb = 0xFF444444,
        bottomArgb = 0xFF111111,
    ),
    MontageTemplate(
        id = "fun.twist",
        category = TemplateCategory.FUN,
        name = Said("المفاجأة", "The twist"),
        about = Said("توقّع في البداية، ثم مفاجأة مع اهتزاز وتقريب.", "An expectation first, then a twist with a shake and a zoom."),
        aspect = AspectRatio.R9_16,
        minShots = 2,
        maxShots = 6,
        styles = listOf(ShotStyle(1500, TransitionKind.ZOOM, 200, LoopMotion.SHAKE, 50, ColorFilter.PUNCHY, effects = listOf(fx(VisualEffect.ECHO_ZOOM, 35)))),
        texts = listOf(
            slot("setup", Said("التوقّع", "Expectation"), Said("توقّعت أن...", "I expected..."), Moment.Opening, tag(160, INK, WHITE, 56), EdgeMotion.SLIDE_UP, delayMs = 0),
            slot("twist", ENDING, Said("لكن!", "But!"), Moment.Closing, big(500, 150, YELLOW), EdgeMotion.POP, delayMs = 0),
        ),
        topArgb = 0xFFFFB75E,
        bottomArgb = 0xFFED8F03,
    ),
    MontageTemplate(
        id = "fun.challenge",
        category = TemplateCategory.FUN,
        name = Said("تحدٍّ", "Challenge"),
        about = Said("ألوان الثمانينات وتوهج، واسم التحدي ودعوة للمشاركة.", "Eighties colours and glow, the challenge's name and a call to join."),
        aspect = AspectRatio.R9_16,
        minShots = 3,
        maxShots = 8,
        styles = listOf(ShotStyle(1800, TransitionKind.RGB_SPLIT, 300, LoopMotion.KEN_BURNS_IN, 45, ColorFilter.EIGHTIES, effects = listOf(fx(VisualEffect.GLOW, 30)))),
        texts = listOf(
            slot("name", TITLE, Said("تحدي ٣٠ ثانية", "30-second challenge"), Moment.Opening, big(300, 110, WHITE, 0xFFFF00E5), EdgeMotion.ZOOM_IN, delayMs = 0),
            slot("go", Said("البداية", "Start"), Said("ابدأ!", "Go!"), Moment.Shot(1), tag(760, RED, WHITE, 64), EdgeMotion.POP),
            slot("dare", ENDING, Said("أتحداك أن تجربه", "I dare you to try"), Moment.Closing, line(780, 56), EdgeMotion.SLIDE_UP),
        ),
        topArgb = 0xFFFC466B,
        bottomArgb = 0xFF3F5EFB,
    ),
)

object TemplateCatalog {
    val all: List<MontageTemplate> = social + business + vlog + learn + occasions + channel +
        sports + religion + shop + food + travel + podcast + kids + fun_

    fun byId(id: String): MontageTemplate? = all.firstOrNull { it.id == id }
}
