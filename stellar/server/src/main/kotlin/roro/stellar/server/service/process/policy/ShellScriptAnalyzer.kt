// ===========================================================================
// 来源：游龙安全护盾（YouLong Security Shield）
//   https://github.com/iill392/youlong-security
//   应用包名：com.youlong.hd、com.youlong.tool
//   上游 Stellar 无此模块，系游龙 2026-10-31 新增的自研拦截/策略模块
//
// 本文件为游龙自研代码，按 AGPL-3.0 授权（Copyright (C) 2026 游龙）。
// 完整许可文本见本仓库 LICENSES/AGPL-3.0.txt。
//
// 修改说明（MioLockKill）：
//   - 移植自游龙安全护盾内嵌 Stellar 服务端的拦截/策略模块
//   - 对应游龙版本：9.9.x（该版本缺少后续新增的检测逻辑）
//   - MioLockKill 对原文件仅做包名适配（mio.lock.kill）与少量路径调整
//   - 本仓库未对本案做逐行重构，保留原实现
// ===========================================================================
package roro.stellar.server.service.process.policy

data class ScriptFacts(
    val dangerousCommands: MutableSet<String> = linkedSetOf(),
    val protectedTargets: MutableSet<String> = linkedSetOf(),
    var unresolvedDangerousTarget: Boolean = false,
    var encodedOrDynamic: Boolean = false,
    val signals: MutableSet<String> = linkedSetOf(),
    var score: Int = 0,
    var truncated: Boolean = false
)

object ShellScriptAnalyzer {
    private const val MAX_ANALYZE = 64 * 1024
    private val ASSIGNMENT_RE = Regex("""^([A-Za-z_][A-Za-z0-9_]*)=(.*)$""")
    private val BASE64_BLOB = Regex("""[A-Za-z0-9+/]{64,}={0,2}""")
    private val HEX_BLOB = Regex("""(?i)\b[0-9a-f]{64,}\b""")
    private val PREFIX_WORDS = setOf("command", "busybox", "toybox", "sudo", "env", "nice", "nohup")
    private val SYNTAX_WORDS = setOf("then", "do", "else", "elif", "fi", "done", "esac", "{", "}", "(", ")", "!", ";;")
    private val CRITICAL_TARGETS = setOf("com.android.settings", "com.android.systemui", "com.android.packageinstaller")

    fun analyze(text: String): ScriptFacts {
        val facts = ScriptFacts()
        if (text.length > MAX_ANALYZE) facts.truncated = true
        val script = text.take(MAX_ANALYZE)
        if (script.isBlank()) return facts

        val statements = splitStatements(script)
        val vars = HashMap<String, String>()

        for (rawStatement in statements) {
            val statement = rawStatement.trim()
            if (statement.isEmpty()) continue

            if (Regex("""\b(while|for)\b""").containsMatchIn(statement)) facts.score += 20
            if (looksEncodedOrDynamic(statement)) {
                facts.encodedOrDynamic = true
                facts.signals.add("编码或动态执行")
                facts.score += 40
            }

            var tokens = tokenize(statement)
            if (tokens.isEmpty()) continue

            var cursor = 0
            while (cursor < tokens.size) {
                val assign = ASSIGNMENT_RE.matchEntire(tokens[cursor])
                if (assign == null) break
                vars[assign.groupValues[1]] = expand(assign.groupValues[2], vars).first
                cursor++
            }
            if (cursor >= tokens.size) continue
            tokens = tokens.subList(cursor, tokens.size)

            var cmdIndex = skipSyntax(tokens, 0)
            while (cmdIndex < tokens.size) {
                val word = tokens[cmdIndex].substringAfterLast('/')
                if (word == "timeout") { cmdIndex += 2; continue }
                if (word in PREFIX_WORDS) { cmdIndex++; continue }
                break
            }
            if (cmdIndex >= tokens.size) continue
            val command = tokens[cmdIndex].substringAfterLast('/')
            val args = tokens.subList(cmdIndex + 1, tokens.size)

            when (command) {
                "pm", "cmd" -> {
                    if (args.any { it in listOf("uninstall", "disable", "disable-user", "suspend", "hide", "clear") }) {
                        facts.dangerousCommands.add("pm $command")
                        facts.score += 60
                        targetsOf(args, vars).forEach { pkg ->
                            if (CRITICAL_TARGETS.contains(pkg)) {
                                facts.protectedTargets.add(pkg)
                                facts.score += 100
                            }
                        }
                    }
                }
                "rm" -> {
                    if (args.any { it.startsWith("-") && it.contains("r") && it.contains("f") }) {
                        if (statement.contains("/data") || statement.contains("/system") || statement.contains("/sdcard")) {
                            facts.dangerousCommands.add("rm -rf")
                            facts.score += 100
                        }
                    }
                }
                "am" -> {
                    if (args.firstOrNull() == "force-stop") {
                        facts.dangerousCommands.add("am force-stop")
                        facts.score += 40
                    }
                }
                "kill", "pkill", "killall" -> {
                    facts.dangerousCommands.add(command)
                    facts.score += 40
                }
                "settings" -> {
                    if (args.contains("put")) facts.score += 40
                }
                "reboot", "shutdown", "poweroff" -> {
                    facts.dangerousCommands.add(command)
                    facts.score += 100
                }
                "eval" -> {
                    facts.encodedOrDynamic = true
                    facts.score += 40
                }
            }
        }

        if (facts.unresolvedDangerousTarget) facts.score += 20
        return facts
    }

    private fun targetsOf(args: List<String>, vars: Map<String, String>): List<String> {
        val out = ArrayList<String>()
        var skipNext = false
        for (raw in args) {
            if (skipNext) { skipNext = false; continue }
            if (raw == "--user" || raw == "-u") { skipNext = true; continue }
            if (raw.startsWith("-") || raw.all { it.isDigit() }) continue
            if (!raw.contains('.') && !raw.contains('$')) continue
            out.add(expand(raw, vars).first)
        }
        return out
    }

    private fun splitStatements(script: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quote = 0.toChar()
        var i = 0
        while (i < script.length) {
            val c = script[i]
            if (quote != 0.toChar()) {
                cur.append(c)
                if (c == quote) quote = 0.toChar()
                i++
                continue
            }
            when (c) {
                '\'', '"' -> { quote = c; cur.append(c); i++ }
                '#' -> { while (i < script.length && script[i] != '\n') i++ }
                '\\' -> { if (i + 1 < script.length && script[i + 1] == '\n') i += 2 else { cur.append(c); i++ } }
                '\n', ';', '|' -> { i++; if (i < script.length && (script[i] == '|' || script[i] == '&')) i++; if (cur.isNotBlank()) out.add(cur.toString()); cur.setLength(0) }
                '&' -> {
                    val prev = if (cur.isNotEmpty()) cur.last() else ' '
                    if (prev == '>' || prev.isDigit()) { cur.append(c); i++ } 
                    else { i++; if (i < script.length && script[i] == '&') i++; if (cur.isNotBlank()) out.add(cur.toString()); cur.setLength(0) }
                }
                else -> { cur.append(c); i++ }
            }
        }
        if (cur.isNotBlank()) out.add(cur.toString())
        return out
    }

    private fun skipSyntax(tokens: List<String>, start: Int): Int {
        var i = start
        while (i < tokens.size) {
            if (tokens[i] in SYNTAX_WORDS || (tokens[i].endsWith(')') && !tokens[i].contains('/'))) { i++; continue }
            break
        }
        return i
    }

    private fun tokenize(statement: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quote = 0.toChar()
        for (c in statement) {
            if (quote != 0.toChar()) {
                if (c == quote) quote = 0.toChar() else cur.append(c)
                continue
            }
            when (c) {
                '\'', '"' -> quote = c
                ' ', '\t' -> if (cur.isNotEmpty()) { out.add(cur.toString()); cur.setLength(0) }
                else -> cur.append(c)
            }
        }
        if (cur.isNotEmpty()) out.add(cur.toString())
        return out
    }

    private fun expand(token: String, vars: Map<String, String>): Pair<String, Boolean> {
        if (!token.contains('$')) return token to false
        val sb = StringBuilder()
        var unresolved = false
        var i = 0
        while (i < token.length) {
            val c = token[i]
            if (c == '$' && i + 1 < token.length) {
                if (token[i + 1] == '{') {
                    val end = token.indexOf('}', i + 2)
                    if (end > 0) {
                        val name = token.substring(i + 2, end)
                        val value = vars[name]
                        if (value == null) { unresolved = true; sb.append(token, i, end + 1) } else sb.append(value)
                        i = end + 1
                        continue
                    }
                } else if (token[i + 1].isLetterOrDigit() || token[i + 1] == '_') {
                    var j = i + 1
                    while (j < token.length && (token[j].isLetterOrDigit() || token[j] == '_')) j++
                    val name = token.substring(i + 1, j)
                    val value = vars[name]
                    if (value == null) { unresolved = true; sb.append(token, i, j) } else sb.append(value)
                    i = j
                    continue
                }
            }
            sb.append(c); i++
        }
        return sb.toString() to unresolved
    }

    private fun looksEncodedOrDynamic(statement: String): Boolean {
        if (Regex("""\bbase64\b[^\n|;&]*\s(-d|--decode)\b""").containsMatchIn(statement)) return true
        if (Regex("""\bopenssl\s+(enc|aes|des|rsautl|pkeyutl)\b""").containsMatchIn(statement)) return true
        if (Regex("""\bxxd\s+-r\b""").containsMatchIn(statement)) return true
        if (Regex("""\beval\b""").containsMatchIn(statement)) return true
        if (BASE64_BLOB.containsMatchIn(statement)) return true
        if (HEX_BLOB.containsMatchIn(statement)) return true
        return false
    }
}
