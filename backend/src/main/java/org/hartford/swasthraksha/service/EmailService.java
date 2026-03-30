package org.hartford.swasthraksha.service;

import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Properties;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Autowired
    private Gmail gmail;

    @Autowired
    private TemplateEngine templateEngine;

    @Async
    public void sendPolicyConfirmationEmail(String toAddress, String userName, String policyNumber, Double amount, Integer duration) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("policyNumber", policyNumber);
            context.setVariable("amount", amount);
            context.setVariable("duration", duration);
            String htmlContent = templateEngine.process("emails/policy-confirmation", context);
            sendEmailInternal(toAddress, "Your Health Insurance Policy Confirmation", htmlContent);
            log.info("Policy confirmation email sent successfully to {}", toAddress);
        } catch (Exception e) {
            log.error("Failed to send policy confirmation email to {}", toAddress, e);
        }
    }

    @Async
    public void sendWelcomeEmail(String toAddress, String userName) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            String htmlContent = templateEngine.process("emails/welcome", context);
            sendEmailInternal(toAddress, "Welcome to Swasthraksha!", htmlContent);
            log.info("Welcome email sent successfully to {}", toAddress);
        } catch (Exception e) {
            log.error("Failed to send welcome email to {}", toAddress, e);
        }
    }

    @Async
    public void sendCredentialsEmail(String toAddress, String userName, String emailAddress, String rawPassword, String roleName) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("emailAddress", emailAddress);
            context.setVariable("rawPassword", rawPassword);
            context.setVariable("roleName", roleName);
            String htmlContent = templateEngine.process("emails/credentials", context);
            sendEmailInternal(toAddress, "Your Swasthraksha Staff Credentials", htmlContent);
            log.info("Credentials email sent successfully to {}", toAddress);
        } catch (Exception e) {
            log.error("Failed to send credentials email to {}", toAddress, e);
        }
    }

    @Async
    public void sendClaimStatusUpdateEmail(String toAddress, String userName, String claimNumber, String status, Double approvedAmount, String rejectionReason) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("claimNumber", claimNumber);
            context.setVariable("status", status);
            context.setVariable("approvedAmount", approvedAmount != null ? approvedAmount : 0.0);
            context.setVariable("rejectionReason", rejectionReason);
            String htmlContent = templateEngine.process("emails/claim-status", context);
            sendEmailInternal(toAddress, "Update on your Claim: " + claimNumber, htmlContent);
            log.info("Claim status email sent successfully to {}", toAddress);
        } catch (Exception e) {
            log.error("Failed to send claim status email to {}", toAddress, e);
        }
    }

    private void sendEmailInternal(String toAddress, String subject, String htmlContent) throws Exception {
        Properties props = new Properties();
        Session session = Session.getDefaultInstance(props, null);

        MimeMessage email = new MimeMessage(session);
        email.setFrom(new InternetAddress("me"));
        email.addRecipient(jakarta.mail.Message.RecipientType.TO, new InternetAddress(toAddress));
        email.setSubject(subject);
        email.setContent(htmlContent, "text/html; charset=utf-8");

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        email.writeTo(buffer);
        byte[] bytes = buffer.toByteArray();
        String encodedEmail = Base64.getUrlEncoder().encodeToString(bytes);

        Message message = new Message();
        message.setRaw(encodedEmail);

        gmail.users().messages().send("me", message).execute();
    }

    @Async
    public void sendApplicationRejectionEmail(String toAddress, String userName, String applicationNumber, String rejectionReason) {
        try {
            Context context = new Context();
            context.setVariable("userName", userName);
            context.setVariable("applicationNumber", applicationNumber);
            context.setVariable("rejectionReason", rejectionReason);
            String htmlContent = templateEngine.process("emails/application-rejection", context);
            sendEmailInternal(toAddress, "Update on your Application: " + applicationNumber, htmlContent);
            log.info("Application rejection email sent successfully to {}", toAddress);
        } catch (Exception e) {
            log.error("Failed to send application rejection email to {}", toAddress, e);
        }
    }
}
