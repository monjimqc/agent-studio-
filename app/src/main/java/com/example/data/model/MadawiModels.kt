package com.example.data.model

enum class EvaluationStage(val labelFa: String, val labelEn: String, val minutes: Int, val description: String) {
    STAGE_30M("۳۰ دقیقه", "30 Minutes", 30, "Top / Opening phase (بررسی نت اولیه و شوک اولیه رایحه)"),
    STAGE_3H("۳ ساعت", "3 Hours", 180, "Heart phase (بررسی نت میانی، هم‌پوشانی لایه‌ها و تعادل)"),
    STAGE_6H("۶ ساعت", "6 Hours", 360, "Drydown phase (بررسی ماندگاری نهایی و اثر پایدار روی پوست/لباس)")
}

data class MadawiFormula(
    val id: String,
    val rankEmoji: String,
    val titleEn: String,
    val titleFa: String,
    val subtitle: String,
    val basePerfume: String,
    val complementaryPerfume: String?,
    val sprayInstruction: String,
    val waitTimeMinutes: String,
    val isControl: Boolean,
    val testSurface: String,
    val characterNote: String
)

object MadawiFormulas {
    val MASTER = MadawiFormula(
        id = "master_control",
        rankEmoji = "🥇",
        titleEn = "MASTER FORMULA",
        titleFa = "امضای اصلی",
        subtitle = "Madawi تنها",
        basePerfume = "Madawi",
        complementaryPerfume = null,
        sprayInstruction = "۲ اسپری پوست + ۱ اسپری لباس",
        waitTimeMinutes = "بدون انتظار (تک‌عطر)",
        isControl = true,
        testSurface = "پوست + لباس",
        characterNote = "این Control است و هیچ فرمول دیگری حق ندارد بدون مقایسه با آن «بهتر» اعلام شود."
    )

    val INTIMATE = MadawiFormula(
        id = "intimate",
        rankEmoji = "🥈",
        titleEn = "INTIMATE",
        titleFa = "نرم و جذاب",
        subtitle = "Clean Musk → Madawi",
        basePerfume = "Clean Musk",
        complementaryPerfume = "Madawi",
        sprayInstruction = "۱ اسپری Musk (صبر ۵–۱۰ دقیقه) سپس ۲ اسپری Madawi",
        waitTimeMinutes = "۵–۱۰ دقیقه",
        isControl = false,
        testSurface = "پوست",
        characterNote = "نرم، لطیف، پودری و جذاب نزدیک پوست؛ نقطه شروع آزمایش نسبت ۱:۲."
    )

    val ELEGANT = MadawiFormula(
        id = "elegant",
        rankEmoji = "🥉",
        titleEn = "ELEGANT",
        titleFa = "خشک، بالغ، رسمی",
        subtitle = "Cedar → Madawi",
        basePerfume = "Cedar Wood",
        complementaryPerfume = "Madawi",
        sprayInstruction = "۱ اسپری Cedar (صبر ۵–۱۰ دقیقه) سپس ۲ اسپری Madawi",
        waitTimeMinutes = "۵–۱۰ دقیقه",
        isControl = false,
        testSurface = "پوست + سرآستین",
        characterNote = "چوبی، رسمی، موقر و عمیق برای موقعیت‌های جدی."
    )

    val FRESH = MadawiFormula(
        id = "fresh",
        rankEmoji = "☀️",
        titleEn = "FRESH",
        titleFa = "روزانه و روشن",
        subtitle = "Bergamot/Citrus → Madawi",
        basePerfume = "Bergamot / Citrus",
        complementaryPerfume = "Madawi",
        sprayInstruction = "۱ اسپری Bergamot (صبر ۵–۱۰ دقیقه) سپس ۲ اسپری Madawi",
        waitTimeMinutes = "۵–۱۰ دقیقه",
        isControl = false,
        testSurface = "پوست + یقه",
        characterNote = "مرکباتی، باطراوت و انرژی‌بخش مناسب روزهای گرم و استفاده روزانه."
    )

    val EXPERIMENTAL = MadawiFormula(
        id = "experimental",
        rankEmoji = "🥥",
        titleEn = "EXPERIMENTAL",
        titleFa = "کرمی / میوه‌ای",
        subtitle = "Madawi White → Madawi",
        basePerfume = "Madawi White",
        complementaryPerfume = "Madawi Original",
        sprayInstruction = "۱ اسپری White (صبر ۵–۱۰ دقیقه) سپس ۲ اسپری Original",
        waitTimeMinutes = "۵–۱۰ دقیقه",
        isControl = false,
        testSurface = "لباس (ابتدا روی لباس آزمایش شود)",
        characterNote = "تجربی کرمی-میوه‌ای؛ تست اولیه روی لباس برای جلوگیری از شیرینی افراطی پوست."
    )

    val allFormulas = listOf(MASTER, INTIMATE, ELEGANT, FRESH, EXPERIMENTAL)
}

data class StageEvaluation(
    val attractiveness: Float = 7f,
    val projection: Float = 7f,
    val longevity: Float = 7f,
    val balance: Float = 7f,
    val luxuryFeel: Float = 7f
) {
    val average: Float
        get() = (attractiveness + projection + longevity + balance + luxuryFeel) / 5f
}

data class FormulaScoreRecord(
    val formulaId: String,
    val stage30m: StageEvaluation = StageEvaluation(),
    val stage3h: StageEvaluation = StageEvaluation(),
    val stage6h: StageEvaluation = StageEvaluation(),
    val timestamp: Long = System.currentTimeMillis()
) {
    val overallScore: Float
        get() = (stage30m.average + stage3h.average + stage6h.average) / 3f
}

data class WinnerEvaluationResult(
    val winningFormula: MadawiFormula,
    val winningScore: Float,
    val controlScore: Float,
    val deltaFromControl: Float,
    val isPureControlWinner: Boolean,
    val summaryReport: String
)

object MadawiEvaluationEngine {
    fun evaluateWinner(records: Map<String, FormulaScoreRecord>): WinnerEvaluationResult? {
        if (records.isEmpty()) return null

        val masterRecord = records[MadawiFormulas.MASTER.id]
        val controlScore = masterRecord?.overallScore ?: 0f

        var bestFormula = MadawiFormulas.MASTER
        var bestScore = controlScore

        for (formula in MadawiFormulas.allFormulas) {
            val rec = records[formula.id] ?: continue
            val score = rec.overallScore
            // Control has strict priority if scores are equal or higher
            if (formula.isControl) {
                if (score >= bestScore) {
                    bestScore = score
                    bestFormula = formula
                }
            } else {
                if (score > bestScore) {
                    bestScore = score
                    bestFormula = formula
                }
            }
        }

        val delta = bestScore - controlScore
        val isPureControl = bestFormula.id == MadawiFormulas.MASTER.id

        val report = if (isPureControl) {
            "🥇 فرمول برنده: Madawi تنها (Master Formula)! طبق اصل بنیادین: «هدف ما قوی‌ترین Madawi نیست؛ بهترین Madawi است». Madawi خالص با نمره ${String.format("%.2f", bestScore)} در تمام مراحل پایدارترین تعادل را ثبت کرد و هیچ نیازی به Layering ندارد."
        } else {
            "🏆 فرمول برنده: ${bestFormula.titleEn} (${bestFormula.subtitle}) با امتیاز ${String.format("%.2f", bestScore)} (+${String.format("%.2f", delta)} بالاتر از Control). این فرمول با موفقیت توانست نقطه مرجع (Madawi خالص) را پشت سر بگذارد."
        }

        return WinnerEvaluationResult(
            winningFormula = bestFormula,
            winningScore = bestScore,
            controlScore = controlScore,
            deltaFromControl = delta,
            isPureControlWinner = isPureControl,
            summaryReport = report
        )
    }
}
