package com.empuci.schoolmgt.feature.gradescales

import com.empuci.schoolmgt.feature.gradescales.*
import com.empuci.schoolmgt.feature.assessment.data.ExactScore
import kotlinx.serialization.json.*
class GradeScaleValidationTest {
 @kotlin.test.Test fun validatesContract() {
 var count = 0
 fun verify(value: Boolean) { check(value); count++ }
 val valid = GradeScaleDraft(name = "Excellent", minScore = "70.00", maxScore = "100", gradeLabel = "A", remark = "Well done")
 verify(valid.error() == null)
 verify(valid.body()["minScore"]!!.jsonPrimitive.content == "70")
 verify(!valid.body()["minScore"]!!.jsonPrimitive.isString)
 for(value in listOf("-1", "101", "NaN", "Infinity", "1e2", "", "0,5")) verify(valid.copy(minScore = value).error() != null)
 verify(valid.copy(minScore = "100", maxScore = "99.99").error() != null)
 verify(valid.copy(minScore = "0", maxScore = "0").error() == null)
 verify(valid.copy(minScore = "99.99999999999999999999", maxScore = "100").error() == null)
 verify(valid.copy(name = " ").error() != null)
 verify(valid.copy(name = "x".repeat(101)).error() != null)
 verify(valid.copy(gradeLabel = "x".repeat(11)).error() != null)
 verify(valid.copy(remark = "x".repeat(256)).error() != null)
 verify(runCatching { valid.copy(minScore = "101").body() }.isFailure)
 val decoded = decodeGradeScale(Json.parseToJsonElement("""{"id":"a","name":"Good","minScore":0.1234567890123456789,"maxScore":100,"gradeLabel":"B","remark":null,"organization":{"id":"private"}}"""))
 verify(decoded.minScore == "0.1234567890123456789")
 verify(decoded.remark == "")
 verify(decoded.draft().body()["maxScore"]!!.jsonPrimitive.content == "100")
 println("Grade scale tests passed: $count assertions")
}

}
