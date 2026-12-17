package com.boundlessnote.app.kaogong

import android.content.Context
import android.util.LruCache
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Repository for bundled civil-service exam catalog, lazy gzipped question details,
 * and persistent per-paper attempt / scoring records.
 */
class KaogongRepository(
    private val context: Context,
    private val storageRootDir: File
) {
    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val attemptsDir: File = File(storageRootDir, "kaogong_attempts").apply { mkdirs() }
    private val summariesFile: File = File(storageRootDir, "kaogong_attempt_summaries.json")

    @Volatile
    private var cachedCatalog: ExamCatalog? = null

    private val bookletDetailCache = LruCache<String, Map<String, ExamPaperDetail>>(8)

    fun loadCatalog(): ExamCatalog {
        cachedCatalog?.let { return it }
        synchronized(lock) {
            cachedCatalog?.let { return it }
            val loaded = runCatching {
                context.assets.open("kaogong/catalog.json").bufferedReader(Charsets.UTF_8).use { reader ->
                    json.decodeFromString<ExamCatalog>(reader.readText())
                }
            }.getOrElse { ExamCatalog() }
            cachedCatalog = loaded
            return loaded
        }
    }

    fun findPaper(paperId: String): ExamPaperMeta? =
        loadCatalog().papers.firstOrNull { it.paperId == paperId }

    fun loadPaperDetail(paper: ExamPaperMeta): ExamPaperDetail {
        val bookletMap = loadBookletDetails(paper.bookletId, paper.detailAssetPath)
        return bookletMap[paper.paperId] ?: ExamPaperDetail(
            paperId = paper.paperId,
            isSubjective = paper.isSubjective
        )
    }

    private fun loadBookletDetails(bookletId: String, detailAssetPath: String): Map<String, ExamPaperDetail> {
        synchronized(bookletDetailCache) {
            bookletDetailCache.get(bookletId)?.let { return it }
        }
        val parsed = runCatching {
            val stream = runCatching { context.assets.open(detailAssetPath) }
                .getOrElse {
                    // Fallback if legacy catalog path had .gz stripped by APK packaging
                    context.assets.open(detailAssetPath.removeSuffix(".gz"))
                }
            BufferedInputStream(stream).use { bis ->
                bis.mark(2)
                val b0 = bis.read()
                val b1 = bis.read()
                bis.reset()
                val isGzip = (b0 == 0x1f && b1 == 0x8b)
                val effective = if (isGzip) GZIPInputStream(bis) else bis
                effective.bufferedReader(Charsets.UTF_8).use { reader ->
                    json.decodeFromString<Map<String, ExamPaperDetail>>(reader.readText())
                }
            }
        }.getOrElse { emptyMap() }

        synchronized(bookletDetailCache) {
            bookletDetailCache.put(bookletId, parsed)
        }
        return parsed
    }

    fun loadAttempt(paperId: String): ExamAttemptRecord? = synchronized(lock) {
        val file = attemptFile(paperId)
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<ExamAttemptRecord>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun saveAttempt(
        attempt: ExamAttemptRecord,
        paper: ExamPaperMeta?,
        detail: ExamPaperDetail?
    ): Map<String, ExamAttemptSummary> = synchronized(lock) {
        val updated = attempt.copy(updatedAt = System.currentTimeMillis())
        atomicWriteText(attemptFile(updated.paperId), json.encodeToString(updated))

        val summaries = loadAttemptSummariesInternal().toMutableMap()
        val summary = computeSummary(updated, paper, detail)
        summaries[updated.paperId] = summary
        atomicWriteText(summariesFile, json.encodeToString(summaries))
        summaries
    }

    fun deleteAttempt(paperId: String): Map<String, ExamAttemptSummary> = synchronized(lock) {
        val file = attemptFile(paperId)
        if (file.exists()) file.delete()
        val summaries = loadAttemptSummariesInternal().toMutableMap()
        summaries.remove(paperId)
        atomicWriteText(summariesFile, json.encodeToString(summaries))
        summaries
    }

    fun loadAttemptSummaries(): Map<String, ExamAttemptSummary> = synchronized(lock) {
        loadAttemptSummariesInternal()
    }

    fun collectAllWrongQuestions(): List<WrongQuestionEntry> {
        val catalog = loadCatalog()
        val summaries = loadAttemptSummaries()
        val entries = ArrayList<WrongQuestionEntry>()

        for ((paperId, summary) in summaries.entries.sortedByDescending { it.value.updatedAt }) {
            if (summary.isSubjective || summary.wrongCount <= 0) continue
            val paper = catalog.papers.firstOrNull { it.paperId == paperId } ?: continue
            val attempt = loadAttempt(paperId) ?: continue
            val detail = loadPaperDetail(paper)
            for (q in detail.questions) {
                if (KaogongScoringEngine.gradeQuestion(q, attempt) == QuestionGradeState.WRONG) {
                    val uAns = attempt.objectiveAnswers[q.num].orEmpty().ifBlank { "手写自评错题" }
                    entries.add(
                        WrongQuestionEntry(
                            paper = paper,
                            questionNum = q.num,
                            section = q.section.ifBlank { paper.subject },
                            userAnswer = uAns,
                            correctAnswer = q.answer,
                            pageOffset = q.pageOffset,
                            stemPreview = q.stemPreview,
                            explanation = q.explanation
                        )
                    )
                }
            }
        }
        return entries
    }

    private fun computeSummary(
        attempt: ExamAttemptRecord,
        paper: ExamPaperMeta?,
        detail: ExamPaperDetail?
    ): ExamAttemptSummary {
        val isSubj = paper?.isSubjective ?: detail?.isSubjective ?: false
        return if (!isSubj && detail != null) {
            val eval = KaogongScoringEngine.evaluateObjective(detail, attempt)
            ExamAttemptSummary(
                paperId = attempt.paperId,
                noteId = attempt.noteId,
                shenlunSheetNoteId = attempt.shenlunSheetNoteId,
                isSubjective = false,
                answeredCount = eval.answeredCount,
                totalCount = eval.totalQuestions,
                correctCount = eval.correctCount,
                wrongCount = eval.wrongCount,
                score = eval.scaledScore,
                maxScore = eval.fullScore,
                submitted = attempt.submitted,
                elapsedSeconds = attempt.elapsedSeconds,
                updatedAt = attempt.updatedAt
            )
        } else if (isSubj && detail != null) {
            val eval = KaogongScoringEngine.evaluateSubjective(detail, attempt)
            ExamAttemptSummary(
                paperId = attempt.paperId,
                noteId = attempt.noteId,
                shenlunSheetNoteId = attempt.shenlunSheetNoteId,
                isSubjective = true,
                answeredCount = eval.gradedTaskCount,
                totalCount = eval.totalTasks,
                correctCount = eval.gradedTaskCount,
                wrongCount = 0,
                score = eval.scoredTotal,
                maxScore = eval.totalMaxScore,
                submitted = attempt.submitted,
                elapsedSeconds = attempt.elapsedSeconds,
                updatedAt = attempt.updatedAt
            )
        } else {
            ExamAttemptSummary(
                paperId = attempt.paperId,
                noteId = attempt.noteId,
                shenlunSheetNoteId = attempt.shenlunSheetNoteId,
                isSubjective = isSubj,
                answeredCount = attempt.objectiveAnswers.size + attempt.subjectiveScores.size,
                totalCount = paper?.questionCount ?: 0,
                submitted = attempt.submitted,
                elapsedSeconds = attempt.elapsedSeconds,
                updatedAt = attempt.updatedAt
            )
        }
    }

    private fun loadAttemptSummariesInternal(): Map<String, ExamAttemptSummary> {
        if (!summariesFile.exists()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, ExamAttemptSummary>>(summariesFile.readText(Charsets.UTF_8))
        }.getOrElse { emptyMap() }
    }

    private fun attemptFile(paperId: String): File {
        val safe = paperId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(attemptsDir, "$safe.json")
    }

    private fun atomicWriteText(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(content.toByteArray(Charsets.UTF_8))
            fos.fd.sync()
        }
        if (target.exists() && !target.delete()) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
            return
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
            if (!target.exists()) throw IOException("Failed to save ${target.name}")
        }
    }
}
