package com.montajpro.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Original line icons: 24 grid, 1.8 stroke, round caps. Navigation arrows mirror in RTL;
 * playback and timeline icons never do, because time runs left to right.
 */
object MpIcons {
    val Back by icon("M15 5l-7 7 7 7", mirror = true)
    val Close by icon("M6 6l12 12M18 6L6 18")
    val Plus by icon("M12 5v14M5 12h14")
    val Play by icon("M8 5.5v13l11-6.5z")
    val Pause by icon("M8 5v14M16 5v14")
    val Stop by icon("M7 7h10v10H7z")
    val ToStart by icon("M6 5v14M19 5.5v13L9 12z")
    val ToEnd by icon("M18 5v14M5 5.5v13L15 12z")
    val PrevFrame by icon("M14 7l-5 5 5 5M18 7v10")
    val NextFrame by icon("M10 7l5 5-5 5M6 7v10")
    val Undo by icon("M4 9h11a5 5 0 0 1 0 10h-4M8 5L4 9l4 4")
    val Redo by icon("M20 9H9a5 5 0 0 0 0 10h4M16 5l4 4-4 4")
    val Export by icon("M12 16V4M7 9l5-5 5 5M5 15v4a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-4")
    val Import by icon("M12 4v12M7 11l5 5 5-5M5 20h14")
    val Settings by icon("M4 7h10M18 7h2M4 17h4M12 17h8M16 5v4M10 15v4")
    val More by icon("M12 5.5h.01M12 12h.01M12 18.5h.01")
    val Split by icon("M12 3v18M8 8l-4 4 4 4M16 8l4 4-4 4")
    val Trash by icon("M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3")
    val Duplicate by icon("M9 9h10v11H9zM5 15V4h10")
    val Replace by icon("M4 8h13l-3-3M20 16H7l3 3")
    val Rotate by icon("M19 12a7 7 0 1 1-2.1-5M19 4v4h-4")
    val Mirror by icon("M12 3v18M9 7L4 17h5zM15 7l5 10h-5z")
    val Volume by icon("M4 9.5h4l5-4v13l-5-4H4zM16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11")
    val Mute by icon("M4 9.5h4l5-4v13l-5-4H4zM16 9.5l5 5M21 9.5l-5 5")
    val Lock by icon("M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3")
    val Unlock by icon("M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 6.9-.9")
    val Music by icon("M9 18V5l10-2v13M9 18a3 3 0 1 1-3-3 3 3 0 0 1 3 3zM19 16a3 3 0 1 1-3-3 3 3 0 0 1 3 3z")
    val Text by icon("M5 7V5h14v2M12 5v14M9 19h6")
    val Video by icon("M4 6h12v12H4zM16 10l4-2.5v9L16 14")
    val Image by icon("M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15.5 9h.01")
    val Folder by icon("M3 7a1 1 0 0 1 1-1h5l2 2h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z")
    val Search by icon("M11 18a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM20 20l-4-4")
    val Sort by icon("M7 4v16M4 17l3 3 3-3M13 6h7M13 11h5M13 16h3")
    val Check by icon("M5 12.5l4.5 4.5L19 7")
    val Magnet by icon("M5 4h4v8a3 3 0 0 0 6 0V4h4v8a7 7 0 0 1-14 0zM5 8h4M15 8h4")
    val Ripple by icon("M3 9c3-3 6 3 9 0s6 3 9 0M3 16c3-3 6 3 9 0s6 3 9 0")
    val ZoomIn by icon("M11 18a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM20 20l-4-4M11 8v6M8 11h6")
    val ZoomOut by icon("M11 18a7 7 0 1 1 0-14 7 7 0 0 1 0 14zM20 20l-4-4M8 11h6")
    val Mask by icon("M3 5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM8 12a4 4 0 1 0 8 0 4 4 0 1 0-8 0")
    val Fullscreen by icon("M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5")
    val ExitFullscreen by icon("M9 4v5H4M20 9h-5V4M15 20v-5h5M4 15h5v5")
    val Aspect by icon("M3 6h18v12H3zM7 12v-3h3M17 12v3h-3")
    val Share by icon("M16 6a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0M3 12a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0M16 18a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0M8 11l8-4M8 13l8 4")
    val Projects by icon("M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")
    val TrimStart by icon("M7 4v16M7 4h3M7 20h3M20 12h-9M14 9l-3 3 3 3")
    val TrimEnd by icon("M17 4v16M17 4h-3M17 20h-3M4 12h9M10 9l3 3-3 3")
    val Earlier by icon("M19 12H5M11 6l-6 6 6 6")
    val Keyframe by icon("M12 4l8 8-8 8-8-8z")
    val PrevKey by icon("M9 7l-5 5 5 5M16 8l4 4-4 4-4-4z", mirror = false)
    val NextKey by icon("M15 7l5 5-5 5M8 8l4 4-4 4-4-4z", mirror = false)
    val Later by icon("M5 12h14M13 6l6 6-6 6")
    val Warning by icon("M12 4l9 16H3zM12 10v4M12 17h.01")
    val Mic by icon("M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val Sfx by icon("M4 10v4M8 6v12M12 9v6M16 4v16M20 10v4")
    val Effects by icon("M11 3l1.8 5.2L18 10l-5.2 1.8L11 17l-1.8-5.2L4 10l5.2-1.8zM18 15v6M15 18h6")
    val Filters by icon("M7 8.5a5 5 0 1 0 10 0 5 5 0 1 0-10 0M3 15a5 5 0 1 0 10 0 5 5 0 1 0-10 0M11 15a5 5 0 1 0 10 0 5 5 0 1 0-10 0")
    val Adjust by icon("M7 12a5 5 0 1 0 10 0 5 5 0 1 0-10 0M12 7v10M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M19 5l-1.5 1.5M6.5 17.5L5 19")
    val Motion by icon("M10 6h10v12H10zM3 8h4M2 12h5M3 16h4")
    val Transition by icon("M3 5h11v11H3zM10 8h11v11H10z")
    val Minus by icon("M5 12h14")
    val Up by icon("M12 19V5M6 11l6-6 6 6")
    val Down by icon("M12 5v14M6 13l6 6 6-6")
    val ChevronDown by icon("M6 9l6 6 6-6")
    val SelectMany by icon("M3 3h9v9H3zM12 12h9v9h-9zM5.5 7.5l1.5 1.5 3-3M14.5 16.5l1.5 1.5 3-3")
    val SelectAll by icon("M4 4h16v16H4zM8 12l3 3 5-6")
    val AlignLeft by icon("M4 3v18M8 7h11v4H8zM8 13h6v4H8z")
    val AlignCentreX by icon("M12 3v18M6 7h12v4H6zM8.5 13h7v4h-7z")
    val AlignRight by icon("M20 3v18M5 7h11v4H5zM10 13h6v4h-6z")
    val AlignTop by icon("M3 4h18M7 8h4v11H7zM13 8h4v6h-4z")
    val AlignMiddle by icon("M3 12h18M7 6h4v12H7zM13 8.5h4v7h-4z")
    val AlignBottom by icon("M3 20h18M7 5h4v11H7zM13 10h4v6h-4z")
    val SpreadAcross by icon("M3 4v16M21 4v16M9.5 8h5v8h-5z")
    val SpreadDown by icon("M4 3h16M4 21h16M8 9.5h8v5H8z")
    val Heart by icon("M12 20c-5-3.2-8.5-6.4-8.5-10.2A4.4 4.4 0 0 1 12 7.6a4.4 4.4 0 0 1 8.500 2.2c0 3.800-3.500 7-8.500 10.200z")
    val HeartFull by icon("M12 20c-5-3.2-8.5-6.4-8.5-10.2A4.4 4.4 0 0 1 12 7.6a4.4 4.4 0 0 1 8.500 2.2c0 3.800-3.500 7-8.500 10.200z", filled = true)
    val Ball by icon("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM12 8.5l3.3 2.4-1.3 3.9h-4l-1.3-3.9zM12 8.5V3.5M15.3 10.9l5-1.6M14 14.8l3 4.2M10 14.8l-3 4.2M8.7 10.9l-5-1.6")
    val Compare by icon("M4 5h6v14H4zM14 5h6v14h-6z")
    val Bookmark by icon("M6 4h12v16l-6-4-6 4z")
    val Eye by icon("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM9.5 12a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0")
    val EyeOff by icon("M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM4 20L20 4")
    val Tactics by icon("M3 17a3 3 0 1 0 6 0 3 3 0 1 0-6 0M15 4l5 5M20 4l-5 5M8 14.5C9 9 13 8 16 12M16 12l-.5-3.200M16 12l-3.200.300")
    val Layers by icon("M12 4l9 5-9 5-9-5zM3 14l9 5 9-5")

    val FlipDown by icon("M3 12h18M7 9h10l-5-5zM7 15h10l-5 5z")
    val Reverse by icon("M7 7h13M7 7l3-3M7 7l3 3M17 17H4M17 17l-3-3M17 17l-3 3")
    val CentreAcross by icon("M12 3v18M6 8h12v8H6z")
    val CentreDown by icon("M3 12h18M8 6h8v12H8z")
    val CopyStyle by icon("M14 4l6 6-8 8H6v-6zM4 21h7")
    val PasteStyle by icon("M9 3h6v3H9zM7 4.5H5v16h14v-16h-2M9 13l2 2 4-4")
    val Guides by icon("M4 4h16v16H4zM9.3 4v16M14.7 4v16M4 9.3h16M4 14.7h16")
    val Team by icon("M5.5 8a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0M13.5 8a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0M3.5 19a4.5 4.5 0 0 1 9 0M11.5 19a4.5 4.5 0 0 1 9 0")
    val KeyRemove by icon("M12 4l8 8-8 8-8-8zM8.5 12h7")
    val KeysClear by icon("M12 4l8 8-8 8-8-8zM4 4l16 16")
    val Sparkle by icon("M11 3l2 5.5 5.5 2-5.5 2L11 18l-2-5.5L3.5 10.5 9 8.5zM18.5 15v5M16 17.5h5")
    val Templates by icon("M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 16.5h7M16.5 13v7")
    val Pen by icon("M4 20l4-1L19 8l-3-3L5 16zM14 7l3 3")
    val NextItem by icon("M5 5h6v6H5zM13 13h6v6h-6zM8 11v3a2 2 0 0 0 2 2h3M11 14l2 2-2 2")
    val PrevItem by icon("M5 5h6v6H5zM13 13h6v6h-6zM16 13v-3a2 2 0 0 0-2-2h-3M13 6l-2 2 2 2")
    val Locate by icon("M12 8a4 4 0 1 0 0 8 4 4 0 1 0 0-8zM12 2v4M12 18v4M2 12h4M18 12h4")
    /** A dotted run that ends at a player. */
    val Trail by icon("M4 19h.01M7 16h.01M10 14h.01M13 13h.01M16 11h.01M19 7a2 2 0 1 0 0 .01")
    /** A short streak behind a moving player, like a comet. */
    val Tail by icon("M3 17l9-5M5 21l8-7M8 13l6-2M17 10a3 3 0 1 0 0 .01")
    /** An arrow that leaves a dot where the run began. */
    val RunArrow by icon("M5 18a1.5 1.5 0 1 0 0 .01M7 16l10-9M12 7h5v5")
    val PassArrow by icon("M5 8a2 2 0 1 0 0 .01M4 16h12M13 13l3 3-3 3")
    val SaveTactic by icon("M6 4h12v16l-6-4-6 4zM12 7v6M9 10h6")
    val Shield by icon("M12 3l7 3v6c0 4.5-3 7.5-7 9-4-1.5-7-4.5-7-9V6z")
    val Attack by icon("M4 12h11M11 7l5 5-5 5M19 5v14")
    val Explain by icon("M4 5h16v11H4zM9 20l3-4 3 4M8 9h8M8 12h5")
    /** Three players joined by one line. */
    val LinkLine by icon("M5 15a2 2 0 1 0 0 .01M12 10a2 2 0 1 0 0 .01M19 15a2 2 0 1 0 0 .01M6.8 13.8l3.4-2.6M13.8 11.2l3.4 2.6")
    /** The area held between players. */
    val LinkZone by icon("M12 4l8 6-3 9H7l-3-9z")
    /** A pass from one player to another. */
    val LinkArrow by icon("M5 17a2 2 0 1 0 0 .01M19 7a2 2 0 1 0 0 .01M7 15l8.5-6.5M12 8h4v4")
    /** The distance between two players. */
    val LinkMeasure by icon("M4 12h16M4 8v8M20 8v8M8 12l-2-2M8 12l-2 2M16 12l2-2M16 12l2 2")
    /** A still picture with an offside line and a small flag. */
    val OffsideFreeze by icon("M4 5h16v14H4zM11 5v3M11 10v3M11 15v4M14 8v5M14 8h4l-1 1.5 1 1.5h-4")
    val Bigger by icon("M4 9V4h5M20 15v5h-5M4 4l6 6M20 20l-6-6")
    /** How fast a clip plays. */
    val Speed by icon("M4 17a8 8 0 1 1 16 0M12 17l4-6M7 13.5l-1-.6M17 13.5l1-.6M12 9V8")
    val Smaller by icon("M10 5v5H5M14 19v-5h5M10 10L4 4M14 14l6 6")

    /** Back to how it was: a circle that turns back on itself. */
    val Reset by icon("M4.5 12a7.5 7.5 0 1 0 2.2-5.3M4.5 4.5v3.8h3.8")
    val Key by icon("M8 15a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM11.5 11H21M18 11v3M15 11v2")
    val KeyOff by icon("M8 15a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM11.5 11H21M18 11v3M4 4l16 16")
    val Download by icon("M12 4v11M7 10l5 5 5-5M5 20h14")
    val Copy by icon("M9 9h10v11H9zM5 15V4h10")
    val OpenLink by icon("M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")
    val Info by icon("M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 11v6M12 7.5h.01")
    val Book by icon("M4 5a2 2 0 0 1 2-2h5v17H6a2 2 0 0 0-2 2zM20 5a2 2 0 0 0-2-2h-5v17h5a2 2 0 0 1 2 2zM4 5v17M20 5v17")
    val Dropper by icon("M14.5 4.5l5 5M17 7l-9.5 9.5L5 19l2.5-2.5M12 6.5l5.5 5.5M5 19h.01")
    val ApplyAll by icon("M4 8h11v11H4zM8 4h12v12M7 13.5l2 2 4-4")
    val Restore by icon("M4 12a8 8 0 1 0 2.4-5.7M4 4v4h4M12 8v4l3 2")
    val YouTube by icon("M3 8a3 3 0 0 1 3-3h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3zM10 9v6l5-3z")
    val Clean by icon("M14 3l7 7M17.5 6.5L10 14M10 14l-6 6 1-5 5-1zM4 15l5 5")
    val PersonAdd by icon("M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM3 20a6 6 0 0 1 12 0M18 8v6M15 11h6")
    val Person by icon("M12 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM5 20a7 7 0 0 1 14 0")
    val Scope by icon("M4 20h16M6 20v-4M9 20v-9M12 20v-6M15 20v-11M18 20v-3")
    val Goal by icon("M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM8 12.5l3 3 5-6")
    val Miss by icon("M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM9 9l6 6M15 9l-6 6")
    val Gallery by icon("M7 3h14v14H7zM3 7v14h14M7 13l4-4 3 3 2-2 5 5")
    val Retry by icon("M20 12a8 8 0 1 1-2.4-5.7M20 4v4h-4")
    val MoreResults by icon("M6 9l6 6 6-6M6 4l6 6 6-6")
    val Lines by icon("M4 6h16M4 10h16M4 14h10M4 18h7")
    val Permission by icon("M12 3l8 3v6c0 4.5-3.4 8-8 9-4.6-1-8-4.5-8-9V6zM8.5 12l2.5 2.5 4.5-5")
    val Curve by icon("M4 20C8 20 9 4 20 4M4 4v16h16")
    val Edit by icon("M4 20l4-1L19 8l-3-3L5 16zM14 7l3 3")
    val Clock by icon("M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 7v5l3.5 2")
    val Tag by icon("M3 12V4h8l10 10-8 8zM7.5 8.5h.01")
    val Unlink by icon("M9 15l-2 2a3 3 0 0 1-4-4l3-3a3 3 0 0 1 4 0M15 9l2-2a3 3 0 0 1 4 4l-3 3a3 3 0 0 1-4 0M4 4l16 16")
    val SafeArea by icon("M3 4h18v16H3zM6 7h12v10H6z")
    val History by icon("M4 12a8 8 0 1 0 2.4-5.7M4 4v4h4M12 8v4M9 16h6")
    val Wave by icon("M3 12h2M7 8v8M11 5v14M15 9v6M19 11v2")
    val Folder2 by icon("M3 6h7l2 2h9v11H3zM12 12v5M9.5 14.5h5")
    val Star by icon("M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8L3.5 9.7l5.9-.9z")
    val StarFull by icon("M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8L3.5 9.7l5.9-.9z", filled = true)
    /** A snowflake: the picture stops for a moment. */
    val Freeze by icon("M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9M10 4.5l2 2 2-2M10 19.5l2-2 2 2")
    /** Out and back again along one curve. */
    val Boomerang by icon("M5 15a7 7 0 0 1 14 0M19 15l-2.5-2.5M19 15l2.5-2.5M5 15l-2.5 2.5M5 15l2.5 2.5")
    /** A wand with a spark: the colours are set for you. */
    val AutoColor by icon("M4 20l10-10M14 10l2 2M15 3v3M13.5 4.5h3M20 8v2M19 9h2M18 14v2M17 15h2")
    /** Two circles joined by an arrow: one clip takes the colours of another. */
    val MatchColor by icon("M7 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0-8 0M17 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0-8 0M9 5h6M13 3l2 2-2 2")
    /** A strip of film cut into shots. */
    val Scenes by icon("M3 5h18v14H3zM9 5v14M15 5v14M5 3l2 4M17 17l2 4")
    val Pip by icon("M19 7h-8v6h8V7zm2-4H3c-1.1 0-2 .9-2 2v14c0 1.1.9 1.98 2 1.98h18c1.1 0 2-.88 2-1.98V5c0-1.1-.9-2-2-2zm0 16.01H3V4.98h18v14.03z")
    val SplitScreen by icon("M18 4v5H6V4h12m0-2H6c-1.1 0-2 .9-2 2v5c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 13v5H6v-5h12m0-2H6c-1.1 0-2 .9-2 2v5c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2v-5c0-1.1-.9-2-2-2z")
    /** A camera body with a lens: the automatic camera. */
    val Camera by icon("M4 7h4l2-2h4l2 2h4v12H4zM12 13m-3.5 0a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0")
    /** A frame held level between two steadying marks. */
    val Steady by icon("M6 7h12v10H6zM2 12h2M20 12h2M3 9l1 3-1 3M21 9l-1 3 1 3")
    /** A wide frame turned into a tall one. */
    val Vertical by icon("M8 3h8v18H8zM2 9h4v6H2M22 9h-4v6h4")
    /** A star over a short strip: the best moments kept. */
    val Highlights by icon("M3 15h18v5H3zM12 3l1.8 3.7 4 .6-2.9 2.8.7 4-3.6-1.9-3.6 1.9.7-4-2.9-2.8 4-.6z")
    val Grid by icon("M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")
    val Brand by icon("M12 3l7 3v5c0 4.5-3 8-7 10-4-2-7-5.5-7-10V6zM9 12l2 2 4-4")
    val Cover by icon("M5 3h14v18H5zM8 15h8M9.5 18h5M8 11l2.5-3 2 2 1.5-1.5 2 2.5")
    val Backup by icon("M7 18a4.5 4.5 0 0 1-.5-9A6 6 0 0 1 18 8.5a4 4 0 0 1-.5 9.5M12 12v8M9 15l3-3 3 3")
    val Ai by icon("M7 8h10a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM12 4v4M9.5 13h.01M14.5 13h.01M9.5 16h5M3 12v3M21 12v3")
    val Translate by icon("M4 5h9M8.5 3v2M6 5c.5 3 2.5 5.5 5 7M11 5c-.8 3.5-3.2 6.5-6.5 8M13 21l4-10 4 10M14.5 17.5h5")
    val Karaoke by icon("M3 9h4M9 9h5M16 9h5M3 15h6M11 15h10M9 7.5v3M14 13.5v3")
    val Script by icon("M7 3h8l4 4v14H7zM15 3v4h4M10 11h6M10 14h6M10 17h4")
    val Speak by icon("M4 10v4h3l4 4V6L7 10zM15 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11")
    val Dub by icon("M3 9v4h2.5l3.5 3V6L5.5 9zM13 5h8M17 3v2M14.5 5c.4 2.2 1.8 4 3.8 5M19.5 5c-.6 2.6-2.4 4.6-5 6M13 15h8M13 18.5h5")
    val Chapters by icon("M4 6h2M9 6h11M4 12h2M9 12h11M4 18h2M9 18h11")
    val Shorts by icon("M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM10.5 9.5v5l4-2.5z")
    val Paint by icon("M4 20c3 0 4.5-1.5 4.5-3.5a2.5 2.5 0 0 0-5 0c0 1-1 2-1 2M8 14l9.5-9.5a2.1 2.1 0 0 1 3 3L11 17M15 7l2 2")

    private fun icon(path: String, mirror: Boolean = false, filled: Boolean = false): Lazy<ImageVector> = lazy {
        ImageVector.Builder(
            name = "mp",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = mirror,
        ).addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}
