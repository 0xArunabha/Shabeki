package com.shabeki.player.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Shabeki's own line icons, drawn for the listening bar like engraving on a faceplate: one
 * 1.6 line with round ends on a 24 grid. Solid glyphs (the transport, a filled heart, fader
 * caps) carry the same rounded edge, so both kinds sit together.
 *
 * Names follow the Material icons they replaced, so call sites read the same. Icon tints the
 * black ink to any colour.
 */
object ShabekiIcons {
    val Add: ImageVector by lazy {
        icon("Add") {
            line("M12 5v14M5 12h14")
        }
    }

    val Album: ImageVector by lazy {
        icon("Album") {
            line("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0zM14.75 7.24A5.5 5.5 0 0 1 17.17 10.12")
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack", autoMirror = true) {
            line("M19 12H5M11 6l-6 6 6 6")
        }
    }

    val ArrowDownward: ImageVector by lazy {
        icon("ArrowDownward") {
            line("M12 5v14M6 13l6 6 6-6")
        }
    }

    val ArrowUpward: ImageVector by lazy {
        icon("ArrowUpward") {
            line("M12 19V5M6 11l6-6 6 6")
        }
    }

    val AutoStories: ImageVector by lazy {
        icon("AutoStories") {
            line("M5 18.5V6c0-1.1.9-2 2-2h11c.3 0 .5.2.5.5V17H6.8C5.8 17 5 17.7 5 18.5S5.8 20 6.8 20h11.7M9 4v6.2l1.6-1.2 1.6 1.2V4")
        }
    }

    val Bedtime: ImageVector by lazy {
        icon("Bedtime") {
            line("M19.46 13.29A8 8 0 1 1 10.71 4.54A6.5 6.5 0 0 0 19.46 13.29z")
        }
    }

    val Block: ImageVector by lazy {
        icon("Block") {
            line("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM6 6l12 12")
        }
    }

    val BookmarkAdd: ImageVector by lazy {
        icon("BookmarkAdd") {
            line("M17.5 11v9.5L12 16.8l-5.5 3.7V5.5C6.5 4.7 7.2 4 8 4h4.5M17.5 3v6M14.5 6h6")
        }
    }

    val BookmarkAdded: ImageVector by lazy {
        icon("BookmarkAdded") {
            line("M17.5 11v9.5L12 16.8l-5.5 3.7V5.5C6.5 4.7 7.2 4 8 4h4.5M14 6l2 2 4-4.2")
        }
    }

    val Bookmarks: ImageVector by lazy {
        icon("Bookmarks") {
            line("M15.5 7.5v13L11 17.5l-4.5 3v-13c0-.8.7-1.5 1.5-1.5h6c.8 0 1.5.7 1.5 1.5zM9.5 3.5H16c.8 0 1.5.7 1.5 1.5v12.5")
        }
    }

    val BugReport: ImageVector by lazy {
        icon("BugReport") {
            line("M8 11a4 4 0 0 1 8 0v4.5a4 4 0 0 1-8 0zM10 6.4a2 2 0 0 1 4 0M10.7 5L9.2 3.5M13.3 5l1.5-1.5M8 12H4.5M16 12h3.5M8 16H5M16 16h3M8.8 8.6L6.6 7M15.2 8.6L17.4 7M12 11v8")
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            line("M5 12.5l4.5 4.5L19 7.5")
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            line("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM8.2 12.3l2.6 2.6 5-5.2")
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft") {
            line("M14.5 6l-6 6 6 6")
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight") {
            line("M9.5 6l6 6-6 6")
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            line("M6.5 6.5l11 11M17.5 6.5l-11 11")
        }
    }

    val CloudDownload: ImageVector by lazy {
        icon("CloudDownload") {
            line("M7.5 18.5H17a3.5 3.5 0 0 0 .5-6.97A5.5 5.5 0 0 0 6.9 10.1a4.3 4.3 0 0 0 .6 8.4zM12 11v5.5M9.8 14.3l2.2 2.2 2.2-2.2")
        }
    }

    val ContentCopy: ImageVector by lazy {
        icon("ContentCopy") {
            line("M9 8.5h9c.8 0 1.5.7 1.5 1.5v9c0 .8-.7 1.5-1.5 1.5H9c-.8 0-1.5-.7-1.5-1.5v-9c0-.8.7-1.5 1.5-1.5zM4.5 15.5V5c0-.8.7-1.5 1.5-1.5h9.5")
        }
    }

    val ContentPaste: ImageVector by lazy {
        icon("ContentPaste") {
            line("M8 5H6.5C5.7 5 5 5.7 5 6.5v13c0 .8.7 1.5 1.5 1.5h11c.8 0 1.5-.7 1.5-1.5v-13c0-.8-.7-1.5-1.5-1.5H16M9 3.5h6c.6 0 1 .4 1 1V6c0 .6-.4 1-1 1H9c-.6 0-1-.4-1-1V4.5c0-.6.4-1 1-1z")
        }
    }

    val DarkMode: ImageVector by lazy {
        icon("DarkMode") {
            line("M19.46 13.29A8 8 0 1 1 10.71 4.54A6.5 6.5 0 0 0 19.46 13.29z")
        }
    }

    val DeleteOutline: ImageVector by lazy {
        icon("DeleteOutline") {
            line("M4.5 7h15M9.5 7V5.2c0-.4.3-.7.7-.7h3.6c.4 0 .7.3.7.7V7M6.5 7l.9 11.6c.1.8.7 1.4 1.5 1.4h6.2c.8 0 1.4-.6 1.5-1.4L17.5 7M10.2 10.5v6M13.8 10.5v6")
        }
    }

    val DeleteSweep: ImageVector by lazy {
        icon("DeleteSweep") {
            line("M3 8h9M6 8V6.5c0-.3.2-.5.5-.5h2c.3 0 .5.2.5.5V8M4.5 8l.6 9.6c.1.8.6 1.4 1.4 1.4h3c.8 0 1.3-.6 1.4-1.4L11.5 8M15 9h6M15 13h5M15 17h4")
        }
    }

    val Description: ImageVector by lazy {
        icon("Description") {
            line("M13.5 3.5H7c-.8 0-1.5.7-1.5 1.5v14c0 .8.7 1.5 1.5 1.5h10c.8 0 1.5-.7 1.5-1.5V8.5zM13.5 3.5v5h5M8.8 12.5h6.4M8.8 15.8h6.4")
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            line("M12 4v11M7.5 10.5L12 15l4.5-4.5M4.5 15.5V18c0 .8.7 1.5 1.5 1.5h12c.8 0 1.5-.7 1.5-1.5v-2.5")
        }
    }

    val DownloadDone: ImageVector by lazy {
        icon("DownloadDone") {
            line("M6 11.5l4 4 8-8.5M5.5 19.5h13")
        }
    }

    val DownloadForOffline: ImageVector by lazy {
        icon("DownloadForOffline") {
            line("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM12 7v7.5M8.8 11.3l3.2 3.2 3.2-3.2M8.5 17.2h7")
        }
    }

    val DragHandle: ImageVector by lazy {
        icon("DragHandle") {
            line("M5 9.5h14M5 14.5h14")
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            line("M4.5 19.5l.92-3.04 9.9-9.9a1.5 1.5 0 0 1 2.12 2.12l-9.9 9.9zM13.69 8.19l2.12 2.12")
        }
    }

    val EditNote: ImageVector by lazy {
        icon("EditNote") {
            line("M4 7h10M4 11h10M4 15h6M13.2 19.8l.64-2.47 4.81-4.81 1.83 1.84-4.8 4.8z")
        }
    }

    val ExpandLess: ImageVector by lazy {
        icon("ExpandLess") {
            line("M6 14.5l6-6 6 6")
        }
    }

    val ExpandMore: ImageVector by lazy {
        icon("ExpandMore") {
            line("M6 9.5l6 6 6-6")
        }
    }

    val FastForward: ImageVector by lazy {
        icon("FastForward") {
            solid("M3.5 6.5v11l8-5.5zM12.5 6.5v11l8-5.5z")
        }
    }

    val FastRewind: ImageVector by lazy {
        icon("FastRewind") {
            solid("M11.5 6.5v11L3.5 12zM20.5 6.5v11L12.5 12z")
        }
    }

    val Favorite: ImageVector by lazy {
        icon("Favorite") {
            solid("M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0 1 12 7.4 4.3 4.3 0 0 1 19.5 10c0 5.4-7.5 10-7.5 10z")
        }
    }

    val FavoriteBorder: ImageVector by lazy {
        icon("FavoriteBorder") {
            line("M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0 1 12 7.4 4.3 4.3 0 0 1 19.5 10c0 5.4-7.5 10-7.5 10z")
        }
    }

    val FileDownload: ImageVector by lazy {
        icon("FileDownload") {
            line("M12 4v11M7.5 10.5L12 15l4.5-4.5M5.5 19.5h13")
        }
    }

    val FileOpen: ImageVector by lazy {
        icon("FileOpen") {
            line("M13.5 3.5H7c-.8 0-1.5.7-1.5 1.5v14c0 .8.7 1.5 1.5 1.5h10c.8 0 1.5-.7 1.5-1.5V8.5zM13.5 3.5v5h5M9.5 17l4.5-4.5M10.5 12.5H14V16")
        }
    }

    val FileUpload: ImageVector by lazy {
        icon("FileUpload") {
            line("M12 15.5V4.5M7.5 9L12 4.5 16.5 9M5.5 19.5h13")
        }
    }

    val Flip: ImageVector by lazy {
        icon("Flip") {
            line("M12 3v2M12 8v2M12 13v2M12 18v2M15 5h3.5c.8 0 1.5.7 1.5 1.5v11c0 .8-.7 1.5-1.5 1.5H15")
            solid("M9 5H5.5C4.7 5 4 5.7 4 6.5v11c0 .8.7 1.5 1.5 1.5H9z")
        }
    }

    val FolderOpen: ImageVector by lazy {
        icon("FolderOpen") {
            line("M3.5 18.5V6c0-.8.7-1.5 1.5-1.5h4l2 2h7c.8 0 1.5.7 1.5 1.5v2M3.5 18.5l2.4-7c.2-.6.8-1 1.4-1H20c.7 0 1.2.7 1 1.3l-2 5.7c-.2.6-.8 1-1.4 1H3.5z")
        }
    }

    val FormatListBulleted: ImageVector by lazy {
        icon("FormatListBulleted", autoMirror = true) {
            fill("M3.7 6.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0zM3.7 12a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0zM3.7 17.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z")
            line("M9 6.5h11M9 12h11M9 17.5h11")
        }
    }

    val FormatSize: ImageVector by lazy {
        icon("FormatSize") {
            line("M4 6h10M9 6v13M13 11.5h7M16.5 11.5V19")
        }
    }

    val Forward30: ImageVector by lazy {
        icon("Forward30") {
            line("M18.51 6.54A8.5 8.5 0 1 1 12 3.5M9.86 1.7L12 3.5 9.86 5.3")
            line("M8.6 9.5h2.4l-1.4 1.8c1 0 1.7.6 1.7 1.5s-.7 1.6-1.7 1.6c-.6 0-1.1-.2-1.4-.6M14.6 9.7c.9 0 1.5 1.1 1.5 2.4s-.6 2.4-1.5 2.4-1.5-1.1-1.5-2.4.6-2.4 1.5-2.4z", FineLineWeight)
        }
    }

    val GraphicEq: ImageVector by lazy {
        icon("GraphicEq") {
            line("M4.5 5h15c.8 0 1.5.7 1.5 1.5v11c0 .8-.7 1.5-1.5 1.5h-15c-.8 0-1.5-.7-1.5-1.5v-11C3 5.7 3.7 5 4.5 5zM5.84 11.12A10 10 0 0 1 18.16 11.12M12 17l3.2-6.4")
        }
    }

    val GridView: ImageVector by lazy {
        icon("GridView") {
            line("M4.5 4.5h6v6h-6zM13.5 4.5h6v6h-6zM4.5 13.5h6v6h-6zM13.5 13.5h6v6h-6z")
        }
    }

    val Headphones: ImageVector by lazy {
        icon("Headphones") {
            line("M4 15.5V12a8 8 0 0 1 16 0v3.5M4 15.5a2 2 0 0 1 2-2h2V20H6a2 2 0 0 1-2-2zM20 15.5a2 2 0 0 0-2-2h-2V20h2a2 2 0 0 0 2-2z")
        }
    }

    val History: ImageVector by lazy {
        icon("History") {
            line("M6.27 7.98A7 7 0 1 0 11.39 5.03M13.65 2.77l-2.26 2.26 2.62 1.83M12 8.5V12l2.5 1.8")
        }
    }

    val Home: ImageVector by lazy {
        icon("Home") {
            line("M4 10.5L12 4l8 6.5V19c0 .8-.7 1.5-1.5 1.5h-13C4.7 20.5 4 19.8 4 19zM9.5 20.5V14h5v6.5")
        }
    }

    val Image: ImageVector by lazy {
        icon("Image") {
            line("M5.5 4h13c.8 0 1.5.7 1.5 1.5v13c0 .8-.7 1.5-1.5 1.5h-13c-.8 0-1.5-.7-1.5-1.5v-13C4 4.7 4.7 4 5.5 4zM4 16.5l4.5-4.5 3.5 3.5 2.5-2.5 5.5 5.5M13.9 8.5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0z")
        }
    }

    val Info: ImageVector by lazy {
        icon("Info") {
            line("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM12 11v5.5")
            fill("M10.9 7.9a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z")
        }
    }

    val KeyboardArrowDown: ImageVector by lazy {
        icon("KeyboardArrowDown") {
            line("M6 9.5l6 6 6-6")
        }
    }

    val KeyboardArrowLeft: ImageVector by lazy {
        icon("KeyboardArrowLeft", autoMirror = true) {
            line("M14.5 6l-6 6 6 6")
        }
    }

    val KeyboardArrowRight: ImageVector by lazy {
        icon("KeyboardArrowRight", autoMirror = true) {
            line("M9.5 6l6 6-6 6")
        }
    }

    val LibraryMusic: ImageVector by lazy {
        icon("LibraryMusic") {
            line("M4 6h11v12H4c-.8 0-1.5-.7-1.5-1.5v-9C2.5 6.7 3.2 6 4 6zM15 6a6 6 0 0 1 0 12M15 9a3 3 0 0 1 0 6")
        }
    }

    val LightMode: ImageVector by lazy {
        icon("LightMode") {
            line("M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM12 3v2M12 19v2M3 12h2M19 12h2M16.95 7.05l1.41-1.41M5.64 18.36l1.41-1.41M16.95 16.95l1.41 1.41M5.64 5.64l1.41 1.41")
        }
    }

    val LocalFireDepartment: ImageVector by lazy {
        icon("LocalFireDepartment") {
            line("M12 21a6 6 0 0 1-6-6c0-3.5 2.6-5.6 3.6-8.6.9 1.6 1.4 2.8 1.4 4.3 1.5-1.2 2.6-3.3 2.7-6.2 2.6 1.9 4.3 5.3 4.3 8.5 0 4.4-2.7 8-6 8zM12 21c-1.5 0-2.6-1.2-2.6-2.7 0-1.6 1.3-2.4 1.9-3.9 1.4 1 3.3 2.1 3.3 3.9 0 1.5-1.1 2.7-2.6 2.7z")
        }
    }

    val Lyrics: ImageVector by lazy {
        icon("Lyrics") {
            line("M5.5 4.5h13c.8 0 1.5.7 1.5 1.5v9c0 .8-.7 1.5-1.5 1.5H10l-4 3.5v-3.5h-.5c-.8 0-1.5-.7-1.5-1.5V6c0-.8.7-1.5 1.5-1.5zM7.5 8.5h5M7.5 11.5h3.5M12.4 12.2a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0zM15 12.2V7.6l1.8.6")
        }
    }

    val MenuBook: ImageVector by lazy {
        icon("MenuBook", autoMirror = true) {
            line("M3 6c3-1.3 6-1 9 1 3-2 6-2.3 9-1v12.5c-3-1.3-6-1-9 1-3-2-6-2.3-9-1zM12 7v12.5")
        }
    }

    val MoreVert: ImageVector by lazy {
        icon("MoreVert") {
            fill("M10.3 5.5a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0zM10.3 12a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0zM10.3 18.5a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z")
        }
    }

    val MusicNote: ImageVector by lazy {
        icon("MusicNote") {
            line("M8.5 17a3 3 0 1 0 6 0a3 3 0 1 0 -6 0zM14.5 17V4.5c1.2 2 4.8 2.2 4.8 5.5")
        }
    }

    val NorthWest: ImageVector by lazy {
        icon("NorthWest") {
            line("M17 17L7 7M7 15V7h8")
        }
    }

    val OpenInFull: ImageVector by lazy {
        icon("OpenInFull") {
            line("M14 4h6v6M20 4l-6.5 6.5M10 20H4v-6M4 20l6.5-6.5")
        }
    }

    val OpenInNew: ImageVector by lazy {
        icon("OpenInNew", autoMirror = true) {
            line("M10.5 4.5H6c-.8 0-1.5.7-1.5 1.5v12c0 .8.7 1.5 1.5 1.5h12c.8 0 1.5-.7 1.5-1.5v-4.5M14 4h6v6M20 4l-8.5 8.5")
        }
    }

    val Pause: ImageVector by lazy {
        icon("Pause") {
            solid("M7.2 5.6h2.8v12.8H7.2zM14 5.6h2.8v12.8H14z")
        }
    }

    val PhotoCamera: ImageVector by lazy {
        icon("PhotoCamera") {
            line("M4.5 7.5h3L9 5h6l1.5 2.5h3c.8 0 1.5.7 1.5 1.5v9c0 .8-.7 1.5-1.5 1.5h-15c-.8 0-1.5-.7-1.5-1.5V9c0-.8.7-1.5 1.5-1.5zM8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z")
        }
    }

    val PhotoLibrary: ImageVector by lazy {
        icon("PhotoLibrary") {
            line("M5 3.5h14c.8 0 1.5.7 1.5 1.5v14c0 .8-.7 1.5-1.5 1.5H5c-.8 0-1.5-.7-1.5-1.5V5c0-.8.7-1.5 1.5-1.5z")
            solid("M3.5 13.5h17v2.4h-17z")
        }
    }

    val PictureInPictureAlt: ImageVector by lazy {
        icon("PictureInPictureAlt") {
            line("M4.5 5h15c.8 0 1.5.7 1.5 1.5v11c0 .8-.7 1.5-1.5 1.5h-15c-.8 0-1.5-.7-1.5-1.5v-11C3 5.7 3.7 5 4.5 5z")
            solid("M12.5 12h5v3.5h-5z")
        }
    }

    val PlayArrow: ImageVector by lazy {
        icon("PlayArrow") {
            solid("M8 5.6v12.8L18.8 12z")
        }
    }

    val PlaylistAdd: ImageVector by lazy {
        icon("PlaylistAdd", autoMirror = true) {
            line("M4 6.5h12M4 11h12M4 15.5h7M17.5 13v7M14 16.5h7")
        }
    }

    val QueueMusic: ImageVector by lazy {
        icon("QueueMusic", autoMirror = true) {
            line("M4 6.5h12M4 11h10M4 15.5h7M14.6 17.5a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0zM19 17.5V9l2 .9")
        }
    }

    val Radio: ImageVector by lazy {
        icon("Radio") {
            line("M4.5 8h15c.8 0 1.5.7 1.5 1.5v9c0 .8-.7 1.5-1.5 1.5h-15c-.8 0-1.5-.7-1.5-1.5v-9C3 8.7 3.7 8 4.5 8zM7.5 8l9-4.5M6.5 12h6M6.5 14.5h6M6.5 17h6M14.5 14.5a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z")
        }
    }

    val RecordVoiceOver: ImageVector by lazy {
        icon("RecordVoiceOver") {
            line("M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM3 19.5c0-3.3 2.7-5.5 6-5.5s6 2.2 6 5.5M16.5 5.5a4.5 4.5 0 0 1 0 6M19 3.5a8 8 0 0 1 0 10")
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            line("M17.73 7.98A7 7 0 1 1 12.61 5.03M10.35 2.77l2.26 2.26-2.62 1.83")
        }
    }

    val Remove: ImageVector by lazy {
        icon("Remove") {
            line("M5 12h14")
        }
    }

    val Repeat: ImageVector by lazy {
        icon("Repeat") {
            line("M5 11V9.5A2.5 2.5 0 0 1 7.5 7H19M16 4l3 3-3 3M19 13v1.5a2.5 2.5 0 0 1-2.5 2.5H5M8 20l-3-3 3-3")
        }
    }

    val RepeatOne: ImageVector by lazy {
        icon("RepeatOne") {
            line("M5 11V9.5A2.5 2.5 0 0 1 7.5 7H19M16 4l3 3-3 3M19 13v1.5a2.5 2.5 0 0 1-2.5 2.5H5M8 20l-3-3 3-3")
            line("M11.2 10.6l1.2-.9v4.6", FineLineWeight)
        }
    }

    val Replay: ImageVector by lazy {
        icon("Replay") {
            line("M6.27 7.98A7 7 0 1 0 11.39 5.03M13.65 2.77l-2.26 2.26 2.62 1.83")
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            line("M17 10.5a6.5 6.5 0 1 1-13 0 6.5 6.5 0 0 1 13 0zM15.2 15.2L20 20")
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings") {
            line("M6 12.5a6 6 0 1 0 12 0a6 6 0 1 0 -12 0zM13.25 10.33L14.75 7.74")
            fill("M4.64 19a0.85 0.85 0 1 0 1.7 0a0.85 0.85 0 1 0 -1.7 0zM2.65 8.98a0.85 0.85 0 1 0 1.7 0a0.85 0.85 0 1 0 -1.7 0zM11.15 3.3a0.85 0.85 0 1 0 1.7 0a0.85 0.85 0 1 0 -1.7 0zM19.65 8.98a0.85 0.85 0 1 0 1.7 0a0.85 0.85 0 1 0 -1.7 0zM17.66 19a0.85 0.85 0 1 0 1.7 0a0.85 0.85 0 1 0 -1.7 0z")
        }
    }

    val Share: ImageVector by lazy {
        icon("Share") {
            line("M15.2 5.5a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0zM4.2 12a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0zM15.2 18.5a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0zM9 10.52L15 6.98M9 13.48L15 17.02")
        }
    }

    val Shuffle: ImageVector by lazy {
        icon("Shuffle") {
            line("M4 7h3c3.5 0 5.5 10 9.5 10H20M4 17h3c1.5 0 2.6-1.4 3.5-3.2M13.5 10.2C14.4 8.4 15.5 7 17 7h3M17.5 4.5L20 7l-2.5 2.5M17.5 14.5L20 17l-2.5 2.5")
        }
    }

    val SkipNext: ImageVector by lazy {
        icon("SkipNext") {
            solid("M5.5 6.2v11.6L13.8 12zM16.4 6h1.8v12h-1.8z")
        }
    }

    val SkipPrevious: ImageVector by lazy {
        icon("SkipPrevious") {
            solid("M18.5 6.2v11.6L10.2 12zM5.8 6h1.8v12H5.8z")
        }
    }

    val Speaker: ImageVector by lazy {
        icon("Speaker") {
            line("M7 3h10c.8 0 1.5.7 1.5 1.5v15c0 .8-.7 1.5-1.5 1.5H7c-.8 0-1.5-.7-1.5-1.5v-15C5.5 3.7 6.2 3 7 3zM8.5 14.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0zM10.7 7.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z")
        }
    }

    val Speed: ImageVector by lazy {
        icon("Speed") {
            line("M5.07 17A8 8 0 1 1 18.93 17M12 13l3.5-4")
            fill("M10.5 13a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z")
        }
    }

    val SurroundSound: ImageVector by lazy {
        icon("SurroundSound") {
            line("M7.76 7.76a6 6 0 0 0 0 8.48M16.24 7.76a6 6 0 0 1 0 8.48M4.93 4.93a10 10 0 0 0 0 14.14M19.07 4.93a10 10 0 0 1 0 14.14")
            fill("M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z")
        }
    }

    val Sync: ImageVector by lazy {
        icon("Sync") {
            line("M5.89 9.78A6.5 6.5 0 0 1 18.11 9.78M19.07 7.15l-.96 2.63-2.42-1.4M18.11 14.22A6.5 6.5 0 0 1 5.89 14.22M4.93 16.85l.96-2.63 2.42 1.4")
        }
    }

    val Timer: ImageVector by lazy {
        icon("Timer") {
            line("M19 13.5a7 7 0 1 1-14 0 7 7 0 0 1 14 0zM10 3h4M12 3v3.5M12 13.5l3-3M18 7.5l1.4-1.4")
        }
    }

    val TouchApp: ImageVector by lazy {
        icon("TouchApp") {
            line("M10 16V5.5a1.5 1.5 0 0 1 3 0V11h4.2c1.3 0 2.3 1 2.3 2.3V16c0 2.5-2 4.5-4.5 4.5h-2.3c-1.3 0-2.5-.6-3.3-1.6L5.6 15.4c-.5-.7-.4-1.6.3-2.1.6-.4 1.4-.3 1.9.3L10 16M8.12 4.27A3.6 3.6 0 0 1 14.88 4.27")
        }
    }

    val Translate: ImageVector by lazy {
        icon("Translate") {
            line("M4 6h8M8 4.5V6M10.5 6c-.8 3.6-3 6-6 7.5M6 9c1.2 2 2.8 3.4 4.6 4.2M12.5 20l3.8-9h.4l3.8 9M13.8 17h5.4")
        }
    }

    val Tune: ImageVector by lazy {
        icon("Tune") {
            line("M6 4v16M12 4v16M18 4v16")
            solid("M4.3 12.8h3.4v2.4H4.3zM10.3 6.8h3.4v2.4h-3.4zM16.3 10.8h3.4v2.4h-3.4z")
        }
    }

    val UploadFile: ImageVector by lazy {
        icon("UploadFile") {
            line("M13.5 3.5H7c-.8 0-1.5.7-1.5 1.5v14c0 .8.7 1.5 1.5 1.5h10c.8 0 1.5-.7 1.5-1.5V8.5zM13.5 3.5v5h5M12 17.5v-6M9.5 14l2.5-2.5 2.5 2.5")
        }
    }

    val Usb: ImageVector by lazy {
        icon("Usb") {
            line("M12 19V5.5M12 15L7.5 12V9.6M12 13l4.5-2.5V8.5M6.3 8.4a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z")
            solid("M12 3l2 2.8h-4zM15.6 6.7h1.8v1.8h-1.8z")
            fill("M10.3 19.6a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0z")
        }
    }

    val Wifi: ImageVector by lazy {
        icon("Wifi") {
            line("M3.51 10.01a12 12 0 0 1 16.98 0M6.34 12.84a8 8 0 0 1 11.32 0M9.17 15.67a4 4 0 0 1 5.66 0")
            fill("M10.6 18.6a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z")
        }
    }
}

private const val LineWeight = 1.6f
private const val FineLineWeight = 1.3f
private val Ink = SolidColor(Color.Black)

private inline fun icon(
    name: String,
    autoMirror: Boolean = false,
    block: ImageVector.Builder.() -> Unit
): ImageVector = ImageVector.Builder(
    name = "Shabeki.$name",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = autoMirror
).apply(block).build()

/** An engraved line. */
private fun ImageVector.Builder.line(pathData: String, weight: Float = LineWeight) {
    addPath(
        pathData = addPathNodes(pathData),
        stroke = Ink,
        strokeLineWidth = weight,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    )
}

/** A filled shape with the same rounded edge as the lines. */
private fun ImageVector.Builder.solid(pathData: String) {
    addPath(
        pathData = addPathNodes(pathData),
        fill = Ink,
        stroke = Ink,
        strokeLineWidth = LineWeight,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    )
}

/** A dot or other small fill with no outline. */
private fun ImageVector.Builder.fill(pathData: String) {
    addPath(pathData = addPathNodes(pathData), fill = Ink)
}
