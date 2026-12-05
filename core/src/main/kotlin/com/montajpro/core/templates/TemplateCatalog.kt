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
            slot("subtitle", SUBTITLE, Said("فيلم قصير", "A short film"), Moment.Opening, line(660, 45, GOLD), delayMs = 900),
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
) = MontageTemplate(
    id = id,
    category = TemplateCategory.OCCASION,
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
        headlineStyle = big(360, 124, GOLD).copy(glowArgb = 0xFFF4A93B),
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
            slot("next", ENDING, Said("انتظرونا في الحلقة القادمة", "See you next episode"), Moment.Closing, line(810, 52), delayMs = 1500),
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

object TemplateCatalog {
    val all: List<MontageTemplate> = social + business + vlog + learn + occasions + channel

    fun byId(id: String): MontageTemplate? = all.firstOrNull { it.id == id }
}
