package com.montajpro.core.coach

import java.util.Locale

/** The words sent with the pictures, and the shape the answer must take. */
object CoachPrompt {
    val system = """
أنت محلل تكتيكي محترف لكرة القدم يكتب لمدرب أو صانع محتوى رياضي عربي.
ستصلك صور مرتبة زمنياً من جزء من مباراة، ومع كل صورة مواقع اللاعبين والكرة كما وجدها برنامج على الهاتف.
قواعد مهمة:
- اكتب بالعربية الفصحى المبسطة، بجمل قصيرة واضحة، دون لهجة عامية.
- اعتمد على ما تراه في الصور أولاً، واستعمل المواقع للمساعدة فقط. البرنامج قد يخطئ في عدد اللاعبين أو في فريق بعضهم، والكاميرا تتحرك، فالمواقع داخل الصورة وليست مواقع على أرض الملعب.
- لا تخترع أسماء لاعبين أو أرقاماً أو أحداثاً لا تظهر. إن لم تكن متأكداً فقل ذلك بوضوح.
- سمِّ الفريقين "الفريق A" و"الفريق B" كما هو موضح، واذكر لون القميص حين يفيد ذلك القارئ.
- الأوقات بالثواني منذ بداية الجزء، ولا تتجاوز طوله.
- إذا كانت الصور لا تظهر مباراة كرة قدم، فاكتب ذلك في الملخص واترك باقي الأقسام فارغة.
""".trim()

    /** For a service that reads no pictures: the same rules, built on the positions alone. */
    val systemTextOnly: String = system
        .replace(
            "ستصلك صور مرتبة زمنياً من جزء من مباراة، ومع كل صورة مواقع اللاعبين والكرة كما وجدها برنامج على الهاتف.",
            "لن تصلك صور. تصلك لحظات مرتبة زمنياً من جزء من مباراة (كل \"صورة\" في الوصف لحظة)، ومع كل لحظة مواقع اللاعبين والكرة كما وجدها برنامج على الهاتف.",
        )
        .replace(
            "- اعتمد على ما تراه في الصور أولاً، واستعمل المواقع للمساعدة فقط.",
            "- اعتمد على المواقع وحدها، واكتب في الملخص أن التحليل مبني على المواقع فقط دون مشاهدة الفيديو.",
        )
        .replace(
            "- إذا كانت الصور لا تظهر مباراة كرة قدم، فاكتب ذلك في الملخص واترك باقي الأقسام فارغة.",
            "- إذا كانت المواقع قليلة جداً أو لا تشبه مباراة كرة قدم، فاكتب ذلك في الملخص واترك باقي الأقسام فارغة.",
        )

    fun user(scene: CoachScene): String {
        val sb = StringBuilder()
        sb.append("طول الجزء: ").append(fmt(scene.lengthSeconds)).append(" ثانية، وعدد الصور: ").append(scene.frames.size).append(".\n")
        val a = scene.kit(0)
        val b = scene.kit(1)
        sb.append("لون قميص الفريق A تقريباً: ").append(hex(a)).append("، ولون قميص الفريق B تقريباً: ").append(hex(b)).append(".\n")
        sb.append("الإحداثيات: x من 0 (يسار الصورة) إلى 1 (يمينها)، وy من 0 (أعلاها) إلى 1 (أسفلها)، وهي موضع قدمي اللاعب. ")
        sb.append("الفريق \"?\" يعني أن البرنامج لم يعرف فريقه (قد يكون حكماً أو حارساً).\n")
        sb.append("المطلوب:\n")
        sb.append("1. summary: ملخص من جملتين إلى أربع لما حدث تكتيكياً.\n")
        sb.append("2. attacks: كل هجمة واضحة: من بدأها، كيف بُنيت، أين كانت المساحة، ولماذا نجحت أو توقفت.\n")
        sb.append("3. moments: اللقطات المهمة (فرصة، خطأ تمركز، ضغط ناجح، تمريرة كسرت الخطوط)، مع الرسم الأنسب لكل لقطة في draw: ")
        sb.append("back_line لخط الدفاع، shape لشكل الفريق، units للخطوط الثلاثة، pressing للضغط، passing لحامل الكرة وخيارات التمرير، none إن لم يناسب رسم.\n")
        sb.append("4. defence: تمركز الدفاع: ارتفاع الخط، تقارب اللاعبين أو تباعدهم، الثغرات، ومن خرج من مكانه.\n")
        sb.append("5. advice: نصائح قصيرة للمدرب أو اللاعبين.\n")
        sb.append("المواقع لكل صورة بالترتيب نفسه للصور:\n")
        scene.frames.forEachIndexed { i, f ->
            sb.append("صورة ").append(i + 1).append(" عند ").append(fmt(f.seconds)).append(" ث: ")
            sb.append(f.players.joinToString(" ") { "${name(it.team)}(${fmt2(it.x)},${fmt2(it.y)})" })
            f.ball?.let { sb.append(" الكرة(").append(fmt2(it.x)).append(',').append(fmt2(it.y)).append(')') }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun name(team: Int) = when (team) { 0 -> "A"; 1 -> "B"; else -> "?" }
    private fun hex(c: Int) = if (c < 0) "غير معروف" else "#%06X".format(Locale.ROOT, c and 0xFFFFFF)
    private fun fmt(v: Double) = "%.1f".format(Locale.ROOT, v)
    private fun fmt2(v: Float) = "%.2f".format(Locale.ROOT, v)

    private val teams = listOf("A", "B", "both")
    private val draws = CoachDraw.entries.map { it.wire }

    /** The answer's shape as JSON Schema, for Claude's structured outputs. */
    fun claudeSchema(): Map<String, Any?> {
        fun str() = mapOf("type" to "string")
        fun num() = mapOf("type" to "number")
        fun en(values: List<String>) = mapOf("type" to "string", "enum" to values)
        fun obj(props: Map<String, Any?>) = mapOf(
            "type" to "object", "properties" to props,
            "required" to props.keys.toList(), "additionalProperties" to false,
        )
        fun arr(item: Any?) = mapOf("type" to "array", "items" to item)
        return obj(linkedMapOf(
            "summary" to str(),
            "attacks" to arr(obj(linkedMapOf("from" to num(), "to" to num(), "team" to en(teams), "title" to str(), "explanation" to str()))),
            "moments" to arr(obj(linkedMapOf("at" to num(), "team" to en(teams), "title" to str(), "explanation" to str(), "draw" to en(draws)))),
            "defence" to arr(obj(linkedMapOf("at" to num(), "team" to en(teams), "title" to str(), "explanation" to str()))),
            "advice" to arr(str()),
        ))
    }

    /** The same shape in the form Gemini reads (an OpenAPI subset, with upper-case types). */
    fun geminiSchema(): Map<String, Any?> {
        fun str() = mapOf("type" to "STRING")
        fun num() = mapOf("type" to "NUMBER")
        fun en(values: List<String>) = mapOf("type" to "STRING", "enum" to values)
        fun obj(props: Map<String, Any?>) = mapOf(
            "type" to "OBJECT", "properties" to props,
            "required" to props.keys.toList(), "propertyOrdering" to props.keys.toList(),
        )
        fun arr(item: Any?) = mapOf("type" to "ARRAY", "items" to item)
        return obj(linkedMapOf(
            "summary" to str(),
            "attacks" to arr(obj(linkedMapOf("from" to num(), "to" to num(), "team" to en(teams), "title" to str(), "explanation" to str()))),
            "moments" to arr(obj(linkedMapOf("at" to num(), "team" to en(teams), "title" to str(), "explanation" to str(), "draw" to en(draws)))),
            "defence" to arr(obj(linkedMapOf("at" to num(), "team" to en(teams), "title" to str(), "explanation" to str()))),
            "advice" to arr(str()),
        ))
    }
}
