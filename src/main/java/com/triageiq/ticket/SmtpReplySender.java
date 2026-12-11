package com.triageiq.ticket;

import java.util.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

@Component
public class SmtpReplySender {
    private final JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
    private final boolean enabled;
    private final boolean authentication;
    private final String username;
    private final String password;
    private final String from;

    public SmtpReplySender(
            @Value("${triageiq.delivery.email.enabled:false}") boolean enabled,
            @Value("${triageiq.delivery.email.host:}") String host,
            @Value("${triageiq.delivery.email.port:587}") int port,
            @Value("${triageiq.delivery.email.username:}") String username,
            @Value("${triageiq.delivery.email.password:}") String password,
            @Value("${triageiq.delivery.email.from:}") String from,
            @Value("${triageiq.delivery.email.auth:true}") boolean authentication,
            @Value("${triageiq.delivery.email.starttls:true}") boolean startTls) {
        this.enabled = enabled;
        this.authentication = authentication;
        this.username = username;
        this.password = password;
        this.from = from;
        if (enabled) {
            if (host == null || host.isBlank() || port < 1 || port > 65_535
                    || from == null || from.isBlank()) {
                throw new IllegalStateException(
                        "Enabled SMTP delivery requires a host, valid port, and sender address");
            }
            if (authentication && ((username == null || username.isBlank())
                    || password == null || password.isBlank())) {
                throw new IllegalStateException(
                        "SMTP authentication requires a username and password");
            }
            mailSender.setHost(host);
            mailSender.setPort(port);
            mailSender.setUsername(username);
            mailSender.setPassword(password);
            Properties properties = mailSender.getJavaMailProperties();
            properties.put("mail.smtp.auth", Boolean.toString(authentication));
            properties.put("mail.smtp.starttls.enable", Boolean.toString(startTls));
            properties.put("mail.smtp.connectiontimeout", "10000");
            properties.put("mail.smtp.timeout", "10000");
            properties.put("mail.smtp.writetimeout", "10000");
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public void send(String recipient, String ticketId, String approvedReply) {
        sendMessage(recipient, "Support reply for ticket " + ticketId, approvedReply);
    }

    public void sendMessage(String recipient, String subject, String body) {
        if (!enabled) {
            throw new IllegalStateException("SMTP email delivery is disabled");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
