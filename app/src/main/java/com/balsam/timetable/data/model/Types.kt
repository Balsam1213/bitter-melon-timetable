package com.balsam.timetable.data.model

enum class WeekPattern(val label: String) {
    EVERY("每周"), ODD("单周"), EVEN("双周");

    companion object {
        fun from(s: String?): WeekPattern = entries.firstOrNull { it.name == s } ?: EVERY
    }
}

enum class ReminderMode(val label: String) {
    GLOBAL("跟随全局"), OFF("关闭");

    companion object {
        // 旧库里可能存有已废弃的 NOTIFICATION（与 GLOBAL 行为等价），统一回落 GLOBAL
        fun from(s: String?): ReminderMode = entries.firstOrNull { it.name == s } ?: GLOBAL
    }
}

/** 课表字号档位（sp 本身跟随系统缩放，这是应用内额外放大） */
enum class TextScale(val label: String) {
    SMALL("小"), STANDARD("标准"), LARGE("大");

    companion object {
        fun from(s: String?): TextScale = entries.firstOrNull { it.name == s } ?: STANDARD
    }
}

/** 预设应用主题（默认兰紫；不做任意取色）。档位名统一两字，保证设置页 chips 排版均衡 */
enum class ColorTheme(val label: String) {
    PURPLE("兰紫"), BLUE("靛蓝"), GREEN("松绿"), PINK("玫粉"), RED("朱红");

    companion object {
        fun from(s: String?): ColorTheme = entries.firstOrNull { it.name == s } ?: PURPLE
    }
}

/** 首页视图模式：今日视图（时间轴 + 倒计时）默认，可切回完整周课表 */
enum class HomeViewMode {
    TODAY, WEEK;

    companion object {
        fun from(s: String?): HomeViewMode = entries.firstOrNull { it.name == s } ?: TODAY
    }
}

enum class Appearance(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun from(stored: String?): Appearance = entries.firstOrNull { it.name == stored } ?: SYSTEM
    }
}

val DAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

object CourseColors {
    /** 高区分度配色：色相间隔大，无相近色，明度饱和度统一 */
    val PALETTE = listOf(
        0xFF4E6EF2, // 蓝
        0xFFE05571, // 红
        0xFF2FA8A0, // 青
        0xFFEE8C3A, // 橙
        0xFF9C6BF5, // 紫
        0xFF54A648, // 绿
        0xFFD45BA2, // 品红
        0xFFE8B93B, // 黄
        0xFF9A6B53, // 棕
        0xFF64748B, // 石板灰
    )

    fun pick(index: Int): Long = PALETTE[index.mod(PALETTE.size)]
}

data class AppSettings(
    val reminderEnabled: Boolean = true,
    val leadMinutes: Int = 15,
    val showWeekend: Boolean = true,
    val holidaySkipEnabled: Boolean = true,
    val textScale: TextScale = TextScale.STANDARD,
    val compactGrid: Boolean = false,
    val colorTheme: ColorTheme = ColorTheme.PURPLE,
    val autoBackupEnabled: Boolean = true,
    val homeViewMode: HomeViewMode = HomeViewMode.TODAY,
    /** 自动检查更新；默认关（联网由你主动触发，开启后才有每日一次匿名检查） */
    val updateAutoCheck: Boolean = false,
    val appearance: Appearance = Appearance.SYSTEM,
)
