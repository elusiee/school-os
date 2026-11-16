package com.empuci.schoolmgt.feature.reportcards

import kotlin.test.*
import kotlinx.serialization.json.*

class ReportCardHtmlTest {
    @Test fun escapesUntrustedRemarksAndPreservesDecimalText() {
        val report = Json.parseToJsonElement("""{"studentName":"Ọlaọluwa","teacherRemark":"<script>alert(1)</script>","totalScore":123.450000000000000001}""") as JsonObject
        val result = reportCardHtml(report)
        assertTrue("Ọlaọluwa" in result)
        assertTrue("123.450000000000000001" in result)
        assertFalse("<script>" in result)
        assertTrue("&lt;script&gt;" in result)
    }
    @Test fun honorsDocumentBrandingSwitches() {
        val report = Json.parseToJsonElement("""{"organization":{"brandingConfig":{"school":{"name":"Our School","motto":"MottoShouldBeHidden"},"assets":{"watermark":"WatermarkShouldBeHidden","logo":"https://example.com/logo.png"},"documents":{"reportCard":{"showLogo":false,"showWatermark":false,"showSchoolMotto":false}},"theme":{"primaryColor":"#112233"}}}}""") as JsonObject
        val result = reportCardHtml(report)
        assertTrue("Our School" in result)
        assertTrue("#112233" in result)
        assertFalse("MottoShouldBeHidden" in result)
        assertFalse("WatermarkShouldBeHidden" in result)
        assertFalse("<img" in result)
    }
    @Test fun readsJsonEncodedBrandingAndMetadata() {
        val branding = JsonObject(mapOf("school" to JsonObject(mapOf("name" to JsonPrimitive("Encoded School")))))
        val report = JsonObject(mapOf("organization" to JsonObject(mapOf("brandingConfig" to JsonPrimitive(branding.toString()))),
            "coscholasticSkills" to JsonPrimitive("{\"Punctuality\":\"Excellent\"}")))
        val result = reportCardHtml(report)
        assertTrue("Encoded School" in result)
        assertTrue("Excellent" in result)
    }
    @Test fun buildsAssessmentHeadersWithoutHardcodedWeights() {
        val report = Json.parseToJsonElement("""{"subjects":[{"subjectName":"Mathematics","items":[{"itemName":"Project","scoreEarned":7.5,"maxScore":15,"weightPercentage":25}],"weightedTotal":12.5,"gradeLabel":"B"}]}""") as JsonObject
        val result = reportCardHtml(report)
        assertTrue("Project" in result)
        assertTrue("Max 15" in result)
        assertTrue("25%" in result)
        assertTrue("7.5" in result)
        assertTrue("12.5" in result)
    }
    @Test fun rejectsCssAndLogoInjection() {
        val report = Json.parseToJsonElement("""{"organization":{"brandingConfig":{"theme":{"primaryColor":"red;}body{display:none"},"assets":{"logo":"javascript:alert(1)"}}}}""") as JsonObject
        val result = reportCardHtml(report)
        assertFalse("red;}body" in result)
        assertFalse("javascript:" in result)
    }
}
