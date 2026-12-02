package mz.org.fgh.util;


import io.micronaut.context.env.Environment;
import io.micronaut.core.io.ResourceLoader;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

@Singleton
public class EmailService {

    private static final Logger LOG = LoggerFactory.getLogger(EmailService.class);

    private final Environment environment;
    private final ResourceLoader resourceLoader;

    @Inject
    public EmailService(Environment environment, ResourceLoader resourceLoader) {
        this.environment = environment;
        this.resourceLoader = resourceLoader;
    }

    /**
     * Envia um e-mail HTML através do servidor SMTP configurado (por omissão o CorreioGOV / MISAU:
     * smtp.correio.gov.mz, porta 587, STARTTLS).
     */
    public void sendEmail(String to, String subject, String text) throws MessagingException {
        String prefix = "micronaut.email.mailer.smtp.";
        String username = environment.getProperty(prefix + "username", String.class).orElse("");
        String password = environment.getProperty(prefix + "password", String.class).orElse("");
        String host = environment.getProperty(prefix + "host", String.class).orElse("");
        int port = environment.getProperty(prefix + "port", Integer.class).orElse(587);
        boolean tls = environment.getProperty(prefix + "tls", Boolean.class).orElse(true);
        boolean ssl = environment.getProperty(prefix + "ssl", Boolean.class).orElse(false);
        String fromName = environment.getProperty(prefix + "from-name", String.class).orElse("");
        String timeout = String.valueOf(environment.getProperty(prefix + "timeout-ms", Integer.class).orElse(30000));

        if (host.isBlank() || username.isBlank()) {
            throw new MessagingException("Configuração SMTP incompleta: defina MENTORING_SMTP_HOST e MENTORING_NOTIFICATION_EMAIL");
        }
        if (to == null || to.isBlank()) {
            throw new MessagingException("Destinatário do e-mail não informado");
        }

        Properties props = new Properties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        props.put("mail.smtp.connectiontimeout", timeout);
        props.put("mail.smtp.timeout", timeout);
        props.put("mail.smtp.writetimeout", timeout);
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.smtp.ssl.trust", host);
        if (ssl) {
            // SSL implícito (ex.: porta 465)
            props.put("mail.smtp.ssl.enable", "true");
        } else if (tls) {
            // STARTTLS (CorreioGOV: porta 587)
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });

        MimeMessage message = new MimeMessage(session);
        try {
            message.setFrom(fromName.isBlank()
                    ? new InternetAddress(username)
                    : new InternetAddress(username, fromName, StandardCharsets.UTF_8.name()));
        } catch (UnsupportedEncodingException e) {
            message.setFrom(new InternetAddress(username));
        }
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to));
        message.setSubject(subject, StandardCharsets.UTF_8.name());
        message.setSentDate(new Date());
        message.setContent(text, "text/html; charset=UTF-8");

        try {
            Transport.send(message);
            LOG.info("E-mail '{}' enviado para {} via {}:{}", subject, to, host, port);
        } catch (MessagingException e) {
            LOG.error("Falha ao enviar e-mail '{}' para {} via {}:{} - {}", subject, to, host, port, e.getMessage());
            throw e;
        }
    }

    public String loadHtmlTemplate(String templateName) throws Exception {
        try (InputStream inputStream = getClass().getResourceAsStream("/templates/" + templateName + ".html")) {
            if (inputStream == null) {
                throw new IOException("Template file not found: " + templateName);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining(System.lineSeparator()));
            }
        }
    }

    public String populateTemplateVariables(String htmlTemplate, Map<String, String> variables) {
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            htmlTemplate = htmlTemplate.replace("${" + entry.getKey() + "}", entry.getValue());
        }
        return htmlTemplate;
    }
    public String populateTemplateVariablesList(String htmlTemplate, Map<String, List<String>> variables) {
        for (Map.Entry<String, List<String>> entry : variables.entrySet()) {

            for (String value : entry.getValue()){
                htmlTemplate = htmlTemplate.replace( ("${" + entry.getKey() + "}"), value);
            }

        }
        return htmlTemplate;
    }
}
