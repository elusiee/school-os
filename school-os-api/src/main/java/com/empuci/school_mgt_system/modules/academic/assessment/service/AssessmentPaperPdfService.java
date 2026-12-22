package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.questionbank.service.QuestionBankService;
import com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentPaperPdfService {

    private final ObjectMapper objectMapper;
    private final QuestionBankService questionBankService;
    private final LatexEquationRenderer equationRenderer;

    public byte[] questionPaper(AssessmentPaperService.RenderPaper source) {
        JsonNode paper = objectMapper.readTree(source.paperJson());
        return render(document(source, paper, null, false));
    }

    public byte[] markingScheme(AssessmentPaperService.RenderPaper source) {
        JsonNode paper = objectMapper.readTree(source.paperJson());
        JsonNode key = objectMapper.readTree(source.answerKeyJson());
        return render(document(source, paper, key, true));
    }

    private String document(
            AssessmentPaperService.RenderPaper source,
            JsonNode paper,
            JsonNode answerKey,
            boolean markingScheme) {
        JsonNode template = paper.path("template");
        String accent = template.path("accentColor").asString("#244e82");
        if (!accent.matches("^#[0-9A-Fa-f]{6}$")) accent = "#244e82";
        String font = safeFont(template.path("fontFamily").asString("Arial"));
        StringBuilder html = new StringBuilder(16_384);
        html.append("""
                <!DOCTYPE html><html><head><meta charset="UTF-8" /><style>
                @page { size: A4; margin: 18mm 17mm 19mm 17mm;
                  @bottom-left { content: "School OS"; color: #64748b; font-size: 8pt; }
                  @bottom-right { content: "Page " counter(page) " of " counter(pages); color: #64748b; font-size: 8pt; } }
                body { font-family: %s, sans-serif; color: #172033; font-size: 10.5pt; line-height: 1.45; }
                h1 { font-size: 19pt; margin: 2mm 0 1mm; color: %s; text-align: center; }
                h2 { font-size: 14pt; margin: 8mm 0 3mm; border-bottom: 1px solid #cbd5e1; padding-bottom: 2mm; }
                h3 { font-size: 11pt; margin: 5mm 0 2mm; }
                .header { text-align: center; border-bottom: 2px solid %s; padding-bottom: 4mm; margin-bottom: 4mm; }
                .instructions { background: #f1f5f9; border: 1px solid #cbd5e1; padding: 3mm; margin: 4mm 0; }
                .metadata { text-align: center; color: #475569; margin: 1mm 0; }
                .candidate { border: 1px solid #94a3b8; padding: 3mm; margin: 4mm 0; }
                .section { page-break-inside: avoid; }
                .question { margin: 4mm 0; page-break-inside: avoid; }
                .question-heading { font-weight: bold; color: #111827; }
                .equation { margin: 2mm 0; padding: 2mm 3mm; border-left: 2px solid %s; background: #f8fafc; }
                .equation img { max-width: 150mm; max-height: 44mm; vertical-align: middle; }
                .media { max-width: 150mm; max-height: 90mm; display: block; margin: 2mm auto; }
                .caption { color: #64748b; font-size: 9pt; text-align: center; }
                .marking { border-left: 2px solid %s; padding-left: 3mm; margin: 2mm 0 5mm; }
                table { border-collapse: collapse; width: 100%%; margin: 2mm 0; }
                td, th { border: 1px solid #cbd5e1; padding: 2mm; vertical-align: top; }
                .version { color: #64748b; font-size: 8pt; margin-top: 5mm; text-align: center; }
                </style></head><body>
                """.formatted(font, accent, accent, accent, accent));
        html.append("<header class=\"header\">");
        String header = template.path("headerText").asString("");
        if (!header.isBlank()) html.append("<div>").append(escape(header)).append("</div>");
        html.append("<div class=\"metadata\">").append(escape(paper.path("organizationName").asString("")))
                .append("</div><h1>").append(escape(source.assessmentName())).append("</h1>")
                .append("<div class=\"metadata\">")
                .append(escape(paper.path("assessmentType").asString("Assessment")))
                .append(" - Version ").append(source.versionNumber()).append("</div>");
        html.append("<div class=\"metadata\">")
                .append(escape(paper.path("academicSessionName").asString()))
                .append(" - ").append(escape(paper.path("termName").asString())).append("</div>");
        JsonNode sitting = paper.path("sitting");
        if (sitting.isObject()) {
            html.append("<div class=\"metadata\">Sitting: ")
                    .append(escape(sitting.path("assessmentDate").asString()))
                    .append(" ").append(escape(sitting.path("startTime").asString()))
                    .append(" - ").append(escape(sitting.path("endTime").asString()));
            if (sitting.hasNonNull("venueName")) {
                html.append(" - ").append(escape(sitting.path("venueName").asString()));
            }
            if (sitting.path("classNames").isArray() && !sitting.path("classNames").isEmpty()) {
                html.append(" - ").append(escape(String.join(", ",
                        objectMapper.convertValue(sitting.path("classNames"), String[].class))));
            }
            html.append("</div>");
        }
        html.append("<div class=\"metadata\">Duration: ")
                .append(paper.path("durationMinutes").asInt())
                .append(" minutes - Total marks: ").append(escape(paper.path("totalMarks").asString()))
                .append("</div></header>");

        if (!markingScheme) {
            JsonNode candidate = paper.path("candidate");
            String candidateName = candidate.path("name").asString("____________________");
            String admissionNumber = candidate.path("admissionNumber").asString("______________");
            html.append("<div class=\"candidate\"><strong>Candidate name:</strong> ")
                    .append(escape(candidateName))
                    .append(" &#160;&#160; <strong>Admission number:</strong> ")
                    .append(escape(admissionNumber)).append("<br />"
                    + "<strong>Class:</strong> ____________________"
                    + " &#160;&#160; <strong>Candidate signature:</strong> ______________</div>");
        }
        String instructions = paper.path("instructions").asString("");
        if (!instructions.isBlank()) {
            html.append("<div class=\"instructions\"><strong>Instructions</strong><br />")
                    .append(escape(instructions)).append("</div>");
        }

        Map<Integer, JsonNode> keysByNumber = new HashMap<>();
        if (answerKey != null) {
            for (JsonNode answer : answerKey.path("questions")) {
                keysByNumber.put(answer.path("number").asInt(), answer);
            }
        }
        for (JsonNode section : paper.path("sections")) {
            html.append("<section class=\"section\"><h2>")
                    .append(escape(section.path("title").asString("Section")))
                    .append(" - ").append(escape(section.path("subjectName").asString()));
            if (section.hasNonNull("className")) {
                html.append(" - ").append(escape(section.path("className").asString()));
            }
            html.append("</h2>");
            if (!section.path("instructions").asString("").isBlank()) {
                html.append("<div class=\"instructions\">")
                        .append(escape(section.path("instructions").asString()))
                        .append("</div>");
            }
            Integer timeGuidance = section.path("timeGuidanceMinutes").isNumber()
                    ? section.path("timeGuidanceMinutes").asInt() : null;
            Integer requiredAnswers = section.path("requiredAnswerCount").isNumber()
                    ? section.path("requiredAnswerCount").asInt() : null;
            if (timeGuidance != null || requiredAnswers != null) {
                html.append("<div class=\"metadata\">");
                if (timeGuidance != null) html.append("Suggested time: ").append(timeGuidance).append(" minutes");
                if (timeGuidance != null && requiredAnswers != null) html.append(" - ");
                if (requiredAnswers != null) html.append("Answer ").append(requiredAnswers).append(" question(s)");
                html.append("</div>");
            }
            for (JsonNode question : section.path("questions")) {
                int number = question.path("number").asInt();
                html.append("<article class=\"question\"><div class=\"question-heading\">")
                        .append(number).append(". (")
                        .append(escape(question.path("maxMarks").asString()))
                        .append(" marks)</div>");
                appendPrompt(html, question.path("prompt"), question, source.organizationId());
                appendOptions(html, question.path("options"));
                if (markingScheme) appendAnswer(html, question, keysByNumber.get(number));
                html.append("</article>");
            }
            html.append("</section>");
        }
        html.append("<div class=\"version\">Approved version ").append(source.versionNumber())
                .append(" - SHA-256 ").append(escape(source.snapshotSha256())).append("</div>");
        String footer = template.path("footerText").asString("");
        if (!footer.isBlank()) html.append("<footer>").append(escape(footer)).append("</footer>");
        html.append("</body></html>");
        return html.toString();
    }

    private void appendPrompt(
            StringBuilder html, JsonNode prompt, JsonNode question, UUID organizationId) {
        for (JsonNode block : prompt.path("blocks")) {
            String type = block.path("type").asString("");
            switch (type) {
                case "paragraph" -> html.append("<p>").append(markedText(
                        block.path("text").asString(""), block.path("marks"))).append("</p>");
                case "heading" -> {
                    int level = Math.min(4, Math.max(1, block.path("level").asInt(3)));
                    html.append("<h").append(level + 2).append(">")
                            .append(markedText(block.path("text").asString(""), block.path("marks")))
                            .append("</h").append(level + 2).append(">");
                }
                case "equation" -> html.append("<div class=\"equation\"><img alt=\"Mathematical expression\" src=\"")
                        .append(equationRenderer.renderDataUri(block.path("latex").asString()))
                        .append("\" /></div>");
                case "media" -> appendMedia(html, block, question, organizationId);
                case "table" -> appendTable(html, block.path("rows"));
                default -> throw new IllegalStateException("Unsupported published rich-text block: " + type);
            }
        }
    }

    private void appendMedia(
            StringBuilder html, JsonNode block, JsonNode question, UUID organizationId) {
        UUID assetId;
        try {
            assetId = UUID.fromString(block.path("assetId").asString());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Published question media has an invalid asset ID.", exception);
        }
        UUID versionId = UUID.fromString(question.path("questionVersionId").asString());
        AssetContent content = questionBankService.paperMediaContent(versionId, assetId, organizationId);
        String alt = escape(block.path("altText").asString("Question image"));
        if (!content.contentType().startsWith("image/") || !content.inlineSafe()) {
            html.append("<p>[Image unavailable: ").append(alt).append("]</p>");
            return;
        }
        if (content.bytes().length > 5 * 1024 * 1024) {
            throw new IllegalStateException("Published question image exceeds the PDF embedding limit.");
        }
        String dataUrl = "data:" + content.contentType() + ";base64,"
                + Base64.getEncoder().encodeToString(content.bytes());
        html.append("<img class=\"media\" alt=\"").append(alt)
                .append("\" src=\"").append(dataUrl).append("\" />");
        String caption = block.path("caption").asString("");
        if (!caption.isBlank()) html.append("<div class=\"caption\">")
                .append(escape(caption)).append("</div>");
    }

    private void appendOptions(StringBuilder html, JsonNode options) {
        if (options.isArray()) {
            html.append("<ol type=\"A\">");
            for (JsonNode option : options) {
                html.append("<li>").append(escape(option.path("text").asString())).append("</li>");
            }

            html.append("</ol>");
            return;
        }
        if (options.has("items")) {
            html.append("<ol>");
            for (JsonNode item : options.path("items")) {
                html.append("<li>").append(escape(item.path("text").asString())).append("</li>");
            }
            html.append("</ol>");
        } else if (options.has("leftItems") && options.has("rightItems")) {
            html.append("<table><thead><tr><th>Match</th><th>Options</th></tr></thead><tbody>");
            JsonNode left = options.path("leftItems");
            JsonNode right = options.path("rightItems");
            int rows = Math.max(left.size(), right.size());
            for (int i = 0; i < rows; i++) {
                html.append("<tr><td>").append(i < left.size()
                        ? escape(left.get(i).path("text").asString()) : "")
                        .append("</td><td>").append(i < right.size()
                        ? escape(right.get(i).path("text").asString()) : "")
                        .append("</td></tr>");
            }
            html.append("</tbody></table>");
        }
    }

    private void appendTable(StringBuilder html, JsonNode rows) {
        html.append("<table><tbody>");
        for (JsonNode row : rows) {
            html.append("<tr>");
            for (JsonNode cell : row) {
                html.append("<td>").append(markedText(cell.path("text").asString(), cell.path("marks")))
                        .append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</tbody></table>");
    }

    private void appendAnswer(StringBuilder html, JsonNode question, JsonNode answer) {
        if (answer == null) return;
        html.append("<div class=\"marking\"><strong>Answer / marking guidance:</strong><br /><pre>")
                .append(escape(answerText(question, answer.path("answerKey"))))
                .append("</pre><strong>Marking rules:</strong><br /><pre>")
                .append(escape(objectMapper.writeValueAsString(answer.path("markingRules"))))
                .append("</pre></div>");
    }

    private String answerText(JsonNode question, JsonNode answerKey) {
        JsonNode options = question.path("options");
        return switch (question.path("questionType").asString("")) {
            case "SINGLE_CHOICE" -> choiceAnswers(options, List.of(answerKey.path("correctOptionId")));
            case "MULTIPLE_CHOICE" -> {
                ArrayList<JsonNode> correct = new ArrayList<>();
                answerKey.path("correctOptionIds").forEach(correct::add);
                yield choiceAnswers(options, correct);
            }
            case "TRUE_FALSE" -> answerKey.path("value").asString();
            case "MATCHING" -> matchingAnswers(options, answerKey.path("pairs"));
            case "ORDERING" -> orderingAnswers(options.path("items"), answerKey.path("correctOrder"));
            default -> objectMapper.writeValueAsString(answerKey);
        };
    }

    private String choiceAnswers(JsonNode options, java.util.List<JsonNode> correctIds) {
        Set<String> ids = correctIds.stream()
                .map(JsonNode::asString).collect(java.util.stream.Collectors.toSet());
        ArrayList<String> answers = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            JsonNode option = options.get(i);
            if (ids.contains(option.path("id").asString())) {
                answers.add((char) ('A' + i) + ". " + option.path("text").asString());
            }
        }
        return answers.isEmpty() ? "Unavailable" : String.join("\n", answers);
    }

    private String matchingAnswers(JsonNode options, JsonNode pairs) {
        Map<String, String> labels = new HashMap<>();
        for (String side : List.of("leftItems", "rightItems")) {
            for (JsonNode item : options.path(side)) {
                labels.put(item.path("id").asString(), item.path("text").asString());
            }
        }
        ArrayList<String> answers = new ArrayList<>();
        for (JsonNode pair : pairs) {
            String left = labels.get(pair.path("leftId").asString());
            String right = labels.get(pair.path("rightId").asString());
            if (left != null && right != null) answers.add(left + " -> " + right);
        }
        return answers.isEmpty() ? "Unavailable" : String.join("\n", answers);
    }

    private String orderingAnswers(JsonNode items, JsonNode order) {
        Map<String, String> labels = new HashMap<>();
        for (JsonNode item : items) labels.put(item.path("id").asString(), item.path("text").asString());
        ArrayList<String> answers = new ArrayList<>();
        for (JsonNode itemId : order) {
            String text = labels.get(itemId.asString());
            if (text != null) answers.add(text);
        }
        return answers.isEmpty() ? "Unavailable" : String.join("\n", answers);
    }

    private String markedText(String text, JsonNode marks) {
        String result = escape(text);
        if (marks.path("code").asBoolean()) result = "<code>" + result + "</code>";
        if (marks.path("underline").asBoolean()) result = "<u>" + result + "</u>";
        if (marks.path("italic").asBoolean()) result = "<em>" + result + "</em>";
        if (marks.path("bold").asBoolean()) result = "<strong>" + result + "</strong>";
        return result;
    }

    private String safeFont(String font) {
        return switch (font) {
            case "Arial", "Helvetica", "Times New Roman", "Georgia", "serif", "sans-serif" -> font;
            default -> "Arial";
        };
    }

    private String escape(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private byte[] render(String html) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            new PdfRendererBuilder()
                    .withHtmlContent(html, null)
                    .toStream(output)
                    .run();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("The assessment PDF could not be generated.", exception);
        }
    }
}
