package com.montajpro.core.codec

import com.montajpro.core.graphics.Backdrop
import com.montajpro.core.graphics.ColorRole
import com.montajpro.core.graphics.EnterMotion
import com.montajpro.core.graphics.ExitMotion
import com.montajpro.core.graphics.FromSide
import com.montajpro.core.graphics.GraphicLanguage
import com.montajpro.core.graphics.GraphicRanges
import com.montajpro.core.graphics.GraphicSpec
import com.montajpro.core.graphics.HoldMotion
import com.montajpro.core.graphics.MatchEvent
import com.montajpro.core.graphics.MatchIdentity
import com.montajpro.core.graphics.PartTweak
import com.montajpro.core.graphics.PictureSlot
import com.montajpro.core.graphics.PlayerAward
import com.montajpro.core.graphics.PlayerInfo
import com.montajpro.core.graphics.SavedDesign
import com.montajpro.core.graphics.ScoreStatus
import com.montajpro.core.graphics.StatKind
import com.montajpro.core.graphics.StatPeriod
import com.montajpro.core.graphics.StudioLibrary
import com.montajpro.core.graphics.TeamIdentity
import com.montajpro.core.graphics.TeamSide
import com.montajpro.core.graphics.TextField

/**
 * Match graphics and match data inside project documents and the studio's own file. A value this
 * version does not know takes its default, so that an unfamiliar document still opens.
 */
object GraphicCodec {

    fun spec(s: GraphicSpec): Map<String, Any?> = buildMap {
        val plain = GraphicSpec(s.template)
        put("template", s.template)
        put("team", s.team.name)
        put("player", s.player)
        put("secondPlayer", s.secondPlayer)
        put("event", s.event.name)
        put("status", s.status.name)
        put("stat", s.stat.name)
        put("period", s.period.name)
        put("award", s.award.name)
        if (s.texts.isNotEmpty()) put("texts", s.texts.mapKeys { it.key.name })
        if (s.colors.isNotEmpty()) put("colors", s.colors.mapKeys { it.key.name })
        if (s.pictures.isNotEmpty()) put("pictures", s.pictures.mapKeys { it.key.name })
        if (s.parts.isNotEmpty()) {
            put(
                "parts",
                s.parts.mapValues { (_, p) ->
                    mapOf("hidden" to p.hidden, "dx" to p.dx, "dy" to p.dy, "scale" to p.scalePercent)
                },
            )
        }
        s.font?.let { put("font", it) }
        if (s.textScalePercent != plain.textScalePercent) put("textScale", s.textScalePercent)
        if (s.logoScalePercent != plain.logoScalePercent) put("logoScale", s.logoScalePercent)
        if (s.offsetX != 0) put("offsetX", s.offsetX)
        if (s.offsetY != 0) put("offsetY", s.offsetY)
        if (s.scalePercent != plain.scalePercent) put("scale", s.scalePercent)
        if (s.opacityPercent != plain.opacityPercent) put("opacity", s.opacityPercent)
        if (s.panelOpacityPercent != plain.panelOpacityPercent) put("panelOpacity", s.panelOpacityPercent)
        if (s.shadowPercent != plain.shadowPercent) put("shadow", s.shadowPercent)
        if (s.glowPercent != plain.glowPercent) put("glow", s.glowPercent)
        if (s.borderPercent != plain.borderPercent) put("border", s.borderPercent)
        s.enter?.let { put("enter", it.name) }
        s.hold?.let { put("hold", it.name) }
        s.exit?.let { put("exit", it.name) }
        s.from?.let { put("from", it.name) }
        if (s.speedPercent != plain.speedPercent) put("speed", s.speedPercent)
        s.backdrop?.let { put("backdrop", it.name) }
        if (!s.countUp) put("countUp", false)
    }

    /** Null when the entry does not even name a design. */
    fun readSpec(value: Any?): GraphicSpec? {
        val map = value.asMap() ?: return null
        val template = map["template"] as? String ?: return null
        val d = GraphicSpec(template)
        return GraphicSpec(
            template = template,
            team = enumOr(map["team"], d.team),
            player = map.int("player", d.player).coerceIn(GraphicRanges.player),
            secondPlayer = map.int("secondPlayer", d.secondPlayer).coerceIn(GraphicRanges.player),
            event = enumOr<MatchEvent>(map["event"], d.event),
            status = enumOr<ScoreStatus>(map["status"], d.status),
            stat = enumOr<StatKind>(map["stat"], d.stat),
            period = enumOr<StatPeriod>(map["period"], d.period),
            award = enumOr<PlayerAward>(map["award"], d.award),
            texts = enumKeys<TextField, String>(map["texts"]) { (it as? String)?.take(GraphicRanges.MAX_TEXT) },
            colors = enumKeys<ColorRole, Long>(map["colors"]) { it as? Long },
            pictures = enumKeys<PictureSlot, String>(map["pictures"]) { it as? String },
            parts = map["parts"].asMap().orEmpty().mapNotNull { (name, item) ->
                val part = item.asMap() ?: return@mapNotNull null
                name to PartTweak(
                    hidden = part["hidden"] == true,
                    dx = part.int("dx", 0).coerceIn(GraphicRanges.offset),
                    dy = part.int("dy", 0).coerceIn(GraphicRanges.offset),
                    scalePercent = part.int("scale", 100).coerceIn(GraphicRanges.partScale),
                )
            }.toMap(),
            font = map["font"] as? String,
            textScalePercent = map.int("textScale", d.textScalePercent).coerceIn(GraphicRanges.textScale),
            logoScalePercent = map.int("logoScale", d.logoScalePercent).coerceIn(GraphicRanges.logoScale),
            offsetX = map.int("offsetX", 0).coerceIn(GraphicRanges.offset),
            offsetY = map.int("offsetY", 0).coerceIn(GraphicRanges.offset),
            scalePercent = map.int("scale", d.scalePercent).coerceIn(GraphicRanges.scale),
            opacityPercent = map.int("opacity", d.opacityPercent).coerceIn(GraphicRanges.percent),
            panelOpacityPercent = map.int("panelOpacity", d.panelOpacityPercent).coerceIn(GraphicRanges.percent),
            shadowPercent = map.int("shadow", d.shadowPercent).coerceIn(GraphicRanges.percent),
            glowPercent = map.int("glow", d.glowPercent).coerceIn(GraphicRanges.percent),
            borderPercent = map.int("border", d.borderPercent).coerceIn(GraphicRanges.percent),
            enter = enumOrNull<EnterMotion>(map["enter"]),
            hold = enumOrNull<HoldMotion>(map["hold"]),
            exit = enumOrNull<ExitMotion>(map["exit"]),
            from = enumOrNull<FromSide>(map["from"]),
            speedPercent = map.int("speed", d.speedPercent).coerceIn(GraphicRanges.speed),
            backdrop = enumOrNull<Backdrop>(map["backdrop"]),
            countUp = map["countUp"] as? Boolean ?: true,
        )
    }

    fun match(m: MatchIdentity): Map<String, Any?> = mapOf(
        "home" to team(m.home),
        "away" to team(m.away),
        "competition" to m.competition,
        "details" to m.details,
        "language" to m.language.name,
        "font" to m.font,
        "firstLegHome" to m.firstLegHome,
        "firstLegAway" to m.firstLegAway,
        "penaltiesHome" to m.penaltiesHome,
        "penaltiesAway" to m.penaltiesAway,
        "stats" to stats(m.stats),
        "firstHalfStats" to stats(m.firstHalfStats),
    )

    fun readMatch(value: Any?): MatchIdentity {
        val map = value.asMap() ?: return MatchIdentity()
        val d = MatchIdentity()
        return MatchIdentity(
            home = readTeam(map["home"], d.home),
            away = readTeam(map["away"], d.away),
            competition = map.text("competition"),
            details = map.text("details"),
            language = enumOr<GraphicLanguage>(map["language"], d.language),
            font = map["font"] as? String ?: d.font,
            firstLegHome = map.int("firstLegHome", 0).coerceIn(GraphicRanges.score),
            firstLegAway = map.int("firstLegAway", 0).coerceIn(GraphicRanges.score),
            penaltiesHome = kicks(map["penaltiesHome"]),
            penaltiesAway = kicks(map["penaltiesAway"]),
            stats = readStats(map["stats"]),
            firstHalfStats = readStats(map["firstHalfStats"]),
        )
    }

    fun encodeLibrary(library: StudioLibrary): String = Json.write(
        mapOf(
            "favorites" to library.favorites,
            "saved" to library.saved.map {
                mapOf("id" to it.id, "name" to it.name, "durationUs" to it.durationUs, "spec" to spec(it.spec))
            },
        ),
    )

    /** A file that cannot be read gives an empty library rather than an error. */
    fun decodeLibrary(json: String): StudioLibrary = try {
        val root = Json.parse(json).asMap().orEmpty()
        StudioLibrary(
            favorites = (root["favorites"] as? List<*>).orEmpty().filterIsInstance<String>().distinct(),
            saved = (root["saved"] as? List<*>).orEmpty().mapNotNull { item ->
                val map = item.asMap() ?: return@mapNotNull null
                val spec = readSpec(map["spec"]) ?: return@mapNotNull null
                SavedDesign(
                    id = map["id"] as? String ?: return@mapNotNull null,
                    name = map.text("name"),
                    spec = spec,
                    durationUs = (map["durationUs"] as? Long ?: GraphicRanges.MIN_DURATION_US)
                        .coerceIn(GraphicRanges.MIN_DURATION_US, GraphicRanges.MAX_DURATION_US),
                )
            }.distinctBy { it.id },
        )
    } catch (e: JsonFormatException) {
        StudioLibrary()
    }

    private fun team(t: TeamIdentity) = mapOf(
        "name" to t.name,
        "short" to t.shortName,
        "logo" to t.logo,
        "primary" to t.primary,
        "secondary" to t.secondary,
        "score" to t.score,
        "formation" to t.formation,
        "players" to t.players.map {
            mapOf(
                "name" to it.name, "number" to it.number, "position" to it.position, "photo" to it.photo,
                "substitute" to it.substitute,
            )
        },
    )

    private fun readTeam(value: Any?, fallback: TeamIdentity): TeamIdentity {
        val map = value.asMap() ?: return fallback
        return TeamIdentity(
            name = map.text("name"),
            shortName = map.text("short"),
            logo = map["logo"] as? String ?: "",
            primary = map["primary"] as? Long ?: fallback.primary,
            secondary = map["secondary"] as? Long ?: fallback.secondary,
            score = map.int("score", 0).coerceIn(GraphicRanges.score),
            formation = map["formation"] as? String ?: fallback.formation,
            players = (map["players"] as? List<*>).orEmpty().mapNotNull { item ->
                val player = item.asMap() ?: return@mapNotNull null
                PlayerInfo(
                    name = player.text("name"),
                    number = player.int("number", 0).coerceIn(GraphicRanges.shirt),
                    position = player.text("position"),
                    photo = player["photo"] as? String ?: "",
                    substitute = player["substitute"] == true,
                )
            }.take(GraphicRanges.MAX_PLAYERS),
        )
    }

    private fun stats(values: Map<StatKind, Pair<Int, Int>>) =
        values.entries.associate { (kind, pair) -> kind.name to listOf(pair.first, pair.second) }

    private fun readStats(value: Any?): Map<StatKind, Pair<Int, Int>> =
        enumKeys<StatKind, Pair<Int, Int>>(value) { item ->
            val list = item as? List<*> ?: return@enumKeys null
            val home = (list.getOrNull(0) as? Long)?.toInt() ?: return@enumKeys null
            val away = (list.getOrNull(1) as? Long)?.toInt() ?: return@enumKeys null
            home.coerceIn(0, 9999) to away.coerceIn(0, 9999)
        }

    private fun kicks(value: Any?): String =
        (value as? String).orEmpty().filter { it == 'o' || it == 'x' }.take(GraphicRanges.MAX_KICKS)

    private inline fun <reified K : Enum<K>, V : Any> enumKeys(value: Any?, read: (Any?) -> V?): Map<K, V> {
        val map = value.asMap() ?: return emptyMap()
        val result = LinkedHashMap<K, V>()
        for (key in enumValues<K>()) {
            if (!map.containsKey(key.name)) continue
            read(map[key.name])?.let { result[key] = it }
        }
        return result
    }

    private inline fun <reified T : Enum<T>> enumOrNull(value: Any?): T? = enumValues<T>().firstOrNull { it.name == value }

    private inline fun <reified T : Enum<T>> enumOr(value: Any?, fallback: T): T = enumOrNull<T>(value) ?: fallback

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asMap(): Map<String, Any?>? = this as? Map<String, Any?>

    private fun Map<String, Any?>.int(key: String, fallback: Int): Int = (this[key] as? Long)?.toInt() ?: fallback

    private fun Map<String, Any?>.text(key: String): String = (this[key] as? String).orEmpty().take(GraphicRanges.MAX_TEXT)
}
