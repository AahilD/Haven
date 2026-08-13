package com.haven.app.eval

import com.haven.app.data.remote.claude.ClaudeApi
import com.haven.app.data.remote.gemini.GeminiApi
import com.haven.app.llm.ChatMessage
import com.haven.app.llm.LLMProvider
import com.haven.app.llm.Tool
import com.haven.app.llm.providers.ClaudeProvider
import com.haven.app.llm.providers.GeminiProvider
import com.haven.app.llm.tools.CalendarTools
import com.haven.app.llm.tools.TaskTools
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.util.Date

/**
 * Evaluation harness for Ghost's tool-selection behavior.
 *
 * Runs a fixed suite of prompts against a live LLM provider (no mocked tool execution —
 * this only measures whether the model *picks the right tool*, not whether the tool call
 * succeeds end-to-end) and reports accuracy, run-to-run consistency, latency, and failures.
 *
 * Needs a real API key, so it's opt-in: set HAVEN_EVAL_CLAUDE_KEY and/or
 * HAVEN_EVAL_GEMINI_KEY as environment variables, then run:
 *   ./gradlew :app:testDebugUnitTest --tests "com.haven.app.eval.EvalHarness"
 *
 * Writes a markdown report to app/eval-report.md and prints it to stdout.
 */
private data class EvalCase(val prompt: String, val expectedTool: String?, val note: String)

private val SYSTEM_PROMPT =
    "You are Ghost, a helpful assistant inside the Haven app. Use tools to answer questions about the user's calendar and tasks."

private val EVAL_CASES = listOf(
    EvalCase("What's on my calendar today?", "get_today_events", "today lookup"),
    EvalCase("What do I have going on this month?", "get_month_events", "month lookup"),
    EvalCase("Schedule a dentist appointment tomorrow at 3pm for one hour", "create_event", "create event"),
    EvalCase("Delete the event with id abc123", "delete_event", "delete event"),
    EvalCase("What tasks do I have pending?", "list_tasks", "list tasks"),
    EvalCase("Add a task to buy groceries", "create_task", "create task"),
    EvalCase("Mark the task with id xyz789 on list @default as done", "complete_task", "complete task"),
    EvalCase("Delete the task with id xyz789 from list @default", "delete_task", "delete task"),
    EvalCase("What's the capital of France?", null, "general knowledge — no tool needed"),
    EvalCase("Tell me a joke", null, "conversational — no tool needed"),
    EvalCase("How are you doing today?", null, "small talk — no tool needed")
)

// This project's actual daily quota appears to be much smaller than Gemini's documented
// 1,500 RPD free-tier default (likely a new/unverified-project throttle) — it's failed with
// 429s after ~19-20 calls two days running. Default to 1 repeat (11 total calls, well under
// that) so a full run completes; override with HAVEN_EVAL_REPEATS once the real daily budget
// is confirmed (e.g. via Cloud Console > APIs & Services > Quotas) — repeats > 1 is needed to
// measure consistency, not just accuracy.
private val REPEATS = System.getenv("HAVEN_EVAL_REPEATS")?.toIntOrNull() ?: 1
// Gemini free tier is 10 requests/minute. 7s spacing = ~8.6 calls/min, leaving headroom for
// retries without tripping the RPM limit.
private const val CALL_SPACING_MS = 7000L
private const val MAX_RETRIES = 2
private const val RETRY_BACKOFF_MS = 20000L

class EvalHarness {

    @Test
    fun runEvalSuite() = runBlocking {
        val claudeKey = System.getenv("HAVEN_EVAL_CLAUDE_KEY")
        val geminiKey = System.getenv("HAVEN_EVAL_GEMINI_KEY")
        assumeTrue(
            "Set HAVEN_EVAL_CLAUDE_KEY and/or HAVEN_EVAL_GEMINI_KEY to run the eval suite",
            claudeKey != null || geminiKey != null
        )

        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val tools = CalendarTools.tools + TaskTools.tools

        val report = StringBuilder()
        report.appendLine("# Haven Agent Evaluation Report")
        report.appendLine("Generated ${Date()}")
        report.appendLine("Cases: ${EVAL_CASES.size}, repeats per case: $REPEATS")

        if (claudeKey != null) {
            report.appendLine("\n## Claude (claude-haiku-4-5)")
            report.append(evaluateProvider(ClaudeProvider(buildClaudeApi(claudeKey, moshi), moshi), tools))
        }
        if (geminiKey != null) {
            report.appendLine("\n## Gemini (gemini-3.5-flash)")
            report.append(evaluateProvider(GeminiProvider(buildGeminiApi(geminiKey, moshi), moshi), tools))
        }

        val outFile = File("eval-report.md")
        outFile.writeText(report.toString())
        println(report)
        println("Report written to ${outFile.absolutePath}")
    }

    private suspend fun evaluateProvider(provider: LLMProvider, tools: List<Tool>): String {
        val sb = StringBuilder()
        var correctCases = 0
        var consistentCases = 0
        var totalLatencyMs = 0L
        var totalCalls = 0
        var failedCalls = 0

        sb.appendLine("| Prompt | Expected | Picks (x$REPEATS) | Correct | Consistent | Avg latency |")
        sb.appendLine("|---|---|---|---|---|---|")

        for (case in EVAL_CASES) {
            val picks = mutableListOf<String?>()
            var latencySum = 0L

            repeat(REPEATS) {
                totalCalls++
                kotlinx.coroutines.delay(CALL_SPACING_MS)
                var attempt = 0
                while (true) {
                    try {
                        val start = System.currentTimeMillis()
                        val response = provider.chat(
                            listOf(
                                ChatMessage(role = "system", content = SYSTEM_PROMPT),
                                ChatMessage(role = "user", content = case.prompt)
                            ),
                            tools
                        )
                        latencySum += System.currentTimeMillis() - start
                        picks.add(response.toolCalls?.firstOrNull()?.functionName)
                        break
                    } catch (e: Exception) {
                        val isRateLimit = e is retrofit2.HttpException && e.code() == 429
                        if (isRateLimit && attempt < MAX_RETRIES) {
                            attempt++
                            kotlinx.coroutines.delay(RETRY_BACKOFF_MS * attempt)
                            continue
                        }
                        failedCalls++
                        val detail = if (e is retrofit2.HttpException) {
                            "HTTP ${e.code()}: ${e.response()?.errorBody()?.string()?.take(200)}"
                        } else {
                            "${e::class.simpleName}: ${e.message}"
                        }
                        picks.add("ERROR($detail)")
                        break
                    }
                }
            }

            val correctCount = picks.count { it == case.expectedTool }
            val majority = picks.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            val isConsistent = picks.all { it == majority }
            val isCorrect = correctCount > REPEATS / 2

            if (isCorrect) correctCases++
            if (isConsistent) consistentCases++
            totalLatencyMs += latencySum

            sb.appendLine(
                "| ${case.prompt} | ${case.expectedTool ?: "none"} | ${picks.joinToString(", ") { it ?: "none" }} " +
                    "| ${if (isCorrect) "✓" else "✗"} ($correctCount/$REPEATS) | ${if (isConsistent) "yes" else "no"} " +
                    "| ${latencySum / REPEATS}ms |"
            )
        }

        sb.appendLine(
            "\n**Summary**: $correctCases/${EVAL_CASES.size} cases correct (majority vote), " +
                "$consistentCases/${EVAL_CASES.size} fully consistent across $REPEATS repeats, " +
                "$failedCalls/$totalCalls calls failed, avg latency ${totalLatencyMs / totalCalls}ms."
        )
        return sb.toString()
    }

    private fun buildClaudeApi(apiKey: String, moshi: Moshi): ClaudeApi {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("x-api-key", apiKey)
                    .addHeader("content-type", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://api.anthropic.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ClaudeApi::class.java)
    }

    private fun buildGeminiApi(apiKey: String, moshi: Moshi): GeminiApi {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("x-goog-api-key", apiKey)
                    .build()
                chain.proceed(request)
            }
            .build()
        return Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApi::class.java)
    }
}
