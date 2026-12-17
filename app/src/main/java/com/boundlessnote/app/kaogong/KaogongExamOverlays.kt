package com.boundlessnote.app.kaogong

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.boundlessnote.app.engine.LassoSelection
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.RulerState
import com.boundlessnote.app.model.Stroke
import com.boundlessnote.app.model.TapeStroke
import com.boundlessnote.app.model.ViewportState
import com.boundlessnote.app.model.WorldRect
import com.boundlessnote.app.ui.canvas.CanvasCallbacks
import com.boundlessnote.app.ui.canvas.InfiniteCanvasView
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import com.boundlessnote.app.ui.theme.liquidBounceClickable
import com.boundlessnote.app.viewmodel.AppUiState
import com.boundlessnote.app.viewmodel.AppViewModel
import com.boundlessnote.app.viewmodel.ViewportCommand
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Compact floating exam bar docked neatly under the editor top bar when solving a real exam paper.
 * Gives instant access to Timer, Show/Hide Answers, Shenlun Split-Screen Answer Sheet, Answer Sheet Drawer, and Grading.
 */
@Composable
fun ExamControlRibbon(
    viewModel: AppViewModel,
    state: AppUiState,
    isDark: Boolean,
    isPhone: Boolean,
    modifier: Modifier = Modifier
) {
    val meta = state.activeExamMeta ?: return
    val detail = state.activeExamDetail
    val attempt = state.activeExamAttempt ?: return

    val fg = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val accent = subjectAccentColor(meta.subject)

    val timerText = remember(attempt.elapsedSeconds, state.examCountdownMode, meta.recommendedMinutes) {
        if (state.examCountdownMode) {
            val totalSec = meta.recommendedMinutes * 60L
            val rem = (totalSec - attempt.elapsedSeconds).coerceAtLeast(0L)
            "剩 ${KaogongScoringEngine.formatDuration(rem)}"
        } else {
            KaogongScoringEngine.formatDuration(attempt.elapsedSeconds)
        }
    }

    val scorePillLabel = remember(meta, detail, attempt) {
        if (detail == null) {
            "答题卡"
        } else if (!meta.isSubjective) {
            val eval = KaogongScoringEngine.evaluateObjective(detail, attempt)
            if (attempt.submitted || attempt.answersVisible) {
                "${eval.scaledScore}分 · ${eval.correctCount}/${eval.totalQuestions}"
            } else {
                "答题卡 ${eval.answeredCount}/${eval.totalQuestions}"
            }
        } else {
            val eval = KaogongScoringEngine.evaluateSubjective(detail, attempt)
            if (eval.gradedTaskCount > 0) {
                "打分 ${eval.scoredTotal}/${eval.totalMaxScore.toInt()}"
            } else {
                "答案与打分 (${eval.totalTasks}题)"
            }
        }
    }

    GlassPillSurface(
        darkSurface = isDark,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Subject badge
            Surface(color = accent.copy(alpha = 0.16f), shape = RoundedCornerShape(10.dp)) {
                Text(
                    "${meta.year} ${meta.subject}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Timer capsule (tap pause/resume, tap clock icon to switch count-up/countdown)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isDark) Color(0x1EFFFFFF) else Color(0x100F172A))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.Timer,
                    contentDescription = "切换正/倒计时",
                    tint = if (state.examCountdownMode) Color(0xFFD97706) else subFg,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable { viewModel.toggleExamCountdownMode() }
                )
                Text(
                    timerText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    modifier = Modifier.clickable { viewModel.toggleExamTimer() }
                )
                Icon(
                    imageVector = if (state.examTimerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "暂停/继续计时",
                    tint = BoundlessColors.StarSeaBlue,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable { viewModel.toggleExamTimer() }
                )
            }

            // Prominent Show / Hide Answers Toggle
            val ansVis = attempt.answersVisible
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (ansVis) Color(0xFF059669) else if (isDark) Color(0x22FFFFFF) else Color(0x140F172A))
                    .liquidBounceClickable(pressedScale = 0.95f) { viewModel.toggleExamAnswersVisible() }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (ansVis) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = "显隐答案",
                    tint = if (ansVis) Color.White else fg,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (ansVis) "答案已显示" else "隐藏答案",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ansVis) Color.White else fg
                )
            }

            // Subjective papers: 3-way Shenlun Answer Sheet workspace toggle (Paper / Split Sheet / Full Sheet)
            if (meta.isSubjective && state.activeShenlunSheetDoc != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDark) Color(0x1EFFFFFF) else Color(0x12DC2626))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShenlunWorkspaceMode.entries.forEach { mode ->
                        if (isPhone && mode == ShenlunWorkspaceMode.SPLIT) return@forEach
                        val selected = state.shenlunWorkspaceMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Color(0xFFDC2626) else Color.Transparent)
                                .clickable { viewModel.setShenlunWorkspaceMode(mode) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                mode.displayName,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
                            )
                        }
                    }
                }
            }

            // Answer Sheet / Explanations Drawer Toggle
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (state.examPanelOpen) BoundlessColors.StarSeaBlue else BoundlessColors.StarSeaBlue.copy(alpha = 0.14f))
                    .liquidBounceClickable(pressedScale = 0.95f) { viewModel.toggleExamPanel() }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.Assessment,
                    contentDescription = "答题卡与解析",
                    tint = if (state.examPanelOpen) Color.White else BoundlessColors.StarSeaBlue,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    scorePillLabel,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.examPanelOpen) Color.White else BoundlessColors.StarSeaBlue
                )
            }

            // Submit & Grade Button
            if (!attempt.submitted) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2563EB))
                        .liquidBounceClickable(pressedScale = 0.95f) { viewModel.submitExamAndGrade() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.DoneAll, contentDescription = "交卷打分", tint = Color.White, modifier = Modifier.size(15.dp))
                    Text("交卷打分", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/**
 * Right-side docked Answer Sheet, Explanation Viewer & Scoring Drawer for active exam papers.
 */
@Composable
fun KaogongExamDrawer(
    viewModel: AppViewModel,
    state: AppUiState,
    isDark: Boolean,
    isPhone: Boolean,
    modifier: Modifier = Modifier
) {
    val meta = state.activeExamMeta ?: return
    val detail = state.activeExamDetail ?: return
    val attempt = state.activeExamAttempt ?: return

    var showResetDialog by remember { mutableStateOf(false) }

    val fg = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val dividerColor = if (isDark) Color(0x26FFFFFF) else Color(0x180F172A)

    GlassPillSurface(
        darkSurface = isDark,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 16.dp,
        tintBoost = 1.06f,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Drawer Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (meta.isSubjective) "申论参考答案与自评打分" else "答题卡 · 精析 · 打分",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = fg
                    )
                    Text(
                        "当前第 ${state.currentPagedPageIndex + 1}/${meta.pageCount} 页" +
                            if (meta.estimatedAnswer) " · 推定参考答案" else "",
                        fontSize = 11.sp,
                        color = subFg
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = { viewModel.toggleExamAnswersVisible() }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (attempt.answersVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "显隐答案",
                            tint = if (attempt.answersVisible) Color(0xFF059669) else subFg,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { showResetDialog = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重置作答", tint = subFg, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { viewModel.toggleExamPanel(false) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "收起", tint = subFg, modifier = Modifier.size(18.dp))
                    }
                }
            }
            HorizontalDivider(color = dividerColor)

            if (!meta.isSubjective) {
                ObjectiveExamDrawerBody(
                    viewModel = viewModel,
                    state = state,
                    meta = meta,
                    detail = detail,
                    attempt = attempt,
                    isDark = isDark
                )
            } else {
                SubjectiveExamDrawerBody(
                    viewModel = viewModel,
                    state = state,
                    meta = meta,
                    detail = detail,
                    attempt = attempt,
                    isDark = isDark
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("重置本次作答", fontWeight = FontWeight.SemiBold) },
            text = { Text("你可以只清空答题选项、打分与计时（保留试卷上的手写涂画），或同时清空卷面全部笔迹。") },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("取消") }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        viewModel.resetExamAttempt(clearCanvas = false)
                        showResetDialog = false
                    }) { Text("仅重置答案") }
                    Button(
                        onClick = {
                            viewModel.resetExamAttempt(clearCanvas = true)
                            showResetDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                    ) { Text("全清空重做") }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.ObjectiveExamDrawerBody(
    viewModel: AppViewModel,
    state: AppUiState,
    meta: ExamPaperMeta,
    detail: ExamPaperDetail,
    attempt: ExamAttemptRecord,
    isDark: Boolean
) {
    var activeSubTab by remember { mutableIntStateOf(0) } // 0=本页题目, 1=全卷答题卡, 2=成绩与错题
    val fg = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val dividerColor = if (isDark) Color(0x22FFFFFF) else Color(0x160F172A)

    val eval = remember(detail, attempt) {
        KaogongScoringEngine.evaluateObjective(detail, attempt)
    }

    val currentPageQuestions = remember(detail, state.currentPagedPageIndex) {
        val exact = detail.questions.filter { it.pageOffset == state.currentPagedPageIndex }
        if (exact.isNotEmpty()) exact else detail.questions.take(10)
    }

    // Sub-tabs
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            "本页 (${currentPageQuestions.size})",
            "全卷 (${eval.answeredCount}/${eval.totalQuestions})",
            "打分/错题"
        ).forEachIndexed { idx, label ->
            val sel = activeSubTab == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) BoundlessColors.StarSeaBlue else if (isDark) Color(0x1AFFFFFF) else Color(0x100F172A))
                    .clickable { activeSubTab = idx }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 11.5.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel) Color.White else fg,
                    maxLines = 1
                )
            }
        }
    }

    when (activeSubTab) {
        0 -> {
            // Current Page Questions: tap A/B/C/D, manual ✓/✗, peek answer & explanation
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(currentPageQuestions, key = { it.num }) { q ->
                    ObjectiveQuestionItemCard(
                        q = q,
                        attempt = attempt,
                        isDark = isDark,
                        onSelectOption = { opt -> viewModel.selectObjectiveOption(q.num, opt, q.type == "MULTI") },
                        onSetManualGrade = { ok -> viewModel.setManualQuestionGrade(q.num, ok) },
                        onToggleReveal = { viewModel.toggleRevealSingleQuestion(q.num) },
                        onToggleFlag = { viewModel.toggleFlagQuestion(q.num) },
                        onPinExplanation = {
                            val title = "第 ${q.num} 题解析（答案：${q.answer}）"
                            viewModel.pinExplanationStickyToCanvas(title, q.explanation.ifBlank { q.stemPreview })
                        }
                    )
                }
            }
        }

        1 -> {
            // Full Answer Grid
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Full score quick selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("卷面满分折算：", fontSize = 12.sp, color = subFg)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(100f, 150f).forEach { fs ->
                            val sel = attempt.customFullScore.roundToInt() == fs.roundToInt()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) BoundlessColors.StarSeaBlue else Color(0x160F172A))
                                    .clickable { viewModel.setExamFullScore(fs) }
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text("${fs.toInt()}分", fontSize = 11.sp, color = if (sel) Color.White else fg, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    detail.questions.forEach { q ->
                        val grade = KaogongScoringEngine.gradeQuestion(q, attempt)
                        val showGrade = attempt.answersVisible || attempt.submitted || (q.num in attempt.revealedQuestionNums)
                        val isCurrentPage = q.pageOffset == state.currentPagedPageIndex
                        val isFlagged = q.num in attempt.flaggedQuestions
                        val bg = when {
                            showGrade && grade == QuestionGradeState.CORRECT -> Color(0xFF059669)
                            showGrade && grade == QuestionGradeState.WRONG -> Color(0xFFDC2626)
                            grade != QuestionGradeState.UNANSWERED -> BoundlessColors.StarSeaBlue
                            isFlagged -> Color(0xFFD97706)
                            else -> if (isDark) Color(0x1FFFFFFF) else Color(0x120F172A)
                        }
                        val txtColor = if (grade != QuestionGradeState.UNANSWERED || isFlagged) Color.White else fg
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg)
                                .border(
                                    width = if (isCurrentPage) 2.dp else 0.5.dp,
                                    color = if (isCurrentPage) Color(0xFFF59E0B) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    viewModel.goToPagedPage(q.pageOffset)
                                    activeSubTab = 0
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${q.num}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = txtColor)
                                val ansLbl = attempt.objectiveAnswers[q.num].orEmpty()
                                if (ansLbl.isNotBlank()) {
                                    Text(ansLbl.take(4), fontSize = 9.sp, color = txtColor.copy(alpha = 0.92f))
                                }
                            }
                        }
                    }
                }
            }
        }

        else -> {
            // Score & Module Analysis & Wrong Questions
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = BoundlessColors.StarSeaBlue.copy(alpha = if (isDark) 0.22f else 0.10f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${eval.scaledScore} / ${eval.fullScore.toInt()} 分",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = BoundlessColors.StarSeaBlue
                        )
                        Text(
                            "正确率 ${"%.1f".format(eval.scorePercent)}% · 对 ${eval.correctCount} · 错 ${eval.wrongCount} · 未答 ${eval.unansweredCount}",
                            fontSize = 12.sp,
                            color = fg
                        )
                        Text(
                            "用时 ${KaogongScoringEngine.formatDuration(attempt.elapsedSeconds)}",
                            fontSize = 11.sp,
                            color = subFg
                        )
                    }
                }

                // Per-module accuracy breakdown
                Text("各模块正确率", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = fg)
                eval.sectionStats.forEach { stat ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stat.section, fontSize = 12.sp, color = fg, fontWeight = FontWeight.Medium)
                            Text(
                                "${stat.correct}/${stat.total} (${"%.0f".format(stat.accuracyPercent)}%)",
                                fontSize = 11.5.sp,
                                color = subFg
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (stat.accuracyPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (stat.accuracyPercent >= 70f) Color(0xFF059669) else Color(0xFF2563EB),
                            trackColor = if (isDark) Color(0x24FFFFFF) else Color(0x160F172A)
                        )
                    }
                }

                HorizontalDivider(color = dividerColor)
                Text("本卷错题直达（${eval.wrongQuestionNums.size} 题）", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFDC2626))
                if (eval.wrongQuestionNums.isEmpty()) {
                    Text("目前还没有错题，交卷或在题卡中作答/自评后会自动归集错题。", fontSize = 12.sp, color = subFg)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        eval.wrongQuestionNums.forEach { qNum ->
                            val q = detail.questions.firstOrNull { it.num == qNum }
                            Surface(
                                color = Color(0x1ADC2626),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0x44DC2626)),
                                modifier = Modifier.clickable {
                                    if (q != null) {
                                        viewModel.goToPagedPage(q.pageOffset)
                                        activeSubTab = 0
                                    }
                                }
                            ) {
                                Text(
                                    "第${qNum}题",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFDC2626),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom quick submit bar
    HorizontalDivider(color = dividerColor)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { viewModel.toggleExamAnswersVisible() },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(if (attempt.answersVisible) "隐藏答案" else "显示答案", fontSize = 12.sp)
        }
        Button(
            onClick = {
                viewModel.submitExamAndGrade()
                activeSubTab = 2
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(if (attempt.submitted) "查看成绩单" else "交卷并打分", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ObjectiveQuestionItemCard(
    q: ObjectiveQuestion,
    attempt: ExamAttemptRecord,
    isDark: Boolean,
    onSelectOption: (String) -> Unit,
    onSetManualGrade: (Boolean?) -> Unit,
    onToggleReveal: () -> Unit,
    onToggleFlag: () -> Unit,
    onPinExplanation: () -> Unit
) {
    val fg = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val userAns = KaogongScoringEngine.normalizeChoiceAnswer(attempt.objectiveAnswers[q.num].orEmpty())
    val keyAns = KaogongScoringEngine.normalizeChoiceAnswer(q.answer)
    val revealed = attempt.answersVisible || attempt.submitted || (q.num in attempt.revealedQuestionNums)
    val grade = KaogongScoringEngine.gradeQuestion(q, attempt)
    val isFlagged = q.num in attempt.flaggedQuestions

    val cardBg = if (isDark) Color(0x18FFFFFF) else Color(0xB8FFFFFF)
    val cardBorder = when {
        revealed && grade == QuestionGradeState.CORRECT -> Color(0x66059669)
        revealed && grade == QuestionGradeState.WRONG -> Color(0x77DC2626)
        else -> if (isDark) Color(0x22FFFFFF) else Color(0x180F172A)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Row 1: Q# + section + flag + single-question peek eye
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Text("第 ${q.num} 题", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg)
                if (q.section.isNotBlank()) {
                    Text(q.section, fontSize = 10.5.sp, color = subFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (q.type == "MULTI") {
                    Surface(color = Color(0x227C3AED), shape = RoundedCornerShape(6.dp)) {
                        Text("多选", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C3AED), modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Flag,
                    contentDescription = "标记存疑",
                    tint = if (isFlagged) Color(0xFFD97706) else subFg.copy(alpha = 0.5f),
                    modifier = Modifier.size(16.dp).clickable(onClick = onToggleFlag)
                )
                Icon(
                    if (revealed) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = "显示/隐藏本题答案",
                    tint = if (revealed) Color(0xFF059669) else subFg,
                    modifier = Modifier.size(16.dp).clickable(onClick = onToggleReveal)
                )
            }
        }

        if (q.stemPreview.isNotBlank()) {
            Text(q.stemPreview, fontSize = 11.5.sp, color = subFg, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        // Option pills (A/B/C/D or 对/错)
        val options = if (q.type == "JUDGE") listOf("对", "错") else listOf("A", "B", "C", "D")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { opt ->
                val isSelected = if (q.type == "MULTI") opt in userAns else userAns == opt
                val isKeyOpt = if (q.type == "MULTI") opt in keyAns else keyAns == opt
                val bg = when {
                    revealed && isKeyOpt -> Color(0xFF059669)
                    revealed && isSelected && !isKeyOpt -> Color(0xFFDC2626)
                    isSelected -> BoundlessColors.StarSeaBlue
                    else -> if (isDark) Color(0x1EFFFFFF) else Color(0x100F172A)
                }
                val txt = if (isSelected || (revealed && isKeyOpt)) Color.White else fg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(bg)
                        .clickable { onSelectOption(opt) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(opt, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = txt)
                }
            }
        }

        // Answer + Manual Self-Grade + Full Explanation (ONLY shown when revealed!)
        if (revealed) {
            val manualGrade = attempt.manualGrades[q.num]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (keyAns.isNotBlank()) "标准答案：$keyAns" else "暂无标准答案",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF059669)
                )
                // Manual ✓ / ✗ buttons for pure-handwriting users who circle on canvas
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (manualGrade == true) Color(0xFF059669) else Color(0x18059669))
                            .clickable { onSetManualGrade(true) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text("记对 ✓", fontSize = 10.5.sp, color = if (manualGrade == true) Color.White else Color(0xFF059669), fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (manualGrade == false) Color(0xFFDC2626) else Color(0x18DC2626))
                            .clickable { onSetManualGrade(false) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text("记错 ✗", fontSize = 10.5.sp, color = if (manualGrade == false) Color.White else Color(0xFFDC2626), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (q.explanation.isNotBlank()) {
                Surface(
                    color = if (isDark) Color(0x16FFFFFF) else Color(0x0A0F172A),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(q.explanation, fontSize = 12.sp, color = fg, lineHeight = 18.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(
                                "📌 贴解析便利贴到本页",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BoundlessColors.StarSeaBlue,
                                modifier = Modifier.clickable(onClick = onPinExplanation)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SubjectiveExamDrawerBody(
    viewModel: AppViewModel,
    state: AppUiState,
    meta: ExamPaperMeta,
    detail: ExamPaperDetail,
    attempt: ExamAttemptRecord,
    isDark: Boolean
) {
    val fg = if (isDark) Color(0xFFEAECEF) else BoundlessColors.InkPrimary
    val subFg = if (isDark) Color(0xFF9CA3AF) else BoundlessColors.InkSecondary
    val dividerColor = if (isDark) Color(0x22FFFFFF) else Color(0x160F172A)

    val eval = remember(detail, attempt) {
        KaogongScoringEngine.evaluateSubjective(detail, attempt)
    }
    val sheetSpec = remember(detail.subjectiveTasks) {
        KaogongScoringEngine.buildShenlunSheetSpec(detail.subjectiveTasks, charsPerPage = 500)
    }

    // Top summary bar
    Surface(
        color = Color(0xFFDC2626).copy(alpha = if (isDark) 0.22f else 0.10f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("申论自评总分", fontSize = 11.5.sp, color = subFg)
                Text(
                    "${eval.scoredTotal} / ${eval.totalMaxScore.toInt()} 分",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFDC2626)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("已打分 ${eval.gradedTaskCount}/${eval.totalTasks} 题", fontSize = 11.5.sp, color = fg, fontWeight = FontWeight.Medium)
                Text("用时 ${KaogongScoringEngine.formatDuration(attempt.elapsedSeconds)}", fontSize = 11.sp, color = subFg)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(detail.subjectiveTasks, key = { it.num }) { task ->
            val revealed = attempt.answersVisible || attempt.submitted || (task.num in attempt.revealedQuestionNums)
            val curScore = attempt.subjectiveScores[task.num] ?: 0f
            val checkedSet = attempt.subjectiveCheckedPoints[task.num] ?: emptySet()
            val rubricBullets = remember(task.scoringPoints) {
                KaogongScoringEngine.parseRubricBullets(task.scoringPoints)
            }
            val sheetStartPage = sheetSpec.taskStartPages[task.num] ?: 0

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDark) Color(0x18FFFFFF) else Color(0xB8FFFFFF))
                    .border(1.dp, if (isDark) Color(0x22FFFFFF) else Color(0x180F172A), RoundedCornerShape(14.dp))
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(task.label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = fg)
                        Surface(color = Color(0x1ADC2626), shape = RoundedCornerShape(7.dp)) {
                            Text(
                                "${task.maxScore.toInt()}分",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFDC2626),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (task.wordLimit.isNotBlank()) {
                            Text(task.wordLimit, fontSize = 11.sp, color = subFg)
                        }
                    }
                    Icon(
                        if (revealed) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = "显隐本题参考答案",
                        tint = if (revealed) Color(0xFF059669) else subFg,
                        modifier = Modifier.size(18.dp).clickable { viewModel.toggleRevealSingleQuestion(task.num) }
                    )
                }

                if (task.prompt.isNotBlank()) {
                    Text(task.prompt, fontSize = 12.sp, color = subFg, lineHeight = 17.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }

                // Quick Jump to Question Prompt Page & Shenlun Grid Page
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.goToPagedPage(task.promptPageOffset) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("跳到题面页", fontSize = 11.sp)
                    }
                    if (state.activeShenlunSheetDoc != null) {
                        Button(
                            onClick = {
                                if (state.shenlunWorkspaceMode == ShenlunWorkspaceMode.PAPER_ONLY) {
                                    viewModel.setShenlunWorkspaceMode(ShenlunWorkspaceMode.SPLIT)
                                }
                                viewModel.jumpShenlunSheetToPage(sheetStartPage)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("写本题答题卡", fontSize = 11.sp)
                        }
                    }
                }

                // Reference answer & checkable scoring points (ONLY shown when revealed!)
                if (revealed) {
                    if (task.referenceAnswer.isNotBlank()) {
                        Surface(
                            color = if (isDark) Color(0x16FFFFFF) else Color(0x0A059669),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("参考答案", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                Text(task.referenceAnswer, fontSize = 12.sp, color = fg, lineHeight = 18.5.sp)
                            }
                        }
                    }

                    if (rubricBullets.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("评分要点（勾选命中的采分点）", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                            rubricBullets.forEachIndexed { bIdx, bullet ->
                                val hit = bIdx in checkedSet
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (hit) Color(0x1E059669) else Color.Transparent)
                                        .clickable { viewModel.toggleSubjectiveRubricPoint(task.num, bIdx) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(16.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (hit) Color(0xFF059669) else Color.Transparent)
                                            .border(1.2.dp, if (hit) Color(0xFF059669) else subFg, RoundedCornerShape(4.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (hit) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                    Text(bullet, fontSize = 11.5.sp, color = fg, lineHeight = 17.sp, modifier = Modifier.weight(1f))
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text(
                                    "📌 将本题要点贴成便利贴",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BoundlessColors.StarSeaBlue,
                                    modifier = Modifier.clickable {
                                        viewModel.pinExplanationStickyToCanvas("${task.label} 采分要点", task.scoringPoints.ifBlank { task.referenceAnswer })
                                    }
                                )
                            }
                        }
                    }

                    // Interactive Task Self-Scoring Slider & Stepper
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("本题打分：$curScore / ${task.maxScore.toInt()} 分", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(-1f to "-1", -0.5f to "-0.5", 0.5f to "+0.5", 1f to "+1").forEach { (delta, lbl) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isDark) Color(0x22FFFFFF) else Color(0x140F172A))
                                            .clickable { viewModel.setSubjectiveTaskScore(task.num, curScore + delta, task.maxScore) }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(lbl, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = fg)
                                    }
                                }
                            }
                        }
                        Slider(
                            value = curScore.coerceIn(0f, max(1f, task.maxScore)),
                            onValueChange = { v -> viewModel.setSubjectiveTaskScore(task.num, v, task.maxScore) },
                            valueRange = 0f..max(1f, task.maxScore),
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFDC2626),
                                activeTrackColor = Color(0xFFDC2626)
                            ),
                            modifier = Modifier.height(26.dp)
                        )
                    }
                } else {
                    Text(
                        "参考答案与评分要点已隐藏 · 点击右上角小眼睛查看本题答案，或顶部「显示答案」全部展开",
                        fontSize = 11.5.sp,
                        color = subFg
                    )
                }
            }
        }
    }

    HorizontalDivider(color = dividerColor)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { viewModel.toggleExamAnswersVisible() },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(if (attempt.answersVisible) "隐藏答案" else "显示全部答案", fontSize = 12.sp)
        }
        Button(
            onClick = { viewModel.submitExamAndGrade() },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            modifier = Modifier.weight(1f)
        ) {
            Text("完成自评打分", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Embedded Split-Screen / Full-Screen Shenlun Standard Grid Answer Sheet pane.
 * Uses BoundlessNote's exact InfiniteCanvasView engine and shares the active pen/eraser/palm-rejection settings.
 */
@Composable
fun SplitShenlunSheetPane(
    viewModel: AppViewModel,
    state: AppUiState,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val sheetDoc = state.activeShenlunSheetDoc ?: return
    val detail = state.activeExamDetail
    val sheetSpec = remember(detail?.subjectiveTasks) {
        KaogongScoringEngine.buildShenlunSheetSpec(detail?.subjectiveTasks.orEmpty(), charsPerPage = 500)
    }

    var sheetCanvasRef by remember { mutableStateOf<InfiniteCanvasView?>(null) }

    LaunchedEffect(state.shenlunSheetViewportCommand) {
        val cmd = state.shenlunSheetViewportCommand ?: return@LaunchedEffect
        val cv = sheetCanvasRef
        if (cv != null) {
            when (cmd) {
                is ViewportCommand.GoToPage -> cv.animateToPage(cmd.pageIndex)
                is ViewportCommand.FitPageWidth -> cv.animateFitPageWidth(cmd.pageIndex)
                else -> cv.animateResetZoom100()
            }
        }
        viewModel.consumeShenlunSheetViewportCommand()
    }

    val sheetCallbacks = remember(viewModel) {
        object : CanvasCallbacks {
            override fun onCommitStroke(stroke: Stroke) = viewModel.commitShenlunSheetStroke(stroke)
            override fun onCommitTape(tape: TapeStroke) = Unit
            override fun onToggleTapeReveal(tapeId: String) = Unit
            override fun onReplaceTapes(tapes: List<TapeStroke>) = Unit
            override fun onRecordUndoCheckpoint() = viewModel.recordShenlunSheetUndoCheckpoint()
            override fun onReplaceStrokes(newStrokes: List<Stroke>) = viewModel.replaceShenlunSheetStrokes(newStrokes)
            override fun onViewportChanged(viewport: ViewportState) = viewModel.onShenlunSheetViewportChanged(viewport)
            override fun onRulerChanged(ruler: RulerState) = Unit
            override fun onZoomBoxMoved(newOriginX: Float, newOriginY: Float) = Unit
            override fun onTwoFingerUndo() = viewModel.undoShenlunSheet()
            override fun onThreeFingerRedo() = viewModel.redoShenlunSheet()
            override fun onStylusBarrelToggle() = viewModel.toggleStylusBarrelPenEraser()
            override fun onLassoSelected(selection: LassoSelection) = Unit
            override fun onLassoTranslateLive(dx: Float, dy: Float) = Unit
            override fun onLassoScaleAtPivot(scaleFactor: Float, pivotX: Float, pivotY: Float) = Unit
            override fun onNodeSelected(nodeId: String?) = Unit
            override fun onNodeMoveLive(nodeId: String, dx: Float, dy: Float) = Unit
            override fun onNodeResizeLive(nodeId: String, x: Float, y: Float, width: Float, height: Float) = Unit
            override fun onCropRectChanged(rect: WorldRect) = Unit
            override fun onJumpToLinkedFrame(frameId: String) = Unit
            override fun onTextBoxDoubleTap(id: String) = Unit
            override fun onStickyDoubleTap(id: String) = Unit
            override fun onImageDoubleTap(id: String) = Unit
            override fun onCreateTextBoxAt(wx: Float, wy: Float) = Unit
            override fun onCreateStickyAt(wx: Float, wy: Float) = Unit
            override fun onCreateFrameRect(x: Float, y: Float, w: Float, h: Float) = Unit
            override fun onConnectorNodeTap(nodeId: String) = Unit
            override fun onLongPressBlank(wx: Float, wy: Float) = Unit
            override fun onColorPicked(argb: Int) = viewModel.onEyedropperColorPicked(argb)
            override fun onAudioStrokeSeek(audioClipId: String, offsetMs: Long) = Unit
            override fun onLayerLockedWarning() = Unit
            override fun onKeyboardShortcut(keyCode: Int, isCtrl: Boolean, isShift: Boolean) = Unit
            override fun onPullToAddPage() = viewModel.addShenlunSheetPage()
            override fun onCurrentPageChanged(pageIndex: Int) = viewModel.onShenlunSheetPageChanged(pageIndex)
            override fun onCalibrateFullScreenPageSize(widthWorld: Float, heightWorld: Float) = Unit
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                InfiniteCanvasView(ctx, viewModel.bitmapCache, sheetCallbacks).also {
                    sheetCanvasRef = it
                }
            },
            update = { view ->
                sheetCanvasRef = view
                view.syncState(
                    doc = sheetDoc,
                    revision = state.activeShenlunSheetRevision,
                    tool = state.activeTool,
                    penSlot = state.activePenSlot,
                    eraserMode = state.preferences.eraserMode,
                    eraserRadius = state.preferences.eraserRadius,
                    lassoMode = state.preferences.lassoMode,
                    tapeColorArgb = state.preferences.tapeColorArgb,
                    tapePattern = state.preferences.tapePattern,
                    tapeWidth = state.preferences.tapeWidth,
                    fingerWriting = state.preferences.fingerWritingEnabled,
                    zoomLocked = state.preferences.zoomLocked,
                    autoStraightenHighlighter = state.preferences.autoStraightenHighlighter,
                    smartDarkInversion = state.preferences.smartDarkInversion,
                    selection = LassoSelection(),
                    selectedNodeId = null,
                    croppingImageId = null,
                    cropWorldRect = null,
                    pendingConnectorFromId = null,
                    rulerState = RulerState(),
                    zoomBoxWorld = null,
                    recordingAudioClipId = null,
                    recordingOffsetProvider = null,
                    playingAudioClipId = null,
                    playingAudioPosMs = 0L
                )
            }
        )

        // Bottom floating Shenlun Answer Sheet Navigation & Grid Controls Pill
        GlassPillSurface(
            darkSurface = isDark,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    "答题卡 ${state.shenlunSheetCurrentPageIndex + 1}/${sheetDoc.pageCount}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFDC2626)
                )

                // Quick task page jump chips
                detail?.subjectiveTasks?.forEach { task ->
                    val targetPage = sheetSpec.taskStartPages[task.num] ?: 0
                    val active = state.shenlunSheetCurrentPageIndex == targetPage
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) Color(0xFFDC2626) else Color(0x16DC2626))
                            .clickable { viewModel.jumpShenlunSheetToPage(targetPage) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(task.label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (active) Color.White else Color(0xFFB91C1C))
                    }
                }

                // Grid style cycler (红格500 / 灰格500 / 大格400)
                val nextGrid = when (sheetDoc.gridPattern) {
                    GridPattern.SHENLUN_RED_500 -> GridPattern.SHENLUN_GRAY_500
                    GridPattern.SHENLUN_GRAY_500 -> GridPattern.SHENLUN_WIDE_400
                    else -> GridPattern.SHENLUN_RED_500
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x140F172A))
                        .clickable { viewModel.setShenlunSheetGridPattern(nextGrid) }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(sheetDoc.gridPattern.displayName, fontSize = 10.5.sp, color = if (isDark) Color.White else BoundlessColors.InkPrimary)
                }

                IconButton(onClick = { viewModel.undoShenlunSheet() }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "答题卡撤销", tint = if (isDark) Color.White else BoundlessColors.InkPrimary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = { viewModel.redoShenlunSheet() }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "答题卡重做", tint = if (isDark) Color.White else BoundlessColors.InkPrimary, modifier = Modifier.size(15.dp))
                }
                IconButton(onClick = { viewModel.addShenlunSheetPage() }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = "答题卡加页", tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { viewModel.openLinkedShenlunSheetAsTab() }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = "独立标签页打开答题卡", tint = BoundlessColors.StarSeaBlue, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}
