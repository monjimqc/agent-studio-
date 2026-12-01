package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EvaluationStage
import com.example.data.model.MadawiFormula
import com.example.data.model.MadawiFormulas
import com.example.ui.theme.GeminiGold
import com.example.ui.theme.GeminiPurple
import com.example.ui.viewmodel.StudioUiState
import com.example.ui.viewmodel.StudioViewModel

private val PerfumeAmber = Color(0xFFD48B38)
private val PerfumeGold = Color(0xFFE5A93C)
private val PerfumeDarkBg = Color(0xFF1E1711)

@Composable
fun MadawiLabScreen(
    viewModel: StudioViewModel,
    uiState: StudioUiState,
    modifier: Modifier = Modifier
) {
    val selectedFormula = MadawiFormulas.allFormulas.firstOrNull { it.id == uiState.selectedMadawiFormulaId }
        ?: MadawiFormulas.MASTER

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("madawi_lab_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Hero Title & Principle Banner
        item {
            MadawiHeroBanner()
        }

        // 2. Formula Selection Row
        item {
            Text(
                text = "فرمول‌های عملیاتی لایه‌بندی (انتخاب فرمول جهت تست):",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(MadawiFormulas.allFormulas) { formula ->
                    FormulaCardItem(
                        formula = formula,
                        isSelected = formula.id == selectedFormula.id,
                        onSelect = { viewModel.selectMadawiFormula(formula.id) }
                    )
                }
            }
        }

        // 3. Active Selected Formula Specification Card
        item {
            ActiveFormulaDetailCard(
                formula = selectedFormula,
                isTimerRunning = uiState.isLayeringTimerRunning,
                onStartTimer = { viewModel.startLayeringTimer(7) },
                onCancelTimer = { viewModel.cancelLayeringTimer() }
            )
        }

        // 4. Evaluation Stage Selector (30m -> 3h -> 6h)
        item {
            StageSelectorSection(
                selectedStage = uiState.selectedEvaluationStage,
                onSelectStage = { viewModel.selectEvaluationStage(it) }
            )
        }

        // 5. Evaluation Rating Sliders (5 Criteria)
        item {
            CriteriaRatingCard(
                stage = uiState.selectedEvaluationStage,
                attractiveness = uiState.currentAttractiveness,
                projection = uiState.currentProjection,
                longevity = uiState.currentLongevity,
                balance = uiState.currentBalance,
                luxuryFeel = uiState.currentLuxuryFeel,
                onValuesChange = { att, proj, lon, bal, lux ->
                    viewModel.updateCriteriaScores(att, proj, lon, bal, lux)
                },
                onSave = { viewModel.saveStageEvaluation() }
            )
        }

        // 6. Real-time Comparison Board against Master Control
        item {
            ComparisonBoardCard(
                records = uiState.madawiFormulaRecords,
                winnerResult = uiState.madawiWinnerResult
            )
        }

        // 7. Golden Rule Winner Box
        item {
            GoldenRuleWinnerCard(
                winnerResult = uiState.madawiWinnerResult
            )
        }
    }
}

@Composable
fun MadawiHeroBanner() {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, PerfumeGold.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().testTag("madawi_hero_banner")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(PerfumeGold, PerfumeAmber))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "Madawi Lab",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "آزمایشگاه لایه‌بندی Madawi",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MADAWI MASTER FORMULATION PROTOCOL",
                            fontSize = 11.sp,
                            color = PerfumeGold,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Operational quote box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatQuote,
                        contentDescription = "Quote",
                        tint = PerfumeGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "«نسبت ۱:۲ را قانون طلایی علمی نمی‌نامیم؛ آن را نقطه شروع استاندارد آزمایش می‌گیریم، چون شدت هر عطر مکمل متفاوت است. هدف ما قوی‌ترین Madawi نیست؛ بهترین Madawi است. اگر Madawi خالص برنده شد، هیچ layering لازم نیست.»",
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FormulaCardItem(
    formula: MadawiFormula,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Card(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, PerfumeGold) else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(170.dp)
            .testTag("formula_card_${formula.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = formula.rankEmoji, fontSize = 20.sp)
                if (formula.isControl) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PerfumeGold.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "CONTROL",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = PerfumeAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formula.titleEn,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = formula.titleFa,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formula.subtitle,
                fontSize = 11.sp,
                color = PerfumeGold,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ActiveFormulaDetailCard(
    formula: MadawiFormula,
    isTimerRunning: Boolean,
    onStartTimer: () -> Unit,
    onCancelTimer: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (formula.isControl) PerfumeGold else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("active_formula_details")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = formula.rankEmoji, fontSize = 24.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${formula.titleEn} — ${formula.titleFa}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formula.subtitle,
                        fontSize = 12.sp,
                        color = PerfumeGold,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (formula.isControl) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PerfumeGold
                    ) {
                        Text(
                            text = "مبنای مقایسه (CONTROL)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(10.dp))

            // Details rows
            FormulaDetailRow(title = "دستور اسپری:", value = formula.sprayInstruction)
            FormulaDetailRow(title = "سطح آزمایش:", value = formula.testSurface)
            FormulaDetailRow(title = "فاصله لایه‌بندی:", value = formula.waitTimeMinutes)

            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = formula.characterNote,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp)
                )
            }

            // Layering timer
            if (!formula.isControl) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Timer",
                            tint = PerfumeGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTimerRunning) "تایمر لایه‌بندی فعال است" else "مکث ۵ تا ۱۰ دقیقه بین اسپری‌ها",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (isTimerRunning) {
                        OutlinedButton(
                            onClick = onCancelTimer,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("توقف", fontSize = 11.sp)
                        }
                    } else {
                        Button(
                            onClick = onStartTimer,
                            colors = ButtonDefaults.buttonColors(containerColor = PerfumeGold),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("شروع تایمر (۷ دقیقه)", fontSize = 11.sp, color = Color.Black)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FormulaDetailRow(title: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun StageSelectorSection(
    selectedStage: EvaluationStage,
    onSelectStage: (EvaluationStage) -> Unit
) {
    Column {
        Text(
            text = "پروتکل سه‌مرحله‌ای ارزیابی زمانی (از ۱۰ امتیاز):",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EvaluationStage.values().forEach { stage ->
                val isSelected = stage == selectedStage
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectStage(stage) },
                    label = {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                text = stage.labelFa,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = stage.labelEn,
                                fontSize = 10.sp,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stage_chip_${stage.name.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PerfumeGold.copy(alpha = 0.25f),
                        selectedLabelColor = PerfumeAmber
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = selectedStage.description,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
fun CriteriaRatingCard(
    stage: EvaluationStage,
    attractiveness: Float,
    projection: Float,
    longevity: Float,
    balance: Float,
    luxuryFeel: Float,
    onValuesChange: (Float, Float, Float, Float, Float) -> Unit,
    onSave: () -> Unit
) {
    val stageAverage = (attractiveness + projection + longevity + balance + luxuryFeel) / 5f

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("criteria_rating_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "ثبت امتیاز ۵ معیار (${stage.labelFa})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "جذابیت | پخش | ماندگاری | تعادل | حس لوکس",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PerfumeGold.copy(alpha = 0.2f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, PerfumeGold)
                ) {
                    Text(
                        text = "${String.format("%.1f", stageAverage)} / ۱۰",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = PerfumeAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            CriteriaSliderRow(
                labelFa = "۱. جذابیت (Attractiveness)",
                value = attractiveness,
                onValueChange = { onValuesChange(it, projection, longevity, balance, luxuryFeel) }
            )

            CriteriaSliderRow(
                labelFa = "۲. پخش بو (Projection / Sillage)",
                value = projection,
                onValueChange = { onValuesChange(attractiveness, it, longevity, balance, luxuryFeel) }
            )

            CriteriaSliderRow(
                labelFa = "۳. ماندگاری (Longevity)",
                value = longevity,
                onValueChange = { onValuesChange(attractiveness, projection, it, balance, luxuryFeel) }
            )

            CriteriaSliderRow(
                labelFa = "۴. تعادل (Balance)",
                value = balance,
                onValueChange = { onValuesChange(attractiveness, projection, longevity, it, luxuryFeel) }
            )

            CriteriaSliderRow(
                labelFa = "۵. حس لوکس (Luxury Feel)",
                value = luxuryFeel,
                onValueChange = { onValuesChange(attractiveness, projection, longevity, balance, it) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = PerfumeGold),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("save_stage_evaluation_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = "Save",
                    tint = Color.Black,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ثبت ارزیابی مرحله ${stage.labelFa} (میانگین: ${String.format("%.1f", stageAverage)})",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun CriteriaSliderRow(
    labelFa: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = labelFa, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                text = "${String.format("%.1f", value)} / ۱۰",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = PerfumeAmber
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 1f..10f,
            steps = 17, // 0.5 steps
            colors = SliderDefaults.colors(
                thumbColor = PerfumeGold,
                activeTrackColor = PerfumeGold,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ComparisonBoardCard(
    records: Map<String, com.example.data.model.FormulaScoreRecord>,
    winnerResult: com.example.data.model.WinnerEvaluationResult?
) {
    val masterScore = records[MadawiFormulas.MASTER.id]?.overallScore ?: 0f

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("comparison_board_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Scoreboard",
                        tint = PerfumeGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "جدول مقایسه نهایی با Control Baseline",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            MadawiFormulas.allFormulas.forEach { formula ->
                val rec = records[formula.id]
                val score = rec?.overallScore ?: 0f
                val hasTested = rec != null

                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = formula.rankEmoji, fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${formula.titleEn} (${formula.titleFa})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (hasTested) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${String.format("%.2f", score)} / ۱۰",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (!formula.isControl && masterScore > 0f) {
                                    val delta = score - masterScore
                                    val deltaColor = if (delta > 0) Color(0xFF2E7D32) else if (delta < 0) Color(0xFFC62828) else Color.Gray
                                    val prefix = if (delta > 0) "+" else ""
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "($prefix${String.format("%.2f", delta)})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = deltaColor
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "هنوز ارزیابی نشده",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (score / 10f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (formula.isControl) PerfumeGold else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun GoldenRuleWinnerCard(
    winnerResult: com.example.data.model.WinnerEvaluationResult?
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (winnerResult?.isPureControlWinner == true) PerfumeGold.copy(alpha = 0.15f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
        border = androidx.compose.foundation.BorderStroke(1.dp, PerfumeGold),
        modifier = Modifier.fillMaxWidth().testTag("golden_rule_winner_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Result",
                    tint = PerfumeGold,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "نتیجه پروتکل انتخاب و اصل بنیادین",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (winnerResult != null) {
                Text(
                    text = winnerResult.summaryReport,
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Text(
                    text = "هنوز داده‌های کافی ثبت نشده است. برای تعیین فرمول شخصی، لطفاً هر ۵ فرمول را در شرایط مشابه امتحان کرده و در ۳ مقطع زمانی (۳۰ دقیقه، ۳ ساعت، ۶ ساعت) امتیاز دهید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = DividerDefaults.color.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "📌 قاعده حرفه‌ای: هیچ فرمولی حق ندارد بدون مقایسه با Control (Madawi تنها) «بهتر» اعلام شود. اگر Madawi خالص بیشترین میانگین را کسب کند، عدم لایه‌بندی اصولی‌ترین انتخاب است.",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = PerfumeAmber
            )
        }
    }
}
