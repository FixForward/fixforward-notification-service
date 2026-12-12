package com.fixforward.notification.service;

import com.fixforward.notification.domain.Notification;
import com.fixforward.notification.domain.NotificationChannel;
import com.fixforward.notification.domain.NotificationType;
import com.fixforward.notification.domain.RecipientType;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templatemode.TemplateMode;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailNotificationSenderSmtpIntegrationTests {

    @Test
    void rendersAndDeliversRepairJobEmailThroughRealSmtpServer() throws Exception {
        GreenMail smtp = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));
        smtp.start();
        try {
            JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
            mailSender.setHost("127.0.0.1");
            mailSender.setPort(smtp.getSmtp().getPort());
            mailSender.setDefaultEncoding("UTF-8");

            ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
            resolver.setPrefix("templates/");
            resolver.setSuffix(".html");
            resolver.setTemplateMode(TemplateMode.HTML);
            SpringTemplateEngine templateEngine = new SpringTemplateEngine();
            templateEngine.setTemplateResolver(resolver);

            EmailNotificationSender sender = new EmailNotificationSender(
                    mailSender, templateEngine, "no-reply@fixforward.local");
            Notification notification = new Notification(
                    UUID.randomUUID(),
                    RecipientType.CUSTOMER,
                    NotificationType.REPAIR_JOB_UPDATE,
                    NotificationChannel.EMAIL,
                    "Repair progress updated",
                    "Your repair has moved from BOOKING_CONFIRMED to TECHNICIAN_ASSIGNED.");

            sender.send(notification, "customer@example.test");

            assertTrue(smtp.waitForIncomingEmail(5_000, 1), "SMTP server should receive one email");
            MimeMessage[] received = smtp.getReceivedMessages();
            assertEquals(1, received.length);
            assertEquals("Repair progress updated", received[0].getSubject());
            assertEquals("customer@example.test", received[0].getAllRecipients()[0].toString());
            assertEquals("no-reply@fixforward.local", received[0].getFrom()[0].toString());
            assertThat(GreenMailUtil.getBody(received[0]))
                    .contains("Your repair has moved from BOOKING_CONFIRMED to TECHNICIAN_ASSIGNED.");
            assertThat(allText(received[0])).contains("Repair progress updated");
        } finally {
            smtp.stop();
        }
    }

    private static String allText(Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof Multipart multipart) {
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < multipart.getCount(); index++) {
                text.append(allText(multipart.getBodyPart(index)));
            }
            return text.toString();
        }
        return "";
    }
}
