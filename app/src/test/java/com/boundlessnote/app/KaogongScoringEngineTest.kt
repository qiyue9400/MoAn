package com.boundlessnote.app

import com.boundlessnote.app.kaogong.ExamAttemptRecord
import com.boundlessnote.app.kaogong.ExamCatalog
import com.boundlessnote.app.kaogong.ExamPaperDetail
import com.boundlessnote.app.kaogong.KaogongPdfPageProvider
import com.boundlessnote.app.kaogong.KaogongScoringEngine
import com.boundlessnote.app.kaogong.ObjectiveQuestion
import com.boundlessnote.app.kaogong.QuestionGradeState
import com.boundlessnote.app.kaogong.SubjectiveTask
import com.boundlessnote.app.model.GridPattern
import com.boundlessnote.app.model.NoteDocument
import com.boundlessnote.app.model.isShenlunGrid
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream

class KaogongScoringEngineTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun objectiveScoring_handlesSingleMultiJudgeAndManualOverride() {
        val detail = ExamPaperDetail(
            paperId = "test_obj",
            isSubjective = false,
            questions = listOf(
                ObjectiveQuestion(num = 1, section = "政治理论", type = "SINGLE", answer = "C", pageOffset = 0),
                ObjectiveQuestion(num = 2, section = "公基多选", type = "MULTI", answer = "ABC", pageOffset = 0),
                ObjectiveQuestion(num = 3, section = "判断", type = "JUDGE", answer = "对", pageOffset = 1),
                ObjectiveQuestion(num = 4, section = "判断", type = "SINGLE", answer = "D", pageOffset = 1),
                ObjectiveQuestion(num = 5, section = "资料分析", type = "SINGLE", answer = "A", pageOffset = 2)
            )
        )

        val attempt = ExamAttemptRecord(
            paperId = "test_obj",
            objectiveAnswers = mapOf(
                1 to "c",
                2 to "CBA",     // order-insensitive multi-choice match
                3 to "正确",    // judge alias match
                4 to "B"        // wrong
            ),
            manualGrades = mapOf(
                5 to true       // pure-handwriting self-grade override
            ),
            customFullScore = 100f
        )

        val eval = KaogongScoringEngine.evaluateObjective(detail, attempt)
        assertEquals(5, eval.totalQuestions)
        assertEquals(5, eval.answeredCount)
        assertEquals(4, eval.correctCount)
        assertEquals(1, eval.wrongCount)
        assertEquals(0, eval.unansweredCount)
        assertEquals(80.0f, eval.scaledScore, 0.01f)
        assertEquals(listOf(4), eval.wrongQuestionNums)
        assertEquals(QuestionGradeState.CORRECT, KaogongScoringEngine.gradeQuestion(detail.questions[1], attempt))
        assertEquals(QuestionGradeState.CORRECT, KaogongScoringEngine.gradeQuestion(detail.questions[2], attempt))
        assertEquals(QuestionGradeState.WRONG, KaogongScoringEngine.gradeQuestion(detail.questions[3], attempt))
        assertEquals(QuestionGradeState.CORRECT, KaogongScoringEngine.gradeQuestion(detail.questions[4], attempt))
    }

    @Test
    fun multiChoiceToggle_sortsAndTogglesCleanly() {
        var cur = ""
        cur = KaogongScoringEngine.toggleOptionSelection(cur, "C", isMulti = true)
        assertEquals("C", cur)
        cur = KaogongScoringEngine.toggleOptionSelection(cur, "A", isMulti = true)
        assertEquals("AC", cur)
        cur = KaogongScoringEngine.toggleOptionSelection(cur, "B", isMulti = true)
        assertEquals("ABC", cur)
        cur = KaogongScoringEngine.toggleOptionSelection(cur, "A", isMulti = true)
        assertEquals("BC", cur)

        // Single choice toggles off when tapped again
        var single = KaogongScoringEngine.toggleOptionSelection("", "D", isMulti = false)
        assertEquals("D", single)
        single = KaogongScoringEngine.toggleOptionSelection(single, "D", isMulti = false)
        assertEquals("", single)
    }

    @Test
    fun shenlunSheetSpec_allocatesFreshPagesPerTaskAndCumulativeEssayPages() {
        val tasks = listOf(
            SubjectiveTask(1, "第（一）题", maxScore = 15f, wordLimit = "不超过300字", targetChars = 300),
            SubjectiveTask(2, "第（二）题", maxScore = 20f, wordLimit = "不超过400字", targetChars = 400),
            SubjectiveTask(3, "第（三）题", maxScore = 25f, wordLimit = "不超过450字", targetChars = 450),
            SubjectiveTask(4, "第（四）题", maxScore = 40f, wordLimit = "1000-1200字", targetChars = 1200)
        )

        val spec = KaogongScoringEngine.buildShenlunSheetSpec(tasks, charsPerPage = 500)
        // 1 + 1 + 1 + 3 = 6 pages
        assertEquals(6, spec.pageCount)
        assertEquals(0, spec.taskStartPages[1])
        assertEquals(1, spec.taskStartPages[2])
        assertEquals(2, spec.taskStartPages[3])
        assertEquals(3, spec.taskStartPages[4])

        // Task 1..3 reset char count to 0; Task 4 essay pages accumulate 0 -> 500 -> 1000
        assertEquals(0, spec.pageCharOffsets[0])
        assertEquals(0, spec.pageCharOffsets[1])
        assertEquals(0, spec.pageCharOffsets[2])
        assertEquals(0, spec.pageCharOffsets[3])
        assertEquals(500, spec.pageCharOffsets[4])
        assertEquals(1000, spec.pageCharOffsets[5])

        assertEquals(300, spec.pageTargetChars[0])
        assertEquals(400, spec.pageTargetChars[1])
        assertEquals(450, spec.pageTargetChars[2])
        assertEquals(1200, spec.pageTargetChars[5])
    }

    @Test
    fun subjectiveScoringAndRubricBullets_workCorrectly() {
        val detail = ExamPaperDetail(
            paperId = "test_sl",
            isSubjective = true,
            subjectiveTasks = listOf(
                SubjectiveTask(
                    num = 1,
                    label = "第（一）题",
                    maxScore = 15f,
                    scoringPoints = "平台与数据汇聚（3分）、制度规范（3分）、简化流程（3分）。超300字扣分。"
                ),
                SubjectiveTask(num = 2, label = "第（二）题", maxScore = 40f)
            )
        )
        val attempt = ExamAttemptRecord(
            paperId = "test_sl",
            subjectiveScores = mapOf(1 to 12.5f, 2 to 32f)
        )
        val eval = KaogongScoringEngine.evaluateSubjective(detail, attempt)
        assertEquals(2, eval.totalTasks)
        assertEquals(2, eval.gradedTaskCount)
        assertEquals(55f, eval.totalMaxScore, 0.01f)
        assertEquals(44.5f, eval.scoredTotal, 0.01f)

        val bullets = KaogongScoringEngine.parseRubricBullets(detail.subjectiveTasks[0].scoringPoints)
        assertTrue("Expected parsed rubric bullets >= 3, got $bullets", bullets.size >= 3)
    }

    @Test
    fun pdfUriParsing_andShenlunGridTemplates_roundTripCleanly() {
        val uri = "kaogong_pdf://kaogong/pdfs/sx_sk_2026_xc.pdf#page=12"
        assertTrue(KaogongPdfPageProvider.isKaogongPdfUri(uri))
        val parsed = KaogongPdfPageProvider.parseUri(uri)
        assertNotNull(parsed)
        assertEquals("kaogong/pdfs/sx_sk_2026_xc.pdf", parsed!!.first)
        assertEquals(12, parsed.second)
        assertFalse(KaogongPdfPageProvider.isKaogongPdfUri("img_123.png"))

        assertTrue(GridPattern.SHENLUN_RED_500.isShenlunGrid())
        assertTrue(GridPattern.SHENLUN_GRAY_500.isShenlunGrid())
        assertTrue(GridPattern.SHENLUN_WIDE_400.isShenlunGrid())
        assertFalse(GridPattern.GRID.isShenlunGrid())

        val doc = NoteDocument(
            title = "2026山西申论答题卡",
            gridPattern = GridPattern.SHENLUN_RED_500,
            examPaperId = null,
            linkedExamPaperId = "sx_sk_2026_sl_p1",
            pageHeaders = mapOf(0 to "第（一）题（15分）"),
            pageCharOffsets = mapOf(0 to 0),
            pageTargetChars = mapOf(0 to 300)
        )
        val encoded = json.encodeToString(doc)
        val decoded = json.decodeFromString<NoteDocument>(encoded)
        assertEquals(doc.linkedExamPaperId, decoded.linkedExamPaperId)
        assertEquals(doc.pageHeaders, decoded.pageHeaders)
        assertEquals(doc.pageTargetChars, decoded.pageTargetChars)
        assertTrue(decoded.toSummary().isShenlunSheet)
    }

    @Test
    fun bundledAssetsCatalogAndDetails_deserializeWithoutSchemaErrors() {
        val assetsRoot = listOf(
            File("src/main/assets"),
            File("app/src/main/assets")
        ).firstOrNull { File(it, "kaogong/catalog.json").exists() }
        assertNotNull("Bundled assets/kaogong/catalog.json must exist", assetsRoot)

        val catalogFile = File(assetsRoot!!, "kaogong/catalog.json")
        val catalog = json.decodeFromString<ExamCatalog>(catalogFile.readText(Charsets.UTF_8))
        assertTrue("Expected >= 250 real exam papers, got ${catalog.papers.size}", catalog.papers.size >= 250)

        // Verify Shanxi Prov, National Exam, and Shanxi Shiyedanwei + both Xingce & Shenlun exist
        val categories = catalog.papers.map { it.category }.toSet()
        assertTrue("山西省考" in categories)
        assertTrue("国考" in categories)
        assertTrue("山西事业编" in categories)

        val subjects = catalog.papers.map { it.subject }.toSet()
        assertTrue("行测" in subjects)
        assertTrue("申论" in subjects)
        assertTrue("职测" in subjects)
        assertTrue("公基" in subjects)
        assertTrue("综合应用" in subjects)

        // Verify every PDF and every gzipped detail asset exists and deserializes cleanly
        val checkedDetails = HashSet<String>()
        for (paper in catalog.papers) {
            val pdfFile = File(assetsRoot, paper.pdfAssetPath)
            assertTrue("Missing PDF asset: ${paper.pdfAssetPath}", pdfFile.exists() && pdfFile.length() > 1024L)

            if (checkedDetails.add(paper.detailAssetPath)) {
                val detFile = File(assetsRoot, paper.detailAssetPath)
                assertTrue("Missing detail asset: ${paper.detailAssetPath}", detFile.exists())
                val rawJson = if (paper.detailAssetPath.endsWith(".gz")) {
                    GZIPInputStream(FileInputStream(detFile)).bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    detFile.readText(Charsets.UTF_8)
                }
                val map = json.decodeFromString<Map<String, ExamPaperDetail>>(rawJson)
                assertTrue("Empty detail map for ${paper.detailAssetPath}", map.isNotEmpty())
                val entry = map[paper.paperId]
                assertNotNull("Missing paperId ${paper.paperId} in ${paper.detailAssetPath}", entry)
            }
        }
    }
}
