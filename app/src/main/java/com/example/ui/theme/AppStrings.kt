package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.AppLanguage
import com.example.model.PaperStyle
import com.example.model.ThemeMode

data class AppStrings(
    val appName: String,
    val splashTagline: String,
    val libraryTitle: String,
    val searchNotebooksHint: String,
    val newNotebook: String,
    val emptyLibraryTitle: String,
    val emptyLibrarySubtitle: String,
    val emptySearchTitle: String,
    val emptySearchSubtitle: String,
    val createFirstNotebook: String,
    val dialogNewNotebookTitle: String,
    val dialogRenameNotebookTitle: String,
    val notebookTitleLabel: String,
    val notebookTitlePlaceholder: String,
    val defaultUntitledTitle: String,
    val writingDirectionLabel: String,
    val directionLtr: String,
    val directionRtl: String,
    val cancel: String,
    val create: String,
    val save: String,
    val delete: String,
    val rename: String,
    val deleteNotebookConfirmTitle: String,
    val deleteNotebookConfirmBody: (String) -> String,
    val wordsCountLabel: (Int) -> String,
    val settingsTitle: String,
    val settingsAutoLiftDelay: String,
    val settingsAutoLiftDesc: String,
    val settingsDefaultDirection: String,
    val settingsPaperStyle: String,
    val settingsLayoutSection: String,
    val settingsWordSpacing: String,
    val settingsLiftedScale: String,
    val settingsThemeMode: String,
    val settingsLanguage: String,
    val languageArabic: String,
    val languageEnglish: String,
    val paperStyleTitle: (PaperStyle) -> String,
    val themeModeTitle: (ThemeMode) -> String,
    val editorUndo: String,
    val editorRedo: String,
    val editorExport: String,
    val exportPng: String,
    val exportPdf: String,
    val editorNewLine: String,
    val editorExtraSpace: String,
    val editorClearPad: String,
    val editorLiftNow: String,
    val editorDeleteWord: String,
    val editorEditWord: String,
    val writingPadHintLtr: String,
    val writingPadHintRtl: String,
    val directionBadgeRtl: String,
    val directionBadgeLtr: String,
    val cdBack: String,
    val cdSettings: String,
    val cdMoreOptions: String,
    val cdToggleView: String,
    val cdClearSearch: String,
    val cdEditTitle: String,
    val cdSwitchDirection: String,
    val cdEmptyIllustration: String
)

val ArabicStrings = AppStrings(
    appName = "InkLift",
    splashTagline = "اكتب بحرية… كلمةً بكلمة",
    libraryTitle = "الدفاتر",
    searchNotebooksHint = "ابحث في الدفاتر بالعنوان…",
    newNotebook = "دفتر جديد",
    emptyLibraryTitle = "مكتبك جاهز للكتابة",
    emptyLibrarySubtitle = "أنشئ دفتراً جديداً واكتب بشكل طبيعي في لوحة الكتابة السفلية — كل كلمة ترتفع وتنتظم تلقائياً على السطر.",
    emptySearchTitle = "لا توجد دفاتر مطابقة",
    emptySearchSubtitle = "جرّب كلمة بحث أخرى أو امسح عامل التصفية.",
    createFirstNotebook = "إنشاء دفتر",
    dialogNewNotebookTitle = "دفتر جديد",
    dialogRenameNotebookTitle = "إعادة تسمية الدفتر",
    notebookTitleLabel = "عنوان الدفتر",
    notebookTitlePlaceholder = "مثال: خط عربي، يومياتي، ملاحظات المحاضرة",
    defaultUntitledTitle = "دفتر بدون عنوان",
    writingDirectionLabel = "اتجاه الكتابة",
    directionLtr = "الإنجليزية (يسار لليمين)",
    directionRtl = "العربية (يمين لليسار)",
    cancel = "إلغاء",
    create = "إنشاء",
    save = "حفظ",
    delete = "حذف",
    rename = "إعادة تسمية",
    deleteNotebookConfirmTitle = "حذف الدفتر؟",
    deleteNotebookConfirmBody = { title -> "سيتم حذف \"$title\" وجميع الكلمات المكتوبة بداخله نهائياً." },
    wordsCountLabel = { count ->
        when (count) {
            0 -> "٠ كلمات"
            1 -> "كلمة واحدة"
            2 -> "كلمتان"
            in 3..10 -> "$count كلمات"
            else -> "$count كلمة"
        }
    },
    settingsTitle = "الإعدادات",
    settingsAutoLiftDelay = "مهلة الرفع التلقائي",
    settingsAutoLiftDesc = "المدة بعد رفع القلم قبل انتقال الكلمة إلى سطر الدفتر (تتيح إضافة النقاط والتشكيل).",
    settingsDefaultDirection = "اتجاه الكتابة الافتراضي",
    settingsPaperStyle = "نمط ورق الدفتر",
    settingsLayoutSection = "تنسيق الخط والسطر",
    settingsWordSpacing = "المسافة بين الكلمات",
    settingsLiftedScale = "حجم الكلمة المرفوعة",
    settingsThemeMode = "المظهر",
    settingsLanguage = "لغة التطبيق",
    languageArabic = "العربية",
    languageEnglish = "English",
    paperStyleTitle = { style ->
        when (style) {
            PaperStyle.STANDARD_RULED -> "مسطّر عادي"
            PaperStyle.NARROW_RULED -> "مسطّر ضيق"
            PaperStyle.GRID -> "شبكة مربعات"
            PaperStyle.BLANK_WHITE -> "ورق أبيض فارغ"
            PaperStyle.DARK_PAPER -> "ورق داكن"
        }
    },
    themeModeTitle = { mode ->
        when (mode) {
            ThemeMode.SYSTEM -> "تلقائي"
            ThemeMode.LIGHT -> "فاتح"
            ThemeMode.DARK -> "داكن"
        }
    },
    editorUndo = "تراجع",
    editorRedo = "إعادة",
    editorExport = "تصدير ومشاركة",
    exportPng = "مشاركة كصورة PNG عالية الدقة",
    exportPdf = "مشاركة كمستند PDF",
    editorNewLine = "سطر جديد",
    editorExtraSpace = "مسافة إضافية",
    editorClearPad = "مسح اللوحة",
    editorLiftNow = "رفع الآن",
    editorDeleteWord = "حذف الكلمة",
    editorEditWord = "تعديل الكلمة",
    writingPadHintLtr = "Write a word here… pause to lift",
    writingPadHintRtl = "اكتب الكلمة هنا… توقف قليلاً لترتفع إلى السطر",
    directionBadgeRtl = "عربي • يمين لليسار",
    directionBadgeLtr = "Eng • LTR",
    cdBack = "رجوع",
    cdSettings = "الإعدادات",
    cdMoreOptions = "خيارات إضافية",
    cdToggleView = "تبديل عرض الشبكة أو القائمة",
    cdClearSearch = "مسح البحث",
    cdEditTitle = "تعديل العنوان",
    cdSwitchDirection = "تبديل اتجاه الكتابة",
    cdEmptyIllustration = "رسم توضيحي لدفتر مفتوح وقلم حبر"
)

val EnglishStrings = AppStrings(
    appName = "InkLift",
    splashTagline = "Handwrite freely, word by word",
    libraryTitle = "Notebooks",
    searchNotebooksHint = "Search notebooks by title…",
    newNotebook = "New Notebook",
    emptyLibraryTitle = "Your desk is ready",
    emptyLibrarySubtitle = "Create a notebook and write naturally in the bottom pad—every word lifts cleanly onto the line.",
    emptySearchTitle = "No matching notebooks",
    emptySearchSubtitle = "Try another search phrase or clear your filter.",
    createFirstNotebook = "Create Notebook",
    dialogNewNotebookTitle = "New Notebook",
    dialogRenameNotebookTitle = "Rename Notebook",
    notebookTitleLabel = "Notebook Title",
    notebookTitlePlaceholder = "e.g. Arabic Calligraphy, Daily Journal",
    defaultUntitledTitle = "Untitled Notebook",
    writingDirectionLabel = "Writing Direction",
    directionLtr = "English (LTR)",
    directionRtl = "Arabic (RTL)",
    cancel = "Cancel",
    create = "Create",
    save = "Save",
    delete = "Delete",
    rename = "Rename",
    deleteNotebookConfirmTitle = "Delete notebook?",
    deleteNotebookConfirmBody = { title -> "This will permanently remove \"$title\" and all of its handwritten words." },
    wordsCountLabel = { count -> if (count == 1) "1 word" else "$count words" },
    settingsTitle = "Settings",
    settingsAutoLiftDelay = "Auto-Lift Delay",
    settingsAutoLiftDesc = "Pause after lifting your pen before the word flies to the notebook line.",
    settingsDefaultDirection = "Default Writing Direction",
    settingsPaperStyle = "Notebook Paper Style",
    settingsLayoutSection = "Notebook Typography & Layout",
    settingsWordSpacing = "Word Spacing",
    settingsLiftedScale = "Lifted Word Scale",
    settingsThemeMode = "Appearance",
    settingsLanguage = "App Language",
    languageArabic = "العربية",
    languageEnglish = "English",
    paperStyleTitle = { style -> style.title },
    themeModeTitle = { mode -> mode.title },
    editorUndo = "Undo",
    editorRedo = "Redo",
    editorExport = "Export & Share",
    exportPng = "Share as High-Res PNG",
    exportPdf = "Share as PDF Document",
    editorNewLine = "New Line",
    editorExtraSpace = "Extra Space",
    editorClearPad = "Clear Pad",
    editorLiftNow = "Lift Now",
    editorDeleteWord = "Delete Word",
    editorEditWord = "Edit Word",
    writingPadHintLtr = "Write a word here… pause to lift",
    writingPadHintRtl = "اكتب الكلمة هنا… توقف قليلاً لترتفع إلى السطر",
    directionBadgeRtl = "RTL • عربي",
    directionBadgeLtr = "LTR • Eng",
    cdBack = "Back",
    cdSettings = "Open settings",
    cdMoreOptions = "More options",
    cdToggleView = "Toggle grid or list view",
    cdClearSearch = "Clear search",
    cdEditTitle = "Edit title",
    cdSwitchDirection = "Switch writing direction",
    cdEmptyIllustration = "Open ruled notebook and fountain pen illustration"
)

fun stringsForLanguage(language: AppLanguage): AppStrings = when (language) {
    AppLanguage.ARABIC -> ArabicStrings
    AppLanguage.ENGLISH -> EnglishStrings
}

val LocalAppStrings = staticCompositionLocalOf { ArabicStrings }
