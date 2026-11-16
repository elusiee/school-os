package com.empuci.schoolmgt.feature.reportcards

import kotlinx.serialization.json.*
import com.empuci.schoolmgt.feature.settings.schoolTimestamp

internal fun JsonElement?.obj(): JsonObject? = when (this) {
    is JsonObject -> this
    is JsonPrimitive -> if (isString) runCatching { Json.parseToJsonElement(content) as? JsonObject }.getOrNull() else null
    else -> null
}
internal fun JsonObject?.text(key: String): String = (this?.get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun esc(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;")
    .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")
private fun show(value: String) = esc(value.ifBlank { "-" })
private fun JsonObject?.flag(key: String, default: Boolean = true) =
    (this?.get(key) as? JsonPrimitive)?.booleanOrNull ?: default
private fun color(value: String, fallback: String) = value.takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) } ?: fallback
private fun field(label: String, value: String) = "<div><span class='muted'>${esc(label)}</span> ${show(value)}</div>"
private fun metric(label: String, value: String) = "<td><small>${esc(label)}</small><strong>${show(value)}</strong></td>"
private fun date(value: String, format: String): String {
    if (!Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").matches(value)) return value
    return when (format) { "DD/MM/YYYY" -> value.substring(8,10)+"/"+value.substring(5,7)+"/"+value.substring(0,4)
        "MM/DD/YYYY" -> value.substring(5,7)+"/"+value.substring(8,10)+"/"+value.substring(0,4)
        else -> value }
}

/** Presentation only. Totals, grades, positions and attendance always come from the API. */
internal fun reportCardHtml(report: JsonObject, classLabel: String? = null): String {
    val org = report["organization"].obj()
    val config = org?.get("brandingConfig").obj()
    val school = config?.get("school").obj()
    val theme = config?.get("theme").obj()
    val assets = config?.get("assets").obj()
    val options = config?.get("documents").obj()?.get("reportCard").obj()
    val localization = config?.get("localization").obj()
    val student = report["studentProfile"].obj()
    val section = report["classSection"].obj()
    val name = school.text("name").ifBlank { org.text("name").ifBlank { "School" } }
    val studentName = report.text("studentName")
    val status = report.text("status").ifBlank { "Status unavailable" }
    val font = config?.get("typography").obj().text("fontFamily").takeIf {
        it in setOf("Inter", "Arial", "Helvetica", "Georgia", "Times New Roman", "Verdana")
    } ?: "Arial"
    val logo = assets.text("logo").takeIf { value ->
        (value.startsWith("https://") && value.none { it.isWhitespace() || it.code in listOf(34, 39, 60, 62, 92) }) ||
            Regex("data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+").matches(value)
    }
    val subjects = (report["subjects"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    fun items(subject: JsonObject) = (subject["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    fun key(item: JsonObject) = listOf(item.text("itemName"), item.text("maxScore"), item.text("weightPercentage")).joinToString("|")
    val columns = subjects.flatMap { items(it) }.distinctBy { key(it) }
    val academic = if (subjects.isEmpty()) "<p>No subject breakdown was returned by the server.</p>" else if (columns.size <= 6) {
        "<table class='scores'><thead><tr><th class='subject'>Subject</th>" + columns.joinToString("") {
            "<th>${show(it.text("itemName"))}<small>Max ${show(it.text("maxScore"))} · ${show(it.text("weightPercentage"))}%</small></th>"
        } + "<th>Total<small>Weighted</small></th><th>Grade</th></tr></thead><tbody>" + subjects.joinToString("") { subject ->
            "<tr><td>${show(subject.text("subjectName"))}</td>" + columns.joinToString("") { column ->
                val found = items(subject).filter { key(it) == key(column) }
                "<td>" + if (found.isEmpty()) "-</td>" else found.joinToString("; ") { show(it.text("scoreEarned")) } + "</td>"
            } + "<td><b>${show(subject.text("weightedTotal"))}</b></td><td><b>${show(subject.text("gradeLabel"))}</b></td></tr>"
        } + "</tbody></table>"
    } else subjects.joinToString("") { subject ->
        "<h3>${show(subject.text("subjectName"))}</h3><table><thead><tr><th>Assessment</th><th>Score</th><th>Maximum</th><th>Weight %</th></tr></thead><tbody>" +
            items(subject).joinToString("") { "<tr><td>${show(it.text("itemName"))}</td><td>${show(it.text("scoreEarned"))}</td><td>${show(it.text("maxScore"))}</td><td>${show(it.text("weightPercentage"))}</td></tr>" } +
            "</tbody></table><p>Weighted total: ${show(subject.text("weightedTotal"))} · Grade: ${show(subject.text("gradeLabel"))}</p>"
    }
    fun metadata(value: JsonElement?): String {
        val map = value.obj()
        return if (map == null || map.isEmpty()) "<p class='muted'>Not provided</p>" else
            "<table>" + map.entries.joinToString("") { (key, value) ->
                "<tr><td>${esc(key)}</td><td>" + show(if (value is JsonPrimitive) value.contentOrNull.orEmpty() else value.toString()) + "</td></tr>"
            } + "</table>"
    }
    val footerName = report.text("classTeacherName")
    val values = mapOf(
        "PRIMARY" to color(theme.text("primaryColor"), "#039c88"),
        "ACCENT" to color(theme.text("accentColor"), "#02776a"),
        "SECONDARY" to color(theme.text("secondaryColor"), "#111111"),
        "BACKGROUND" to color(theme.text("backgroundColor"), "#f4f7f6"),
        "FONT" to font,
        "LOCALE" to esc(localization.text("locale").ifBlank { "en" }),
        "TITLE" to esc("Report card - $studentName"),
        "LOGO" to if (options.flag("showLogo") && logo != null) "<img class='logo' alt='School logo' src='${esc(logo)}'>" else "",
        "SCHOOL" to esc(name),
        "MOTTO" to if (options.flag("showSchoolMotto")) esc(school.text("motto")) else "",
        "CONTACT" to esc(listOf(org.text("address"), org.text("phone"), org.text("email")).filter { it.isNotBlank() }.joinToString(" · ")),
        "TERM" to show(report["term"].obj().text("name")),
        "SESSION" to show(report["academicSession"].obj().text("name")),
        "STATUS" to esc(status),
        "WATERMARK" to if (options.flag("showWatermark")) esc(assets.text("watermark")) else "",
        "STUDENT" to show(studentName),
        "IDENTITY" to field("Admission no.", report.text("admissionNumber")) +
            field("Class", classLabel?.takeIf { it.isNotBlank() } ?: section.text("name")) +
            field("Gender", student.text("gender")) +
            field("Date of birth", date(student.text("dateOfBirth"), localization.text("dateFormat"))),
        "SUMMARY" to "<tr>" + metric("Total score",report.text("totalScore")) + metric("Average",report.text("averageScore")) + "</tr><tr>" +
            metric("GPA",report.text("gpa")) + metric("Position",report.text("position")) + "</tr>",
        "ACADEMIC" to academic,
        "ATTENDANCE" to "<tr>" + metric("Present",report.text("totalPresent")) + metric("Absent",report.text("totalAbsent")) +
            metric("Late",report.text("totalLate")) + metric("Excused",report.text("totalExcused")) +
            metric("Attendance rate",report.text("attendanceRatePercentage").let { if (it.isBlank()) "" else "$it%" }) + "</tr>",
        "SKILLS" to metadata(report["coscholasticSkills"]),
        "STATISTICS" to metadata(report["performanceMetrics"]),
        "TEACHER_REMARK" to show(report.text("teacherRemark")),
        "PRINCIPAL_REMARK" to show(report.text("principalRemark")),
        "TEACHER_NAME" to if (footerName.isNotBlank()) esc(footerName) else "Class teacher",
        "FOOTER" to esc(listOf(name, studentName, config?.schoolTimestamp(report.text("generatedAt"))?:formatReportGeneratedAt(report.text("generatedAt"),"UTC","en-NG")).filter { it.isNotBlank() }.joinToString(" · "))
    )
    // Replace once; user text resembling a template token is never expanded again.
    return Regex("@@([A-Z_]+)@@").replace(REPORT_TEMPLATE) { values[it.groupValues[1]].orEmpty() }
}
