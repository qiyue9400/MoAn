package com.boundlessnote.app.kaogong

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.NoteSummary
import com.boundlessnote.app.ui.theme.BoundlessColors
import com.boundlessnote.app.ui.theme.GlassPillSurface
import com.boundlessnote.app.ui.theme.liquidBounceClickable
import com.boundlessnote.app.viewmodel.AppUiState
import com.boundlessnote.app.viewmodel.AppViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ExamCategories = listOf("全部", "山西省考", "国考", "山西事业编", "专项资料")
private val ExamSubjects = listOf("全部", "行测", "申论", "职测", "公基", "综合应用")
private val ProgressFilters = listOf("全部", "未做", "已作答")

internal fun subjectAccentColor(subject: String): Color = when (subject) {
    "行测" -> Color(0xFF2563EB)
    "申论" -> Color(0xFFDC2626)
    "职测" -> Color(0xFF7C3AED)
    "公基" -> Color(0xFF0D9488)
    "综合应用" -> Color(0xFFD97706)
    else -> BoundlessColors.StarSeaBlue
}

@Composable
fun KaogongExamLibraryView(
    viewModel: AppViewModel,
    state: AppUiState,
    isPhone: Boolean
) {
    val papers = remember(
        state.examCatalog,
        state.selectedExamCategory,
        state.selectedExamSubject,
        state.selectedExamYear,
        state.examProgressFilter,
        state.searchQuery,
        state.examAttemptSummaries
    ) {
        state.filteredExamPapers()
    }
    val years = remember(state.examCatalog, state.selectedExamCategory, state.selectedExamSubject) {
        state.availableExamYears()
    }
    val attemptedCount = remember(state.examAttemptSummaries) {
        state.examAttemptSummaries.values.count { it.answeredCount > 0 || it.submitted }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Hero summary & quick Shenlun answer-sheet CTA
        GlassPillSurface(
            darkSurface = false,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "历年真题库",
                            fontSize = if (isPhone) 16.sp else 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = BoundlessColors.InkPrimary
                        )
                        Surface(
                            color = BoundlessColors.StarSeaBlue.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                "${state.examCatalog.size} 套真题",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BoundlessColors.StarSeaBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        "山西省考 · 国考 · 山西事业编（行测/申论/职测/公基/综应）· 已练 $attemptedCount 套 · 错题 ${state.wrongQuestions.size} 道",
                        fontSize = 12.sp,
                        color = BoundlessColors.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isPhone) {
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = { viewModel.createStandaloneShenlunSheet("FULL_4Q", GridPattern.SHENLUN_RED_500) },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.GridOn, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("新建申论答题卡", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Category + Subject + Year filter rows
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExamCategories.forEach { cat ->
                    val count = if (cat == "全部") state.examCatalog.size else state.examCatalog.count { it.category == cat }
                    KaogongFilterChip(
                        label = "$cat ($count)",
                        selected = state.selectedExamCategory == cat,
                        accent = BoundlessColors.StarSeaBlue,
                        onClick = { viewModel.setExamCategory(cat) }
                    )
                }
                Spacer(Modifier.width(6.dp))
                ProgressFilters.forEach { pf ->
                    KaogongFilterChip(
                        label = pf,
                        selected = state.examProgressFilter == pf,
                        accent = Color(0xFF059669),
                        onClick = { viewModel.setExamProgressFilter(pf) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExamSubjects.forEach { subj ->
                    KaogongFilterChip(
                        label = subj,
                        selected = state.selectedExamSubject == subj,
                        accent = if (subj == "全部") BoundlessColors.InkPrimary else subjectAccentColor(subj),
                        onClick = { viewModel.setExamSubject(subj) }
                    )
                }
                if (years.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(18.dp)
                            .background(Color(0x220F172A))
                    )
                    KaogongFilterChip(
                        label = "全部年份",
                        selected = state.selectedExamYear == null,
                        accent = BoundlessColors.InkSecondary,
                        onClick = { viewModel.setExamYear(null) }
                    )
                    years.forEach { y ->
                        KaogongFilterChip(
                            label = "${y}年",
                            selected = state.selectedExamYear == y,
                            accent = BoundlessColors.StarSeaBlue,
                            onClick = { viewModel.setExamYear(if (state.selectedExamYear == y) null else y) }
                        )
                    }
                }
            }
        }

        // Paper cards grid
        if (papers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = BoundlessColors.InkSecondary.copy(alpha = 0.45f), modifier = Modifier.size(48.dp))
                    Text("当前筛选条件下暂无真题", fontSize = 15.sp, color = BoundlessColors.InkSecondary)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = if (isPhone) GridCells.Fixed(1) else GridCells.Adaptive(minSize = 290.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = if (isPhone) 96.dp else 28.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(papers, key = { it.paperId }) { paper ->
                    ExamPaperCard(
                        paper = paper,
                        summary = state.examAttemptSummaries[paper.paperId],
                        onOpen = { viewModel.openExamPaper(paper) }
                    )
                }
            }
        }
    }
}

@Composable
private fun KaogongFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val bg = if (selected) accent else Color(0xC8FFFFFF)
    val fg = if (selected) Color.White else BoundlessColors.InkPrimary
    val border = if (selected) accent else Color(0x1E0F172A)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .liquidBounceClickable(pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun ExamPaperCard(
    paper: ExamPaperMeta,
    summary: ExamAttemptSummary?,
    onOpen: () -> Unit
) {
    val accent = subjectAccentColor(paper.subject)
    GlassPillSurface(
        darkSurface = false,
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .liquidBounceClickable(pressedScale = 0.985f, onClick = onOpen)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = accent.copy(alpha = 0.13f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            paper.subject,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = Color(0x120F172A), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            "${paper.category} · ${paper.year}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = BoundlessColors.InkSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                if (summary != null && (summary.submitted || summary.answeredCount > 0)) {
                    val statusColor = if (summary.submitted) Color(0xFF059669) else BoundlessColors.StarSeaBlue
                    val statusLabel = when {
                        summary.submitted -> "${summary.score}分"
                        summary.isSubjective -> "已评 ${summary.answeredCount}/${summary.totalCount}题"
                        else -> "已答 ${summary.answeredCount}/${summary.totalCount}"
                    }
                    Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)) {
                        Text(
                            statusLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text("未作答", fontSize = 11.sp, color = BoundlessColors.InkSecondary.copy(alpha = 0.7f))
                }
            }

            Text(
                text = paper.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = BoundlessColors.InkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val unit = if (paper.isSubjective) "道大题" else "题"
                val extra = if (paper.isSubjective) " · 含申论答题卡" else if (paper.estimatedAnswer) " · 参考推定答案" else " · 含逐题精析"
                Text(
                    "${paper.pageCount} 页 · ${paper.questionCount} $unit$extra",
                    fontSize = 11.5.sp,
                    color = BoundlessColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        if (summary != null) "继续涂画" else "开始做题",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
fun ShenlunAnswerSheetHubView(
    viewModel: AppViewModel,
    state: AppUiState,
    sheets: List<NoteSummary>,
    isPhone: Boolean
) {
    var selectedGrid by remember { mutableStateOf(GridPattern.SHENLUN_RED_500) }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    val presets = remember {
        listOf(
            Triple("FULL_4Q", "申论全卷标准答题卡（4题）", "第1–4题自动分页清零计数 · 300/400/500/1200字标线"),
            Triple("ESSAY_1200", "大作文专用答题卡（1200字）", "跨页连续标字数 · 1000字 / 1200字醒目红线"),
            Triple("MEDIUM_500", "应用文 / 公文答题卡（500字）", "单页 500 格 · 适合讲话稿、调研报告、发言提纲"),
            Triple("SMALL_300", "归纳概括小题卡（300字）", "单页标准方格 · 300字上限标线，防超字扣分")
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = if (isPhone) 96.dp else 28.dp)
    ) {
        item {
            GlassPillSurface(
                darkSurface = false,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("申论标准方格答题卡", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BoundlessColors.InkPrimary)
                            Text("支持华为 M-Pencil 压感手写、字数刻度标线与高清导出 PDF", fontSize = 12.sp, color = BoundlessColors.InkSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            GridPattern.SHENLUN_RED_500 to "考场红格（25×20=500字）",
                            GridPattern.SHENLUN_GRAY_500 to "护眼灰格（25×20=500字）",
                            GridPattern.SHENLUN_WIDE_400 to "练字大格（20×20=400字）"
                        ).forEach { (pat, label) ->
                            KaogongFilterChip(
                                label = label,
                                selected = selectedGrid == pat,
                                accent = if (pat == GridPattern.SHENLUN_GRAY_500) Color(0xFF475569) else Color(0xFFDC2626),
                                onClick = { selectedGrid = pat }
                            )
                        }
                    }

                    presets.chunked(if (isPhone) 1 else 2).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowPresets.forEach { (key, title, desc) ->
                                Surface(
                                    color = Color(0xFFFDF2F2),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0x33DC2626)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .liquidBounceClickable {
                                            viewModel.createStandaloneShenlunSheet(key, selectedGrid)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFDC2626)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.GridOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary)
                                            Text(desc, fontSize = 11.sp, color = BoundlessColors.InkSecondary, maxLines = 2)
                                        }
                                        Icon(Icons.Rounded.Add, contentDescription = "新建", tint = Color(0xFFDC2626), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            if (!isPhone && rowPresets.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            Text(
                "我的申论答题卡（${sheets.size} 份）",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = BoundlessColors.InkSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        if (sheets.isEmpty()) {
            item {
                GlassPillSurface(
                    darkSurface = false,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "点上方任意规格卡片即可新建申论方格答题卡，或在真题库打开任意申论真题自动生成专属答题卡",
                            fontSize = 13.sp,
                            color = BoundlessColors.InkSecondary
                        )
                    }
                }
            }
        } else {
            items(sheets, key = { it.id }) { sheet ->
                GlassPillSurface(
                    darkSurface = false,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidBounceClickable { viewModel.openNoteById(sheet.id) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0x1ADC2626)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sheet.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${sheet.strokeCount} 笔迹 · 更新于 ${dateFmt.format(Date(sheet.updatedAt))}",
                                fontSize = 11.5.sp,
                                color = BoundlessColors.InkSecondary
                            )
                        }
                        Text("继续作答", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFDC2626))
                    }
                }
            }
        }
    }
}

@Composable
fun WrongQuestionsBookView(
    viewModel: AppViewModel,
    state: AppUiState,
    isPhone: Boolean
) {
    var selectedSection by remember { mutableStateOf("全部") }
    var expandedKey by remember { mutableStateOf<String?>(null) }

    val attemptedPapers = remember(state.examAttemptSummaries, state.examCatalog) {
        state.examAttemptSummaries.values
            .filter { it.answeredCount > 0 || it.submitted }
            .sortedByDescending { it.updatedAt }
            .mapNotNull { sum ->
                state.examCatalog.firstOrNull { it.paperId == sum.paperId }?.let { it to sum }
            }
    }

    val sections = remember(state.wrongQuestions) {
        listOf("全部") + state.wrongQuestions.map { it.section }.distinct()
    }
    val visibleWrongs = remember(state.wrongQuestions, selectedSection) {
        if (selectedSection == "全部") state.wrongQuestions
        else state.wrongQuestions.filter { it.section == selectedSection }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = if (isPhone) 96.dp else 28.dp)
    ) {
        // Overview stats card
        item {
            GlassPillSurface(
                darkSurface = false,
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatBadge("已练试卷", "${attemptedPapers.size} 套", BoundlessColors.StarSeaBlue)
                    StatBadge("已交卷", "${attemptedPapers.count { it.second.submitted }} 套", Color(0xFF059669))
                    StatBadge("累计错题", "${state.wrongQuestions.size} 道", Color(0xFFDC2626))
                }
            }
        }

        // Attempted Papers Score History
        if (attemptedPapers.isNotEmpty()) {
            item {
                Text("近期做题成绩记录", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
            }
            items(attemptedPapers.take(8), key = { it.first.paperId }) { (paper, sum) ->
                GlassPillSurface(
                    darkSurface = false,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidBounceClickable { viewModel.openExamPaper(paper, openPanelOnStart = true) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(paper.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${paper.category} · ${paper.subject} · 用时 ${KaogongScoringEngine.formatDuration(sum.elapsedSeconds)}" +
                                    if (!sum.isSubjective) " · 对 ${sum.correctCount} 错 ${sum.wrongCount}" else " · 已评 ${sum.answeredCount}/${sum.totalCount} 题",
                                fontSize = 11.5.sp,
                                color = BoundlessColors.InkSecondary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            color = (if (sum.submitted) Color(0xFF059669) else BoundlessColors.StarSeaBlue).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (sum.submitted) "${sum.score} / ${sum.maxScore.toInt()}分" else "作答中",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sum.submitted) Color(0xFF059669) else BoundlessColors.StarSeaBlue,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Wrong Questions Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("错题集（${visibleWrongs.size} 题）", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = BoundlessColors.InkSecondary)
                if (sections.size > 1) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sections.forEach { sec ->
                            KaogongFilterChip(
                                label = sec,
                                selected = selectedSection == sec,
                                accent = Color(0xFFDC2626),
                                onClick = { selectedSection = sec }
                            )
                        }
                    }
                }
            }
        }

        if (visibleWrongs.isEmpty()) {
            item {
                GlassPillSurface(darkSurface = false, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF059669).copy(alpha = 0.55f), modifier = Modifier.size(40.dp))
                            Text("暂无错题记录，去真题库刷一套题并交卷打分吧", fontSize = 13.sp, color = BoundlessColors.InkSecondary)
                        }
                    }
                }
            }
        } else {
            items(visibleWrongs, key = { "${it.paper.paperId}_${it.questionNum}" }) { entry ->
                val itemKey = "${entry.paper.paperId}_${entry.questionNum}"
                val expanded = expandedKey == itemKey
                GlassPillSurface(
                    darkSurface = false,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedKey = if (expanded) null else itemKey }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Surface(color = Color(0x1ADC2626), shape = RoundedCornerShape(8.dp)) {
                                    Text("第 ${entry.questionNum} 题", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626), modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                }
                                Text(entry.section, fontSize = 11.5.sp, color = BoundlessColors.InkSecondary)
                                Text("· ${entry.paper.year} ${entry.paper.category}", fontSize = 11.sp, color = BoundlessColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "我的 ${entry.userAnswer}  |  正确 ${entry.correctAnswer}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFDC2626)
                            )
                        }
                        if (entry.stemPreview.isNotBlank()) {
                            Text(entry.stemPreview, fontSize = 13.sp, color = BoundlessColors.InkPrimary, maxLines = if (expanded) 4 else 2, overflow = TextOverflow.Ellipsis)
                        }
                        if (expanded && entry.explanation.isNotBlank()) {
                            HorizontalDivider(color = Color(0x180F172A))
                            Text("解析：${entry.explanation}", fontSize = 12.5.sp, color = BoundlessColors.InkPrimary, lineHeight = 19.sp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (expanded) "收起解析" else "点击展开精析", fontSize = 11.5.sp, color = BoundlessColors.StarSeaBlue)
                            OutlinedButton(
                                onClick = {
                                    viewModel.openExamPaper(
                                        paper = entry.paper,
                                        jumpToPageOffset = entry.pageOffset,
                                        openPanelOnStart = true
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("跳回原卷第 ${entry.pageOffset + 1} 页复盘", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 12.sp, color = BoundlessColors.InkSecondary)
    }
}
