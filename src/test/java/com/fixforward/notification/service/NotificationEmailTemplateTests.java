package com.fixforward.notification.service;

import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationEmailTemplateTests {

    @Test
    void allNotificationTypesRenderAndEscapeUserControlledText() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCacheable(false);

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        Context context = new Context();
        context.setVariable("title", "Update <script>alert(1)</script>");
        context.setVariable("message", "Details <img src=x onerror=alert(1)>");
        context.setVariable("notificationId", "notification-123");
        context.setVariable("createdAt", "2026-12-10T00:00:00Z");

        for (String template : List.of(
                "email/repair-job-update",
                "email/booking-update",
                "email/ai-assessment-update",
                "email/general")) {
            String rendered = engine.process(template, context);
            assertThat(rendered).contains("notification-123");
            assertThat(rendered).contains("&lt;script&gt;");
            assertThat(rendered).contains("&lt;img");
            assertThat(rendered).doesNotContain("<script>", "<img");
        }
    }
}
