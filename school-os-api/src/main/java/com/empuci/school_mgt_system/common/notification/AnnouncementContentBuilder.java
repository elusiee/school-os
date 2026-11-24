package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Renders an announcement ONCE per worker pass: {{placeholders}} are filled in
 * at send time (so a draft sent next week says next week's date), and the
 * e-mail body is compiled once and reused for every recipient.
 */
@Component
@RequiredArgsConstructor
public class AnnouncementContentBuilder {

    private static final Pattern HTML_TAG = Pattern.compile("<\\s*/?\\s*[a-zA-Z][^>]*>");

    private static final Safelist EMAIL_HTML = Safelist.none()
            .addTags("p", "br", "strong", "b", "em", "i", "u", "s",
                    "ul", "ol", "li", "a", "h2", "h3", "blockquote", "hr")
            .addAttributes("a", "href", "title", "target")
            .addProtocols("a", "href", "http", "https", "mailto");

    private final TemplateVariableRenderer variableRenderer;
    private final TemplateEngine templateEngine;

    /**
     * @param subject      e-mail subject
     * @param emailBody    compiled e-mail body (null when the channel has no e-mail)
     * @param emailIsHtml  whether emailBody is HTML
     * @param title        rendered title (used for in-app notifications)
     * @param textMessage  plain text for SMS / WhatsApp / in-app
     */
    public record PreparedContent(
            String subject,
            String emailBody,
            boolean emailIsHtml,
            String title,
            String textMessage
    ) {}

    public PreparedContent build(AnnouncementBroadcast broadcast) {
        Organization organization = broadcast.getOrganization();
        Branch branch = broadcast.getBranch();

        String senderName = broadcast.getCreatedBy() == null
                ? null
                : (safe(broadcast.getCreatedBy().getFirstName()) + " "
                + safe(broadcast.getCreatedBy().getLastName())).trim();

        Map<String, Object> systemVariables = variableRenderer.buildSystemVariables(
                organization.getName(),
                organization.getAddress(),
                branch == null ? "" : branch.getName(),
                senderName
        );
        Map<String, Object> merged = variableRenderer.mergeVariables(
                systemVariables,
                broadcast.getCustomVariables()
        );

        String title;
        String message;
        try {
            title = variableRenderer.renderText(broadcast.getTitle(), merged);
            message = variableRenderer.renderText(broadcast.getMessage(), merged);
        } catch (IllegalArgumentException e) {
            // e.g. "Unknown template variable: x" - retrying will never fix this.
            throw new AnnouncementDeliveryException(e.getMessage(), e);
        }

        String textMessage = looksLikeHtml(message) ? Jsoup.parse(message).text() : message;

        MessageChannel channel = broadcast.getChannel();
        boolean needsEmail = channel == MessageChannel.EMAIL || channel == MessageChannel.ALL;
        if (!needsEmail) {
            return new PreparedContent(title, null, false, title, textMessage);
        }

        String templateName = broadcast.getEmailTemplateName();
        EmailContext emailContext = resolveEmailContext(templateName);
        String subject = (title != null && !title.isBlank())
                ? title
                : emailContext.getDefaultSubject();

        String body;
        boolean html;
        try {
            if (templateName != null && !templateName.isBlank()) {
                Context context = buildThymeleafContext(broadcast, organization, merged, title, message);
                body = templateEngine.process("email/" + emailContext.getTemplateName(), context);
                html = true;
            } else if (looksLikeHtml(message)) {
                body = Jsoup.clean(message, "", EMAIL_HTML,
                        new Document.OutputSettings().prettyPrint(false));
                html = true;
            } else {
                body = message == null ? "" : message;
                html = false;
            }
        } catch (RuntimeException e) {
            throw new AnnouncementDeliveryException(
                    "Could not render e-mail template: " + e.getMessage(), e);
        }

        return new PreparedContent(subject, body, html, title, textMessage);
    }

    private EmailContext resolveEmailContext(String templateName) {
        if (templateName != null) {
            for (EmailContext candidate : EmailContext.values()) {
                if (candidate.getTemplateName().equalsIgnoreCase(templateName.trim())) {
                    return candidate;
                }
            }
        }
        return EmailContext.CUSTOM_NOTIFICATION;
    }

    private Context buildThymeleafContext(
            AnnouncementBroadcast broadcast,
            Organization organization,
            Map<String, Object> merged,
            String title,
            String message
    ) {
        Map<String, Object> variables = broadcast.getTemplateVariables() != null
                ? new HashMap<>(broadcast.getTemplateVariables())
                : new HashMap<>();

        for (Map.Entry<String, Object> entry : new HashMap<>(variables).entrySet()) {
            if (!(entry.getValue() instanceof String value)) {
                continue;
            }
            if ("customHtmlContent".equals(entry.getKey())) {
                variables.put(entry.getKey(), variableRenderer.renderHtml(value, merged));
            } else {
                variables.put(entry.getKey(), variableRenderer.renderText(value, merged));
            }
        }

        variables.putAll(merged);

        if (organization != null) {
            variables.put("schoolName", organization.getName());
            variables.put("schoolAddress",
                    organization.getAddress() == null ? "" : organization.getAddress());
        }

        variables.put("emailSubject", title);
        variables.put("announcementHeader", variables.getOrDefault("announcementHeader", title));
        variables.put("renderedMessage", message);

        sanitizeVariables(variables);

        Context context = new Context();
        context.setVariables(variables);
        return context;
    }

    /** Same rules the old NotificationService applied. */
    private static void sanitizeVariables(Map<String, Object> vars) {
        if (vars.get("customHtmlContent") instanceof String html && !html.isBlank()) {
            vars.put("customHtmlContent", Jsoup.clean(
                    html, "", EMAIL_HTML,
                    new Document.OutputSettings().prettyPrint(false)));
        }

        for (String key : List.of("actionButtonUrl", "portalCalendarUrl", "portalRsvpUrl")) {
            if (vars.get(key) instanceof String url
                    && !url.isBlank()
                    && !url.matches("(?i)^https?://.+")) {
                vars.remove(key);
            }
        }

        for (String key : List.of("announcementHeader", "alertHeadline")) {
            if (vars.get(key) instanceof String text && !text.isBlank()) {
                vars.put(key, Jsoup.clean(text, Safelist.none()));
            }
        }
    }

    static boolean looksLikeHtml(String value) {
        return value != null && HTML_TAG.matcher(value).find();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
