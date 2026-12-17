package com.boundlessnote.app.kaogong

import kotlinx.serialization.Serializable
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

const val KAOGONG_PDF_URI_PREFIX = "kaogong_pdf://"

@Serializable
data class ExamCatalog(
    val version: Int = 1,
    val papers: List<ExamPaperMeta> = emptyList()
)

@Serializable
data class ExamPaperMeta(
    val paperId: String,
    val bookletId: String,
    val category: String,
    val region: String,
    val subject: String,
    val year: Int,
    val title: String,
    val isSubjective: Boolean = false,
    val questionCount: Int = 0,
    val answeredCount: Int = 0,
    val pdfAssetPath: String,
    val detailAssetPath: String,
    val startPage: Int = 0,
    val endPage: Int = 0,
    val pageCount: Int = 1,
    val estimatedAnswer: Boolean = false,
    val recommendedMinutes: Int = 120
) {
    fun buildPdfPageAssetUri(relativePageIndex: Int): String {
        val absolutePage = (startPage + relativePageIndex).coerceIn(startPage, endPage)
        return "$KAOGONG_PDF_URI_PREFIX$pdfAssetPath#page=$absolutePage"
    }
}

@Serializable
data class ExamPaperDetail(
    val paperId: String,
    val isSubjective: Boolean = false,
    val questions: List<ObjectiveQuestion> = emptyList(),
    val subjectiveTasks: List<SubjectiveTask> = emptyList()
)

@Serializable
data class ObjectiveQuestion(
    val num: Int,
    val section: String = "",
    val type: String = "SINGLE", // SINGLE | MULTI | JUDGE
    val answer: String = "",
    val pageOffset: Int = 0,
    val stemPreview: String = "",
    val explanation: String = ""
)

@Serializable
data class SubjectiveTask(
    val num: Int,
    val label: String,
    val prompt: String = "",
    val maxScore: Float = 20f,
    val wordLimit: String = "",
    val targetChars: Int = 500,
    val promptPageOffset: Int = 0,
    val referenceAnswer: String = "",
    val scoringPoints: String = ""
)

@Serializable
data class ExamAttemptRecord(
    val paperId: String,
    val noteId: String = "",
    val shenlunSheetNoteId: String? = null,
    val objectiveAnswers: Map<Int, String> = emptyMap(),
    val manualGrades: Map<Int, Boolean> = emptyMap(),
    val flaggedQuestions: Set<Int> = emptySet(),
    val subjectiveScores: Map<Int, Float> = emptyMap(),
    val subjectiveCheckedPoints: Map<Int, Set<Int>> = emptyMap(),
    val elapsedSeconds: Long = 0L,
    val submitted: Boolean = false,
    val answersVisible: Boolean = false,
    val revealedQuestionNums: Set<Int> = emptySet(),
    val customFullScore: Float = 100f,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ExamAttemptSummary(
    val paperId: String,
    val noteId: String,
    val shenlunSheetNoteId: String? = null,
    val isSubjective: Boolean = false,
    val answeredCount: Int = 0,
    val totalCount: Int = 0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val score: Float = 0f,
    val maxScore: Float = 100f,
    val submitted: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val updatedAt: Long = 0L
)

data class SectionScoreStat(
    val section: String,
    val total: Int,
    val answered: Int,
    val correct: Int,
    val wrong: Int
) {
    val accuracyPercent: Float
        get() = if (total <= 0) 0f else (correct * 100f / total)
}

data class ObjectiveScoreSummary(
    val totalQuestions: Int,
    val answeredCount: Int,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val scorePercent: Float,
    val scaledScore: Float,
    val fullScore: Float,
    val sectionStats: List<SectionScoreStat>,
    val wrongQuestionNums: List<Int>
)

data class SubjectiveScoreSummary(
    val totalTasks: Int,
    val gradedTaskCount: Int,
    val scoredTotal: Float,
    val totalMaxScore: Float,
    val percent: Float
)

data class WrongQuestionEntry(
    val paper: ExamPaperMeta,
    val questionNum: Int,
    val section: String,
    val userAnswer: String,
    val correctAnswer: String,
    val pageOffset: Int,
    val stemPreview: String,
    val explanation: String
)

data class ShenlunSheetSpec(
    val pageCount: Int,
    val pageHeaders: Map<Int, String>,
    val pageCharOffsets: Map<Int, Int>,
    val pageTargetChars: Map<Int, Int>,
    val taskStartPages: Map<Int, Int>
)

enum class QuestionGradeState {
    UNANSWERED,
    CORRECT,
    WRONG,
    NO_KEY
}

enum class ShenlunWorkspaceMode(val displayName: String) {
    PAPER_ONLY("题面"),
    SPLIT("分屏答题卡"),
    SHEET_ONLY("全屏答题卡")
}

object KaogongScoringEngine {

    fun normalizeChoiceAnswer(raw: String): String {
        val trimmed = raw.trim().uppercase()
        if (trimmed.isEmpty()) return ""
        return when (trimmed) {
            "正确", "T", "TRUE", "√", "对" -> "对"
            "错误", "F", "FALSE", "×", "错" -> "错"
            else -> {
                val letters = trimmed.filter { it in 'A'..'F' }.toList().distinct().sorted().joinToString("")
                if (letters.isNotEmpty()) letters else trimmed
            }
        }
    }

    fun toggleOptionSelection(currentRaw: String, option: String, isMulti: Boolean): String {
        val normOpt = normalizeChoiceAnswer(option)
        if (!isMulti) {
            val cur = normalizeChoiceAnswer(currentRaw)
            return if (cur == normOpt) "" else normOpt
        }
        val currentSet = normalizeChoiceAnswer(currentRaw).filter { it in 'A'..'F' }.toList().toMutableSet()
        val ch = normOpt.firstOrNull() ?: return currentRaw
        if (ch in currentSet) currentSet.remove(ch) else currentSet.add(ch)
        return currentSet.sorted().joinToString("")
    }

    fun gradeQuestion(question: ObjectiveQuestion, attempt: ExamAttemptRecord): QuestionGradeState {
        val manual = attempt.manualGrades[question.num]
        if (manual != null) {
            return if (manual) QuestionGradeState.CORRECT else QuestionGradeState.WRONG
        }
        val userAns = normalizeChoiceAnswer(attempt.objectiveAnswers[question.num].orEmpty())
        if (userAns.isEmpty()) return QuestionGradeState.UNANSWERED
        val key = normalizeChoiceAnswer(question.answer)
        if (key.isEmpty()) return QuestionGradeState.NO_KEY
        return if (userAns == key) QuestionGradeState.CORRECT else QuestionGradeState.WRONG
    }

    fun evaluateObjective(detail: ExamPaperDetail, attempt: ExamAttemptRecord): ObjectiveScoreSummary {
        val questions = detail.questions
        if (questions.isEmpty()) {
            return ObjectiveScoreSummary(
                totalQuestions = 0,
                answeredCount = 0,
                correctCount = 0,
                wrongCount = 0,
                unansweredCount = 0,
                scorePercent = 0f,
                scaledScore = 0f,
                fullScore = attempt.customFullScore,
                sectionStats = emptyList(),
                wrongQuestionNums = emptyList()
            )
        }

        var answered = 0
        var correct = 0
        var wrong = 0
        val wrongNums = ArrayList<Int>()
        val sectionOrder = LinkedHashMap<String, MutableList<QuestionGradeState>>()

        for (q in questions) {
            val sec = q.section.ifBlank { "综合" }
            val state = gradeQuestion(q, attempt)
            sectionOrder.getOrPut(sec) { ArrayList() }.add(state)
            when (state) {
                QuestionGradeState.CORRECT -> {
                    answered++
                    correct++
                }
                QuestionGradeState.WRONG -> {
                    answered++
                    wrong++
                    wrongNums.add(q.num)
                }
                QuestionGradeState.NO_KEY -> {
                    answered++
                }
                QuestionGradeState.UNANSWERED -> Unit
            }
        }

        val total = questions.size
        val unanswered = (total - answered).coerceAtLeast(0)
        val pct = (correct * 100f / total)
        val full = attempt.customFullScore.coerceIn(10f, 300f)
        val scaled = ((correct.toFloat() / total.toFloat()) * full * 10f).roundToInt() / 10f

        val secStats = sectionOrder.map { (sec, states) ->
            SectionScoreStat(
                section = sec,
                total = states.size,
                answered = states.count { it != QuestionGradeState.UNANSWERED },
                correct = states.count { it == QuestionGradeState.CORRECT },
                wrong = states.count { it == QuestionGradeState.WRONG }
            )
        }

        return ObjectiveScoreSummary(
            totalQuestions = total,
            answeredCount = answered,
            correctCount = correct,
            wrongCount = wrong,
            unansweredCount = unanswered,
            scorePercent = pct,
            scaledScore = scaled,
            fullScore = full,
            sectionStats = secStats,
            wrongQuestionNums = wrongNums
        )
    }

    fun evaluateSubjective(detail: ExamPaperDetail, attempt: ExamAttemptRecord): SubjectiveScoreSummary {
        val tasks = detail.subjectiveTasks
        if (tasks.isEmpty()) {
            return SubjectiveScoreSummary(0, 0, 0f, 100f, 0f)
        }
        var totalMax = 0f
        var scored = 0f
        var graded = 0
        for (task in tasks) {
            val maxS = task.maxScore.coerceAtLeast(1f)
            totalMax += maxS
            val s = attempt.subjectiveScores[task.num]
            if (s != null) {
                graded++
                scored += s.coerceIn(0f, maxS)
            }
        }
        val roundedScored = (scored * 10f).roundToInt() / 10f
        val pct = if (totalMax > 0f) (roundedScored * 100f / totalMax) else 0f
        return SubjectiveScoreSummary(
            totalTasks = tasks.size,
            gradedTaskCount = graded,
            scoredTotal = roundedScored,
            totalMaxScore = totalMax,
            percent = pct
        )
    }

    /**
     * Splits a Shenlun scoring rubric paragraph into concise checkable bullet items.
     */
    fun parseRubricBullets(scoringPoints: String): List<String> {
        val clean = scoringPoints.trim()
        if (clean.isEmpty()) return emptyList()
        val parts = clean
            .split(Regex("[；;。\\n]+"))
            .flatMap { segment ->
                if (segment.contains("、") && segment.contains("分）")) {
                    segment.split("、")
                } else {
                    listOf(segment)
                }
            }
            .map { it.trim() }
            .filter { it.length >= 3 }
        return if (parts.isEmpty()) listOf(clean) else parts.take(12)
    }

    /**
     * Builds a multi-page Shenlun standard answer sheet layout tailored to a real exam paper's tasks.
     * Each task starts on a fresh page with its own word counter reset to 0 and target word limit marked.
     */
    fun buildShenlunSheetSpec(tasks: List<SubjectiveTask>, charsPerPage: Int = 500): ShenlunSheetSpec {
        val perPage = charsPerPage.coerceIn(200, 800)
        if (tasks.isEmpty()) {
            return ShenlunSheetSpec(
                pageCount = 4,
                pageHeaders = mapOf(
                    0 to "第一题 答题区（300-500字）",
                    1 to "第二题 答题区（400-500字）",
                    2 to "第三题 / 大作文 答题区（第1页）",
                    3 to "第三题 / 大作文 答题区（续页）"
                ),
                pageCharOffsets = mapOf(0 to 0, 1 to 0, 2 to 0, 3 to perPage),
                pageTargetChars = mapOf(0 to 300, 1 to 400, 3 to 1000),
                taskStartPages = mapOf(1 to 0, 2 to 1, 3 to 2)
            )
        }

        val headers = LinkedHashMap<Int, String>()
        val offsets = LinkedHashMap<Int, Int>()
        val targets = LinkedHashMap<Int, Int>()
        val taskStarts = LinkedHashMap<Int, Int>()

        var pageIdx = 0
        for (task in tasks) {
            val target = task.targetChars.coerceIn(200, 2000)
            val neededPages = max(1, ceil(target.toFloat() / perPage.toFloat()).toInt())
            taskStarts[task.num] = pageIdx

            val scoreText = if (task.maxScore == task.maxScore.toInt().toFloat()) {
                "${task.maxScore.toInt()}分"
            } else {
                "${task.maxScore}分"
            }
            val limitLabel = task.wordLimit.ifBlank { "${target}字" }

            for (sub in 0 until neededPages) {
                val offset = sub * perPage
                val pageSuffix = if (neededPages > 1) " · 第${sub + 1}/${neededPages}页" else ""
                headers[pageIdx] = "${task.label}（$scoreText · $limitLabel）$pageSuffix"
                offsets[pageIdx] = offset
                if (target > offset && target <= offset + perPage) {
                    targets[pageIdx] = target
                }
                pageIdx++
            }
        }

        return ShenlunSheetSpec(
            pageCount = max(1, pageIdx),
            pageHeaders = headers,
            pageCharOffsets = offsets,
            pageTargetChars = targets,
            taskStartPages = taskStarts
        )
    }

    /**
     * Builds a standalone blank Shenlun Answer Sheet layout for practice presets.
     */
    fun buildStandaloneShenlunSpec(presetKey: String, charsPerPage: Int = 500): Pair<String, ShenlunSheetSpec> {
        val perPage = charsPerPage.coerceIn(200, 800)
        return when (presetKey) {
            "SMALL_300" -> "申论小题答题卡（300字）" to ShenlunSheetSpec(
                pageCount = 1,
                pageHeaders = mapOf(0 to "申论小题答题卡（不超过300字）"),
                pageCharOffsets = mapOf(0 to 0),
                pageTargetChars = mapOf(0 to 300),
                taskStartPages = mapOf(1 to 0)
            )
            "MEDIUM_500" -> "申论应用文答题卡（500字）" to ShenlunSheetSpec(
                pageCount = 1,
                pageHeaders = mapOf(0 to "申论公文/应用文答题卡（不超过500字）"),
                pageCharOffsets = mapOf(0 to 0),
                pageTargetChars = mapOf(0 to 500),
                taskStartPages = mapOf(1 to 0)
            )
            "ESSAY_1200" -> {
                val pages = max(2, ceil(1200f / perPage).toInt())
                val headers = (0 until pages).associateWith { idx ->
                    "申论大作文答题卡（1000-1200字 · 第${idx + 1}/${pages}页）"
                }
                val offsets = (0 until pages).associateWith { idx -> idx * perPage }
                val targets = LinkedHashMap<Int, Int>().apply {
                    for (idx in 0 until pages) {
                        val s = idx * perPage
                        val e = s + perPage
                        if (1000 in (s + 1)..e) put(idx, 1000)
                        if (1200 in (s + 1)..e) put(idx, 1200)
                    }
                }
                "申论大作文答题卡（1200字）" to ShenlunSheetSpec(
                    pageCount = pages,
                    pageHeaders = headers,
                    pageCharOffsets = offsets,
                    pageTargetChars = targets,
                    taskStartPages = mapOf(1 to 0)
                )
            }
            else -> {
                // Full 4-question Shenlun standard exam answer sheet (300 + 400 + 500 + 1200)
                val fullTasks = listOf(
                    SubjectiveTask(1, "第（一）题", maxScore = 15f, wordLimit = "不超过300字", targetChars = 300),
                    SubjectiveTask(2, "第（二）题", maxScore = 20f, wordLimit = "不超过400字", targetChars = 400),
                    SubjectiveTask(3, "第（三）题", maxScore = 25f, wordLimit = "不超过500字", targetChars = 500),
                    SubjectiveTask(4, "第（四）题 大作文", maxScore = 40f, wordLimit = "1000-1200字", targetChars = 1200)
                )
                "申论全卷标准答题卡（4题）" to buildShenlunSheetSpec(fullTasks, perPage)
            }
        }
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
