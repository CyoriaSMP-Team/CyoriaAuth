/*
 * Decompiled with CFR 0.152.
 */
package site.cyoria.authmefix.core;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.logging.Logger;
import site.cyoria.authmefix.core.Settings;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

public final class SmtpMailer {
    private final Settings.MailSettings settings;
    private final Logger log;

    public SmtpMailer(Settings.MailSettings settings, Logger log) {
        this.settings = settings;
        this.log = log;
    }

    public boolean configured() {
        return this.settings.enabled() && !this.settings.host().isBlank() && !this.settings.from().isBlank();
    }

    public static boolean isValidAddress(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            InternetAddress address = new InternetAddress(value, true);
            address.validate();
            String normalized = address.getAddress();
            int at = normalized.lastIndexOf(64);
            String domain = at < 0 ? "" : normalized.substring(at + 1);
            return normalized.equals(value) && domain.contains(".") && !domain.startsWith(".") && !domain.endsWith(".");
        }
        catch (AddressException ignored) {
            return false;
        }
    }

    static Properties mailProperties(Settings.MailSettings settings) {
        Properties properties = new Properties();
        properties.setProperty("mail.smtp.host", settings.host());
        properties.setProperty("mail.smtp.port", Integer.toString(settings.port()));
        properties.setProperty("mail.smtp.auth", Boolean.toString(!settings.username().isBlank()));
        properties.setProperty("mail.smtp.connectiontimeout", "10000");
        properties.setProperty("mail.smtp.timeout", "10000");
        properties.setProperty("mail.smtp.writetimeout", "10000");
        switch (settings.port()) {
            case 25: {
                if (!settings.port25UseTls()) break;
                properties.setProperty("mail.smtp.starttls.enable", "true");
                break;
            }
            case 465: {
                properties.setProperty("mail.smtp.ssl.enable", "true");
                break;
            }
            case 587: {
                properties.setProperty("mail.smtp.starttls.enable", "true");
                properties.setProperty("mail.smtp.starttls.required", "true");
                break;
            }
            default: {
                properties.setProperty("mail.smtp.starttls.enable", "true");
                properties.setProperty("mail.smtp.starttls.required", "true");
            }
        }
        if (settings.port() != 25 || settings.port25UseTls()) {
            properties.setProperty("mail.smtp.ssl.checkserveridentity", Boolean.toString(settings.checkServerIdentity()));
        }
        if (!settings.oauth2Token().isBlank()) {
            properties.setProperty("mail.smtp.auth.mechanisms", "XOAUTH2");
            properties.setProperty("mail.smtp.sasl.enable", "true");
            properties.setProperty("mail.smtp.sasl.mechanisms", "XOAUTH2");
            properties.setProperty("mail.smtp.auth.login.disable", "true");
            properties.setProperty("mail.smtp.auth.plain.disable", "true");
        }
        return properties;
    }

    public void sendVerification(String email, String code) {
        if (!this.configured()) {
            throw new IllegalStateException("SMTP is not configured in AuthMe.");
        }
        if (!SmtpMailer.isValidAddress(email)) {
            throw new IllegalArgumentException("Invalid email address.");
        }
        final String credential = this.settings.oauth2Token().isBlank() ? this.settings.password() : this.settings.oauth2Token();
        Authenticator authenticator = this.settings.username().isBlank() ? null : new Authenticator(){
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(SmtpMailer.this.settings.username(), credential);
            }
        };
        try {
            Thread.currentThread().setContextClassLoader(SmtpMailer.class.getClassLoader());
            Session session = Session.getInstance(SmtpMailer.mailProperties(this.settings), authenticator);
            MimeMessage message = new MimeMessage(session);
            String senderName = this.settings.senderName().isBlank() ? this.settings.from() : this.settings.senderName();
            ((Message)message).setFrom(new InternetAddress(this.settings.from(), senderName, StandardCharsets.UTF_8.name()));
            ((Message)message).setRecipients(Message.RecipientType.TO, InternetAddress.parse(email, true));
            ((Message)message).setSubject("Your AuthMeFIX verification code");
            message.setText("Your verification code is: " + code + "\n\nIt expires soon. If you did not request it, ignore this email.");
            Transport.send(message);
        }
        catch (UnsupportedEncodingException | MessagingException e) {
            this.log.warning("Could not send AuthMeFIX verification email: " + e.getMessage());
            throw new IllegalStateException("Could not send verification email.");
        }
    }
}
