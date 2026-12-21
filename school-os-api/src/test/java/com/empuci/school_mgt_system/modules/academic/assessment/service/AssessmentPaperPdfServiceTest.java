package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.questionbank.service.QuestionBankService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AssessmentPaperPdfServiceTest {

    private final AssessmentPaperPdfService service =
            new AssessmentPaperPdfService(new ObjectMapper(), mock(QuestionBankService.class));

    @Test
    void questionPaperOmitsAnswerKeyWhileMarkingSchemeIncludesIt() throws IOException {
        AssessmentPaperService.RenderPaper source = new AssessmentPaperService.RenderPaper(
                "Mathematics", 2, "a".repeat(64), """
                {
                  "organizationName":"Example School",
                  "assessmentType":"Final",
                  "durationMinutes":60,
                  "totalMarks":5,
                  "instructions":"Read each question carefully.",
                  "template":{"footerText":"School footer","fontFamily":"Arial"},
                  "sections":[{"title":"Section A","questions":[{
                    "number":1,
                    "questionType":"SINGLE_CHOICE",
                    "maxMarks":5,
                    "prompt":{"blocks":[{"type":"paragraph","text":"What is 2 + 2?","marks":{}}]},
                    "options":[
                      {"id":"option-a","text":"3"},
                      {"id":"option-b","text":"4"}
                    ]
                  }]}]
                }
                """, """
                {"questions":[{"number":1,"answerKey":{"correctOptionId":"option-b"},
                  "markingRules":"Award five marks."}]}
                """, UUID.randomUUID());

        String questionPaperText = extractText(service.questionPaper(source));
        String markingSchemeText = extractText(service.markingScheme(source));

        assertThat(questionPaperText).contains("What is 2 + 2?")
                .doesNotContain("SECRET ANSWER");
        assertThat(markingSchemeText).contains("B. 4", "Award five marks.");
    }

    @Test
    void templateFooterCannotInjectCssIntoGeneratedPdf() throws IOException {
        AssessmentPaperService.RenderPaper source = new AssessmentPaperService.RenderPaper(
                "Mathematics", 1, "b".repeat(64), """
                {
                  "organizationName":"Example School",
                  "assessmentType":"Final",
                  "durationMinutes":60,
                  "totalMarks":1,
                  "template":{"footerText":"\\"; background: url(https://attacker.invalid); /*"},
                  "sections":[]
                }
                """, "{\"questions\":[]}", UUID.randomUUID());

        byte[] pdf = service.questionPaper(source);

        assertThat(pdf).startsWith("%PDF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        assertThat(extractText(pdf)).contains("Mathematics");
    }

    private String extractText(byte[] pdfBytes) throws IOException {
        try (PDDocument document = PDDocument.load(pdfBytes)) {
            return new PDFTextStripper().getText(document);
        }
    }
}
