package com.empuci.schoolmgt.feature.gradescales

import com.empuci.schoolmgt.feature.assessment.data.ExactScore
import kotlinx.serialization.json.*

data class GradeScale(val id: String, val name: String, val minScore: String, val maxScore: String, val gradeLabel: String, val remark: String)
data class GradeScaleDraft(val id: String? = null, val name: String = "", val minScore: String = "", val maxScore: String = "", val gradeLabel: String = "", val remark: String = "") {
 fun error(): String? {
  val min = ExactScore.parse(minScore); val max = ExactScore.parse(maxScore)
  return when {
   name.isBlank() || name.trim().length > 100 -> "Enter a name of up to 100 characters."
   gradeLabel.isBlank() || gradeLabel.trim().length > 10 -> "Enter a grade label of up to 10 characters."
   min == null || max == null || min > max || max > ExactScore.parse("100")!! -> "Scores must be between 0 and 100, with minimum no greater than maximum."
   remark.length > 255 -> "Keep the remark within 255 characters."
   else -> null
  }
 }
 fun body(): JsonObject {
  require(error() == null) { error().orEmpty() }
  return buildJsonObject { put("name", name.trim()); put("gradeLabel", gradeLabel.trim()); put("minScore", ExactScore.parse(minScore)!!.jsonNumber()); put("maxScore", ExactScore.parse(maxScore)!!.jsonNumber()); put("remark", remark) }
 }
}
fun GradeScale.draft() = GradeScaleDraft(id, name, minScore, maxScore, gradeLabel, remark)
internal fun decodeGradeScale(value: JsonElement): GradeScale {
 val o = value.jsonObject
 fun text(key: String) = o[key]?.jsonPrimitive?.contentOrNull.orEmpty()
 return GradeScale(text("id"), text("name"), text("minScore"), text("maxScore"), text("gradeLabel"), text("remark"))
}
