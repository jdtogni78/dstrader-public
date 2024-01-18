package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.RunReport;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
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
        RunReport.log.info("Sending email: " + subject);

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
        RunReport.log.info("Sending email: " + subject);
        SendMail sendMail = new SendMail();

        Message message = sendMail.getMessage();
        sendMail.setTo(to);
        message.setSubject(subject);
        message.setText(body);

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
