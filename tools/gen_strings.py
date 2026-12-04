#!/usr/bin/env python3
"""Source of truth for UI text.

Writes core-ui/src/main/res/values (Arabic, the default), values-ar (the same Arabic, so that
Android does not prefer English for an Arabic user whose second language is English) and
values-en. Edit this file, then run:  python3 tools/gen_strings.py
"""
import pathlib

# name: (Arabic, English)
STRINGS = {
    "app_name": ("مونتاج برو", "Montaj Pro"),

    "common_back": ("رجوع", "Back"),
    "common_cancel": ("إلغاء", "Cancel"),
    "common_close": ("إغلاق", "Close"),
    "common_save": ("حفظ", "Save"),
    "common_rename": ("إعادة تسمية", "Rename"),
    "common_reset": ("إعادة الضبط", "Reset"),
    "common_play": ("تشغيل", "Play"),
    "common_pause": ("إيقاف مؤقت", "Pause"),

    "home_new_project": ("مشروع جديد", "New project"),
    "home_new_hint": ("اختر فيديوهاتك وصورك وابدأ المونتاج", "Pick your videos and photos and start editing"),
    "home_recent": ("المشاريع الأخيرة", "Recent projects"),
    "home_import": ("استيراد مشروع", "Import project"),
    "home_empty_title": ("لا توجد مشاريع بعد", "No projects yet"),
    "home_empty_body": ("ابدأ بمشروع جديد، وسيُحفظ هنا تلقائياً.", "Start a new project and it will be saved here automatically."),
    "home_open": ("فتح", "Open"),
    "home_export_file": ("تصدير ملف المشروع", "Export project file"),
    "home_project_options": ("خيارات المشروع %1$s", "Options for %1$s"),
    "home_delete_title": ("حذف المشروع؟", "Delete project?"),
    "home_delete_body": (
        "سيُحذف المشروع «%1$s» ونسخه الاحتياطية. لن تُحذف ملفاتك الأصلية.",
        "“%1$s” and its backups will be deleted. Your original files stay untouched.",
    ),
    "home_imported": ("تم استيراد المشروع.", "Project imported."),
    "home_exported": (
        "حُفظ ملف المشروع. يحتوي على التعديلات فقط دون الفيديوهات.",
        "Project file saved. It holds your edits only, not the videos.",
    ),
    "home_bad_file": ("هذا الملف ليس مشروعاً صالحاً.", "This file is not a valid project."),
    "home_file_error": ("تعذّر الوصول إلى الملف. جرّب مكاناً آخر.", "The file could not be accessed. Try another location."),
    "project_copy_name": ("%1$s (نسخة)", "%1$s (copy)"),
    "project_default_name": ("مشروع %1$s", "Project %1$s"),
    "new_project_failed_title": ("تعذّر إنشاء المشروع", "The project could not be created"),
    "new_project_failed_body": ("تأكد من وجود مساحة كافية ثم أعد المحاولة.", "Check that there is enough free space and try again."),

    "picker_title": ("إضافة وسائط", "Add media"),
    "picker_tab_video": ("فيديو", "Video"),
    "picker_tab_image": ("صور", "Photos"),
    "picker_tab_audio": ("صوت", "Audio"),
    "picker_tab_files": ("الملفات", "Files"),
    "picker_search": ("ابحث بالاسم", "Search by name"),
    "picker_all_albums": ("كل الألبومات", "All albums"),
    "picker_preview": ("معاينة", "Preview"),
    "picker_confirm": ("إضافة", "Add"),
    "picker_selected_count": ("المحدد: %1$d", "Selected: %1$d"),
    "picker_permission_title": ("نحتاج إذن الوصول", "Permission needed"),
    "picker_permission_body": (
        "اسمح للتطبيق بقراءة ملفاتك ليعرضها هنا. تبقى على جهازك ولا تُرفع إلى أي مكان.",
        "Allow access so your files can be listed here. They stay on your device and are never uploaded.",
    ),
    "picker_permission_action": ("منح الإذن", "Grant access"),
    "picker_partial_body": ("تظهر العناصر التي سمحت بها فقط.", "Only the items you allowed are shown."),
    "picker_partial_action": ("تعديل", "Change"),
    "picker_empty_title": ("لا توجد ملفات", "Nothing here"),
    "picker_empty_body": ("لم نجد ملفات من هذا النوع على جهازك.", "No files of this type were found on your device."),
    "picker_no_results": ("لا توجد نتائج", "No results"),
    "picker_no_results_body": ("جرّب اسماً آخر أو ألبوماً آخر.", "Try another name or album."),
    "picker_browse_files": ("تصفّح الملفات", "Browse files"),
    "picker_files_body": ("اختر ملفات من أي مجلد أو تخزين سحابي مثبّت على جهازك.", "Choose files from any folder or storage provider on your device."),
    "picker_load_failed": ("تعذّر تحميل قائمة الملفات.", "Could not load the file list."),
    "sort_newest": ("الأحدث", "Newest"),
    "sort_oldest": ("الأقدم", "Oldest"),
    "sort_name": ("الاسم", "Name"),
    "sort_longest": ("الأطول", "Longest"),
    "sort_largest": ("الأكبر حجماً", "Largest"),
    "error_file_unreadable": ("تعذّرت قراءة الملف: %1$s", "Could not read the file: %1$s"),
    "error_file_type": ("نوع الملف غير مدعوم: %1$s", "Unsupported file type: %1$s"),
    "error_file_codec": ("جهازك لا يستطيع فك ترميز: %1$s", "Your device cannot decode: %1$s"),
    "error_file_hdr": ("فيديو HDR يحتاج أندرويد 10 أو أحدث: %1$s", "HDR video needs Android 10 or newer: %1$s"),
    "error_kind_not_allowed": ("هذا النوع غير مقبول هنا: %1$s", "This kind of file is not accepted here: %1$s"),

    "editor_saved": ("محفوظ", "Saved"),
    "editor_unsaved": ("تغييرات لم تُحفظ بعد", "Changes not saved yet"),
    "editor_export": ("تصدير", "Export"),
    "editor_undo": ("تراجع", "Undo"),
    "editor_redo": ("إعادة", "Redo"),
    "editor_project_settings": ("إعدادات المشروع", "Project settings"),
    "editor_snap_on": ("الالتصاق المغناطيسي مفعّل", "Magnetic snapping on"),
    "editor_snap_off": ("الالتصاق المغناطيسي متوقف", "Magnetic snapping off"),
    "editor_ripple_on": ("التحرير المتموّج مفعّل", "Ripple editing on"),
    "editor_ripple_off": ("التحرير المتموّج متوقف", "Ripple editing off"),
    "editor_to_start": ("إلى البداية", "Go to start"),
    "editor_to_end": ("إلى النهاية", "Go to end"),
    "editor_previous_frame": ("الإطار السابق", "Previous frame"),
    "editor_next_frame": ("الإطار التالي", "Next frame"),
    "editor_zoom_in": ("تكبير الخط الزمني", "Zoom timeline in"),
    "editor_zoom_out": ("تصغير الخط الزمني", "Zoom timeline out"),
    "editor_fullscreen": ("ملء الشاشة", "Full screen"),
    "editor_empty_title": ("المشروع فارغ", "This project is empty"),
    "editor_empty_body": ("أضف فيديو أو صورة لتبدأ.", "Add a video or photo to begin."),
    "editor_missing_title": ("المشروع غير موجود", "Project not found"),
    "editor_missing_body": ("ربما حُذف. عد إلى قائمة المشاريع.", "It may have been deleted. Go back to your projects."),
    "editor_corrupt_title": ("ملف المشروع تالف", "The project is damaged"),
    "editor_corrupt_body": ("يمكنك استعادة آخر نسخة احتياطية سليمة.", "You can restore the latest working backup."),
    "editor_restore_backup": ("استعادة النسخة الاحتياطية", "Restore backup"),
    "editor_missing_media": ("ملفات لم تعد متاحة: %1$s", "Files no longer available: %1$s"),
    "editor_preview_error": ("تعذّرت المعاينة (%1$s). تراجع عن آخر تعديل أو غيّر الملف.", "Preview failed (%1$s). Undo the last change or replace the file."),
    "editor_save_failed": ("تعذّر الحفظ. تأكد من وجود مساحة كافية.", "Saving failed. Check that there is enough free space."),
    "editor_aspect": ("نسبة الأبعاد", "Aspect ratio"),
    "editor_aspect_hint": ("لا يُقص أي جزء من الصورة، وتظهر أشرطة سوداء عند اختلاف النسبة.", "Nothing is cropped; black bars appear when ratios differ."),
    "aspect_original": ("الأصلية", "Original"),

    "tool_add": ("وسائط", "Media"),
    "tool_text": ("نص", "Text"),
    "tool_music": ("موسيقى", "Music"),
    "tool_sfx": ("مؤثر صوتي", "Sound FX"),
    "tool_voice": ("ملف صوتي", "Voice file"),
    "tool_aspect": ("الأبعاد", "Ratio"),
    "tool_split": ("تقسيم", "Split"),
    "tool_trim_start": ("قص البداية", "Trim start"),
    "tool_trim_end": ("قص النهاية", "Trim end"),
    "tool_delete": ("حذف", "Delete"),
    "tool_duplicate": ("نسخ", "Duplicate"),
    "tool_replace": ("استبدال", "Replace"),
    "tool_rotate": ("تدوير", "Rotate"),
    "tool_mirror": ("قلب أفقي", "Mirror"),
    "tool_volume": ("الصوت", "Volume"),
    "tool_edit": ("تعديل", "Edit"),
    "tool_earlier": ("تقديم", "Earlier"),
    "tool_later": ("تأخير", "Later"),
    "tool_deselect": ("إلغاء التحديد", "Deselect"),

    "edit_locked": ("المسار مقفل. افتح القفل أولاً.", "This track is locked. Unlock it first."),
    "edit_too_short": ("لا يمكن أن يقل المقطع عن عُشر ثانية. حرّك المؤشر إلى داخل المقطع.", "A clip cannot be shorter than a tenth of a second. Move the playhead inside the clip."),
    "edit_not_found": ("المقطع لم يعد موجوداً.", "That clip no longer exists."),
    "edit_wrong_kind": ("هذا الإجراء لا ينطبق على هذا المقطع.", "That action does not apply to this clip."),
    "edit_no_change": ("لا يوجد تغيير.", "Nothing to change."),
    "edit_nothing_to_split": ("ضع المؤشر داخل مقطع أو حدد مقطعاً أولاً.", "Put the playhead inside a clip or select one first."),

    "timeline_clip_description": ("%1$s، المدة %2$s", "%1$s, duration %2$s"),
    "track_options": ("خيارات مسار %1$s", "%1$s track options"),
    "track_mute": ("كتم", "Mute"),
    "track_unmute": ("إلغاء الكتم", "Unmute"),
    "track_lock": ("قفل", "Lock"),
    "track_unlock": ("فتح القفل", "Unlock"),
    "track_main": ("الفيديو", "Video"),
    "track_text": ("النصوص", "Text"),
    "track_music": ("الموسيقى", "Music"),
    "track_sfx": ("المؤثرات", "Sound FX"),
    "track_voice": ("الصوت", "Voice"),

    "text_add_title": ("نص جديد", "New text"),
    "text_edit_title": ("تعديل النص", "Edit text"),
    "text_field_label": ("النص", "Text"),
    "text_add_action": ("إضافة إلى الفيديو", "Add to video"),
    "text_font": ("الخط", "Font"),
    "text_align_start": ("البداية", "Start"),
    "text_align_center": ("الوسط", "Center"),
    "text_align_end": ("النهاية", "End"),
    "text_bold": ("عريض", "Bold"),
    "text_shadow": ("ظل", "Shadow"),
    "text_color": ("لون النص", "Text color"),
    "text_background": ("لون الخلفية", "Background color"),
    "text_none": ("بدون", "None"),
    "text_size": ("الحجم", "Size"),
    "text_stroke": ("سمك الحدود", "Outline width"),
    "text_position_x": ("الموضع الأفقي", "Horizontal position"),
    "text_position_y": ("الموضع الرأسي", "Vertical position"),
    "text_rotation": ("الدوران", "Rotation"),
    "text_opacity": ("الشفافية", "Opacity"),
    "text_letter_spacing": ("تباعد الحروف", "Letter spacing"),
    "text_import_srt": ("استيراد SRT", "Import SRT"),
    "text_export_srt": ("تصدير SRT", "Export SRT"),
    "srt_imported": ("تمت إضافة %1$d من الترجمات.", "Captions added: %1$d"),
    "srt_exported": ("حُفظ ملف الترجمة.", "Subtitle file saved."),
    "srt_failed": ("تعذّرت قراءة ملف الترجمة أو كتابته.", "Could not read or write the subtitle file."),
    "srt_none": ("لا توجد نصوص لتصديرها.", "There is no text to export."),

    "audio_title": ("الصوت", "Audio"),
    "audio_volume": ("مستوى الصوت", "Volume"),
    "audio_fade_in": ("ظهور تدريجي", "Fade in"),
    "audio_fade_out": ("اختفاء تدريجي", "Fade out"),

    "export_title": ("تصدير الفيديو", "Export video"),
    "export_presets": ("إعدادات المنصات", "Platform presets"),
    "export_aspect_project": ("كما في المشروع", "As in project"),
    "export_aspect_hint": ("تُطبق على هذا التصدير فقط ولا تغيّر المشروع.", "Applies to this export only; the project is not changed."),
    "export_resolution": ("الدقة", "Resolution"),
    "export_frame_rate": ("معدل الإطارات", "Frame rate"),
    "export_frame_rate_hint": ("هذا حد أقصى: لا تُصنع إطارات جديدة لفيديو معدله أقل.", "This is a maximum: no frames are invented for slower footage."),
    "export_codec": ("الترميز", "Codec"),
    "export_h265_unavailable": ("H.265 غير متاح في جهازك بهذه الإعدادات.", "H.265 is not available on this device with these settings."),
    "export_quality": ("الجودة", "Quality"),
    "quality_low": ("اقتصادية", "Smaller file"),
    "quality_medium": ("متوازنة", "Balanced"),
    "quality_high": ("عالية", "High"),
    "export_audio_bitrate": ("معدل بت الصوت", "Audio bitrate"),
    "export_sample_rate": ("معدل العينات", "Sample rate"),
    "export_free_note": ("مجاني بالكامل، بدون علامة مائية.", "Completely free, with no watermark."),
    "export_empty": ("أضف فيديو أو صورة قبل التصدير.", "Add a video or photo before exporting."),
    "export_busy": ("يجري تصدير مشروع آخر. انتظر حتى ينتهي.", "Another project is exporting. Wait for it to finish."),
    "export_unsupported": ("جهازك لا يدعم هذا المزيج. جرّب دقة أو معدل إطارات أقل.", "This device does not support this combination. Try a lower resolution or frame rate."),
    "export_low_space": ("المساحة المتبقية قليلة وقد يفشل التصدير.", "Free space is low; the export may fail."),
    "export_start": ("ابدأ التصدير", "Start export"),
    "export_queued": ("في الانتظار…", "Waiting…"),
    "export_running": ("جارٍ التصدير…", "Exporting…"),
    "export_background_hint": ("يمكنك مغادرة هذه الشاشة وسيستمر التصدير.", "You can leave this screen; the export keeps going."),
    "export_done": ("اكتمل التصدير", "Export complete"),
    "export_saved_to": ("حُفظ في المعرض داخل %1$s", "Saved to your gallery in %1$s"),
    "export_open": ("تشغيل الفيديو", "Play video"),
    "export_share": ("مشاركة", "Share"),
    "export_again": ("تصدير جديد", "Export again"),
    "export_no_player": ("لا يوجد تطبيق على جهازك لفتح هذا الملف.", "No app on your device can open this file."),
    "export_failed": ("فشل التصدير: %1$s", "Export failed: %1$s"),
    "export_cancelled": ("أُلغي التصدير.", "Export cancelled."),
    "export_permission_denied": ("بدون إذن التخزين لا يمكن حفظ الفيديو على هذا الإصدار من أندرويد.", "Without storage permission the video cannot be saved on this Android version."),
    "export_channel": ("تصدير الفيديو", "Video export"),
    "export_notification_title": ("تصدير %1$s", "Exporting %1$s"),

    "settings_title": ("الإعدادات", "Settings"),
    "settings_language": ("اللغة", "Language"),
    "language_system": ("لغة الجهاز", "System"),
    "settings_preview_quality": ("جودة المعاينة", "Preview quality"),
    "preview_performance": ("أداء", "Performance"),
    "preview_balanced": ("متوازنة", "Balanced"),
    "preview_high": ("عالية", "High"),
    "settings_preview_hint": ("تؤثر على المعاينة فقط، لا على الفيديو المصدَّر.", "Affects the preview only, never the exported video."),
    "settings_editing": ("التحرير", "Editing"),
    "settings_ripple": ("التحرير المتموّج", "Ripple editing"),
    "settings_snapping": ("الالتصاق المغناطيسي", "Magnetic snapping"),
    "settings_default_export": ("إعدادات التصدير الافتراضية", "Default export"),
    "settings_storage": ("التخزين", "Storage"),
    "settings_cache_size": ("الملفات المؤقتة: %1$s", "Temporary files: %1$s"),
    "settings_free_space": ("المساحة المتاحة: %1$s", "Free space: %1$s"),
    "settings_clear_cache": ("مسح الملفات المؤقتة", "Clear temporary files"),
    "settings_projects": ("المشاريع والنسخ الاحتياطي", "Projects and backup"),
    "settings_backup_note": (
        "يُحفظ المشروع تلقائياً كل 10 ثوانٍ مع آخر 10 نسخ احتياطية. لنقل مشروع، استخدم «تصدير ملف المشروع» من قائمته.",
        "Projects are saved every 10 seconds, keeping the last 10 backups. To move a project, use “Export project file” in its menu.",
    ),
    "settings_about": ("حول التطبيق", "About"),
    "settings_privacy": ("سياسة الخصوصية", "Privacy policy"),
    "settings_licenses": ("التراخيص", "Licenses"),
    "settings_version": ("الإصدار %1$s", "Version %1$s"),
    "privacy_policy_text": (
        "مونتاج برو يعمل بالكامل على جهازك.\n\n"
        "• لا يطلب التطبيق إذن الإنترنت، ولا يرفع أي فيديو أو صورة أو صوت أو بيانات.\n"
        "• لا توجد حسابات ولا إعلانات ولا أدوات تتبّع أو تحليلات.\n"
        "• يقرأ فقط الملفات التي تسمح له بها، لعرضها وتحريرها. ولا يعدّل ملفاتك الأصلية.\n"
        "• تُخزَّن مشاريعك داخل مساحة التطبيق على جهازك، وتُحذف عند إزالة التطبيق.\n"
        "• يُحفظ الفيديو المصدَّر في معرضك، ولا يُشارك إلا إذا اخترت أنت المشاركة.\n\n"
        "الأذونات: قراءة الوسائط لعرض ملفاتك، والإشعارات لإظهار تقدم التصدير، "
        "والخدمة الأمامية لإكمال التصدير، والكتابة على التخزين في أندرويد 9 وأقدم لحفظ الفيديو.",
        "Montaj Pro works entirely on your device.\n\n"
        "• The app does not ask for internet access and never uploads video, photos, audio or data.\n"
        "• There are no accounts, ads, trackers or analytics.\n"
        "• It only reads files you allow, to show and edit them. Your originals are never modified.\n"
        "• Projects are stored in the app’s own space and removed when you uninstall it.\n"
        "• Exported videos go to your gallery and are shared only if you choose to share.\n\n"
        "Permissions: media access to list your files, notifications to show export progress, "
        "a foreground service to finish exports, and storage writing on Android 9 and older to save videos.",
    ),
}


def escape(text: str) -> str:
    return (
        text.replace("\\", "\\\\")
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace("'", "\\'")
        .replace('"', '\\"')
        .replace("\n", "\\n")
    )


def render(index: int) -> str:
    rows = [f'    <string name="{name}">{escape(pair[index])}</string>' for name, pair in STRINGS.items()]
    header = "<!-- Generated by tools/gen_strings.py. Do not edit by hand. -->"
    return f'<?xml version="1.0" encoding="utf-8"?>\n{header}\n<resources>\n' + "\n".join(rows) + "\n</resources>\n"


def main() -> None:
    res = pathlib.Path(__file__).resolve().parent.parent / "core-ui/src/main/res"
    for folder, index in (("values", 0), ("values-ar", 0), ("values-en", 1)):
        target = res / folder / "strings.xml"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(render(index), encoding="utf-8")
    print(f"wrote {len(STRINGS)} strings")


if __name__ == "__main__":
    main()
