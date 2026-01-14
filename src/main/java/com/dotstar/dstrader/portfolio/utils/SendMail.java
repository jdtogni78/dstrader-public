package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.RunReport;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Properties;

import javax.activation.DataHandler;
import javax.activation.FileDataSource;
import javax.mail.BodyPart;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.Multipart;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.*;

public class SendMail {
    static Logger log = LogManager.getLogger("SendMail");

    private final Session session;
    private final MimeMessage message;
    private final Properties properties;

    public SendMail() throws IOException, MessagingException {
        properties = new Properties();
        InputStream in = new FileInputStream("mail.properties");
        properties.load(in);

        session = getGMailSession();
        message = new MimeMessage(session);
        message.setFrom(new InternetAddress(properties.getProperty("mail.from")));
    }

    public static void sendMail(String[] to, String subject, String body, String[] filenames) throws MessagingException, IOException {
        RunReport.info("Sending email: " + subject);

        SendMail sendMail = new SendMail();
        Multipart multipart = new MimeMultipart();

        multipart.addBodyPart(createText(body));
        addMultipleFiles(multipart, filenames);

        Message message = sendMail.getMessage();
        sendMail.setTo(to);
        message.setSubject(subject);
        message.setContent(multipart);

        sendMail.send(message);
    }


    public static void sendMail(String[] to, String subject, String body) throws MessagingException, IOException {
        RunReport.info("Sending email: " + subject);
        SendMail sendMail = new SendMail();

        Message message = sendMail.getMessage();
        sendMail.setTo(to);
        message.setSubject(subject);
        message.setText(body);

        sendMail.send(message);
    }

    /**
     * Send HTML email with attachments.
     */
    public static void sendHtmlMail(String[] to, String subject, String htmlBody, String[] filenames)
            throws MessagingException, IOException {
        sendHtmlMail(to, subject, htmlBody, filenames, null, null);
    }

    /**
     * Send HTML email with attachments and an inline image.
     * @param inlineImagePath Path to image file to embed inline
     * @param inlineImageCid Content-ID for the inline image (referenced in HTML as cid:xxx)
     */
    public static void sendHtmlMail(String[] to, String subject, String htmlBody, String[] filenames,
                                    String inlineImagePath, String inlineImageCid)
            throws MessagingException, IOException {
        RunReport.info("Sending HTML email: " + subject);

        SendMail sendMail = new SendMail();

        // Create multipart/related for inline images, wrapped in multipart/mixed for attachments
        MimeMultipart mixedMultipart = new MimeMultipart("mixed");

        // Create the multipart/related part for HTML + inline images
        MimeMultipart relatedMultipart = new MimeMultipart("related");

        // HTML body part
        BodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(htmlBody, "text/html; charset=utf-8");
        relatedMultipart.addBodyPart(htmlPart);

        // Add inline image if provided
        if (inlineImagePath != null && inlineImageCid != null) {
            java.io.File imageFile = new java.io.File(inlineImagePath);
            if (imageFile.exists()) {
                MimeBodyPart imagePart = new MimeBodyPart();
                FileDataSource fds = new FileDataSource(imageFile);
                imagePart.setDataHandler(new DataHandler(fds));
                imagePart.setHeader("Content-ID", "<" + inlineImageCid + ">");
                imagePart.setDisposition(MimeBodyPart.INLINE);
                imagePart.setFileName(imageFile.getName());
                relatedMultipart.addBodyPart(imagePart);
                log.debug("Adding inline image: " + inlineImagePath + " with CID: " + inlineImageCid);
            }
        }

        // Wrap the related part in a body part and add to mixed
        MimeBodyPart relatedBodyPart = new MimeBodyPart();
        relatedBodyPart.setContent(relatedMultipart);
        mixedMultipart.addBodyPart(relatedBodyPart);

        // Add regular attachments (excluding the inline image)
        if (filenames != null) {
            for (String filename : filenames) {
                if (inlineImagePath != null && filename.equals(inlineImagePath)) {
                    continue; // Skip the inline image from regular attachments
                }
                java.io.File file = new java.io.File(filename);
                if (file.exists()) {
                    mixedMultipart.addBodyPart(createFileAttachment(filename));
                    log.debug("Adding attachment: " + filename);
                }
            }
        }

        Message message = sendMail.getMessage();
        sendMail.setTo(to);
        message.setSubject(subject);
        message.setContent(mixedMultipart);

        sendMail.send(message);
    }

    /**
     * Send HTML email with multiple inline images.
     * @param inlineImages Map of symbol -> image path (CID will be "chart-SYMBOL")
     */
    public static void sendHtmlMailWithInlineImages(String[] to, String subject, String htmlBody,
                                                     String[] filenames, Map<String, String> inlineImages)
            throws MessagingException, IOException {
        RunReport.info("Sending HTML email with " + (inlineImages != null ? inlineImages.size() : 0) + " inline images: " + subject);

        SendMail sendMail = new SendMail();

        // Create multipart/related for inline images, wrapped in multipart/mixed for attachments
        MimeMultipart mixedMultipart = new MimeMultipart("mixed");

        // Create the multipart/related part for HTML + inline images
        MimeMultipart relatedMultipart = new MimeMultipart("related");

        // HTML body part
        BodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(htmlBody, "text/html; charset=utf-8");
        relatedMultipart.addBodyPart(htmlPart);

        // Add inline images
        if (inlineImages != null) {
            for (Map.Entry<String, String> entry : inlineImages.entrySet()) {
                String symbol = entry.getKey();
                String imagePath = entry.getValue();
                java.io.File imageFile = new java.io.File(imagePath);

                if (imageFile.exists()) {
                    MimeBodyPart imagePart = new MimeBodyPart();
                    FileDataSource fds = new FileDataSource(imageFile);
                    imagePart.setDataHandler(new DataHandler(fds));
                    imagePart.setHeader("Content-ID", "<chart-" + symbol + ">");
                    imagePart.setDisposition(MimeBodyPart.INLINE);
                    imagePart.setFileName(imageFile.getName());
                    relatedMultipart.addBodyPart(imagePart);
                    log.debug("Adding inline image for " + symbol + ": " + imagePath);
                }
            }
        }

        // Wrap the related part in a body part and add to mixed
        MimeBodyPart relatedBodyPart = new MimeBodyPart();
        relatedBodyPart.setContent(relatedMultipart);
        mixedMultipart.addBodyPart(relatedBodyPart);

        // Add regular attachments
        if (filenames != null) {
            for (String filename : filenames) {
                java.io.File file = new java.io.File(filename);
                if (file.exists()) {
                    mixedMultipart.addBodyPart(createFileAttachment(filename));
                    log.debug("Adding attachment: " + filename);
                }
            }
        }

        Message message = sendMail.getMessage();
        sendMail.setTo(to);
        message.setSubject(subject);
        message.setContent(mixedMultipart);

        sendMail.send(message);
    }

    /**
     * Send HTML email without attachments.
     */
    public static void sendHtmlMail(String[] to, String subject, String htmlBody)
            throws MessagingException, IOException {
        RunReport.info("Sending HTML email: " + subject);
        SendMail sendMail = new SendMail();

        Message message = sendMail.getMessage();
        sendMail.setTo(to);
        message.setSubject(subject);
        message.setContent(htmlBody, "text/html; charset=utf-8");

        sendMail.send(message);
    }


    public static void addMultipleFiles(Multipart multipart, String[] filenames) throws MessagingException, FileNotFoundException {
        int count = 0;
        if (filenames != null) {
            for (String filename : filenames) {
                multipart.addBodyPart(createFileAttachment(filename));
                log.debug("Adding attachment " + filename);
                count++;
            }
        }
        log.debug("Added " + count + " files to email");
    }

    private void setTo(String[] to) throws MessagingException {
        InternetAddress[] toAddress = new InternetAddress[to.length];

        // To get the array of addresses
        for( int i = 0; i < to.length; i++ ) {
            toAddress[i] = new InternetAddress(to[i]);
        }

        for (InternetAddress address : toAddress) {
            message.addRecipient(Message.RecipientType.TO, address);
        }
    }

    private Session getGMailSession() {
        Properties props = System.getProperties();
        props.put("mail.smtp.host", properties.getProperty("mail.smtp.host"));
        props.put("mail.smtp.port", properties.getProperty("mail.smtp.port"));
        props.put("mail.smtp.user", properties.getProperty("mail.smtp.user"));
        props.put("mail.smtp.password", properties.getProperty("mail.smtp.password"));
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.auth", "true");
        // NOTE: Need to authorize google to use less secure apps
        props.put("mail.smtp.ssl.protocols", "TLSv1.2");

        Session session = Session.getDefaultInstance(props);
        return session;
    }


    private void send(Message message) throws MessagingException {
        Transport transport = session.getTransport("smtp");
        transport.connect(session.getProperty("mail.smtp.host"),
                session.getProperty("mail.smtp.user"),
                session.getProperty("mail.smtp.password"));
        transport.sendMessage(message, message.getAllRecipients());
        transport.close();
//        Transport.send(message);
    }

    public MimeMessage getMessage() {
        return message;
    }

    private static BodyPart createText(String body) throws MessagingException {
        BodyPart messageBodyPart = new MimeBodyPart();
        messageBodyPart.setText(body);
        return messageBodyPart;
    }

    private static BodyPart createFileAttachment(String filename) throws MessagingException, FileNotFoundException {
        BodyPart messageBodyPart = new MimeBodyPart();
        FileDataSource source = new FileDataSource(filename);
        if (source.getFile().exists()) {
            messageBodyPart.setDataHandler(new DataHandler(source));
            messageBodyPart.setFileName(filename);
        } else {
            throw new FileNotFoundException(filename);
        }
        return messageBodyPart;
    }

    public static void main(String[] args) {
        String[] to = {"redacted2@users.noreply", "redacted1@users.noreply"};
        String[] filenames = {"logs/run_report.log", "logs/dstrader.log"};
        String body = "This is message body";
        String subject = "Testing Subject";

        try {
            // Create a multipart message
            sendMail(to, subject, body, filenames);
            sendMail(to, subject, body);

            log.info("Sent message successfully....");

        } catch (MessagingException | IOException e) {
            throw new RuntimeException(e);
        }
    }

}
