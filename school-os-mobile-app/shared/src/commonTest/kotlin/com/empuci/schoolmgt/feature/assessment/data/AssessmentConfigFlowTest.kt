package com.empuci.schoolmgt.feature.assessment.data

import com.empuci.schoolmgt.feature.assessment.domain.*
import com.empuci.schoolmgt.feature.assessment.presentation.ConfigSubjectGroup
import kotlinx.serialization.json.*
import kotlin.test.Test

class AssessmentConfigFlowTest {
@Test fun exactDecimalsScopesAndStatuses() {
    var checks = 0
    fun expect(value: Boolean) { check(value); checks++ }
    val exact = validateAssessmentItems(listOf(
        EditableAssessment("CA 1", "33.33", "40", "2"),
        EditableAssessment("CA 2", "33.33", "40", "4"),
        EditableAssessment("Exam", "33.34", "60", "7")))
    expect(exact.error == null && exact.weightHundredths == 10000)
    expect(exact.items.map { it.sequence } == listOf(2, 4, 7))
    expect(exact.items.last().weightPercentage.toString() == "33.34")
    fun invalid(vararg items: EditableAssessment) = validateAssessmentItems(items.toList()).error != null
    expect(invalid(EditableAssessment("A", "99.99", "100")))
    expect(invalid(EditableAssessment("A", "0", "100"), EditableAssessment("B", "100", "100")))
    expect(invalid(EditableAssessment("A", "100", "0")))
    expect(invalid(EditableAssessment(" A ", "50", "50"), EditableAssessment("a", "50", "50")))
    expect(invalid(EditableAssessment("A", "50", "50", "1"), EditableAssessment("B", "50", "50", "1")))
    expect(invalid(EditableAssessment("A", "100", "100", "0")))
    expect(invalid(EditableAssessment("A", "33.333", "100")))
    expect(validateAssessmentItems(listOf(EditableAssessment("", "100", ""))).weightHundredths == 10000)
    val single = assessmentSetupPayload(AssessmentSetupRequest("t", "c", "s", exact.items))
    expect(single["subjectId"] == JsonPrimitive("s") && "subjectIds" !in single)
    val whole = assessmentSetupPayload(AssessmentSetupRequest("t", "c", items = exact.items, subjectIds = listOf("a", "b", "a")))
    expect("subjectId" !in whole && whole["subjectIds"]!!.jsonArray.size == 2)
    expect(runCatching { assessmentSetupPayload(AssessmentSetupRequest("t", "c", items = exact.items)) }.isFailure)
    expect(runCatching { assessmentSetupPayload(AssessmentSetupRequest("t", "c", items = exact.items, subjectIds = emptyList())) }.isFailure)
    expect("subjectId" !in assessmentLockPayload(AssessmentConfigBulkLockRequest("t", "c")))
    expect(assessmentLockPayload(AssessmentConfigBulkLockRequest("t", "c", "s"))["subjectId"] == JsonPrimitive("s"))
    expect(AssessmentSaveResult(6, 3, 0).message == "Created 6, updated 3, unchanged 0")
    expect(AssessmentSaveResult(null, 3, 0).message == "Assessment setup saved.")
    fun rule(id: String, locked: Boolean) = AssessmentRule(id,"CA","50","50",1,locked,"t","Term","c","Class","s","Subject","Session")
    fun group(rules: List<AssessmentRule>, id: String? = "s") = ConfigSubjectGroup("key",id,"Subject","Class",rules)
    expect(group(emptyList()).status == "Not configured")
    expect(group(listOf(rule("1",false),rule("2",false))).status == "Draft")
    expect(group(listOf(rule("1",true),rule("2",false))).status == "Draft")
    expect(group(listOf(rule("1",true),rule("2",true))).status == "Locked")
    expect(group(listOf(rule("1",true)),null).status == "Needs cleanup")
    println("$checks assessment configuration checks passed")
}

}
