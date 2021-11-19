package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.utils.SendMail;
import org.testng.annotations.Test;

import javax.mail.MessagingException;
import javax.mail.Multipart;
import javax.mail.internet.MimeMultipart;
import java.io.FileNotFoundException;

@Test
public class TestSendMail {

    public void testEmptyFiles() throws MessagingException, FileNotFoundException {
        Multipart multipart = new MimeMultipart();
        String[] filenames = null;
        SendMail.addMultipleFiles(multipart, filenames);
        filenames = new String[]{};
        SendMail.addMultipleFiles(multipart, filenames);
    }

    @Test(expectedExceptions = FileNotFoundException.class)
    public void testFileIssues() throws MessagingException, FileNotFoundException {
        Multipart multipart = new MimeMultipart();
        String[] filenames = null;
        filenames = new String[]{"test"};
        SendMail.addMultipleFiles(multipart, filenames);
    }
}
