package com.exammate.backend;

import com.exammate.backend.service.PdfService;
import com.exammate.backend.service.QuestionParserService;
import com.exammate.backend.dto.Question;
import com.exammate.backend.exception.ApiException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PdfAndParserServiceTest {

    private final PdfService pdfService = new PdfService();
    private final QuestionParserService parserService = new QuestionParserService();

    @Test
    void rejectsEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "paper.pdf", "application/pdf", new byte[0]);
        ApiException ex = assertThrows(ApiException.class, () -> pdfService.extractText(file));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void rejectsNonPdfExtension() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        ApiException ex = assertThrows(ApiException.class, () -> pdfService.extractText(file));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void rejectsFakePdfWithoutMagicHeader() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "not-a-pdf".getBytes(StandardCharsets.UTF_8));
        ApiException ex = assertThrows(ApiException.class, () -> pdfService.extractText(file));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void extractsTextFromValidPdf() throws Exception {
        byte[] pdfBytes = createSamplePdf(List.of(
                "PART - A",
                "1 Define normalization in DBMS.",
                "PART - B",
                "2(a) Explain BCNF with an example."
        ));
        MockMultipartFile file = new MockMultipartFile("file", "exam.pdf", "application/pdf", pdfBytes);

        String text = pdfService.extractText(file);
        assertTrue(text.contains("Define normalization"));

        List<Question> parsed = parserService.parseQuestions(text);
        assertEquals(2, parsed.size());
        assertEquals("A", parsed.get(0).getPart());
        assertEquals(2, parsed.get(0).getMarks());
        assertEquals("B", parsed.get(1).getPart());
        assertEquals(13, parsed.get(1).getMarks());
    }

    @Test
    void parsesGeneralNumberedPaperWithoutPartA() {
        String text = """
                University Mid-Term Exam
                1. Explain ACID properties in database systems. (5 marks)
                2. Compare TCP and UDP protocols. [10 marks]
                """;
        List<Question> parsed = parserService.parseQuestions(text);
        assertEquals(2, parsed.size());
        assertEquals("General", parsed.get(0).getPart());
        assertEquals(5, parsed.get(0).getMarks());
        assertEquals(10, parsed.get(1).getMarks());
    }

    @Test
    void rejectsDocumentWithNoDetectableQuestions() {
        ApiException ex = assertThrows(
                ApiException.class,
                () -> parserService.parseQuestions("Just some random syllabus notes without numbered items.")
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void rejectsCorruptedPdfAndOverPageLimitAndSanitizesFilename() throws Exception {
        MockMultipartFile corrupted = new MockMultipartFile(
                "file", "broken.pdf", "application/pdf", "%PDF-1.4\ncorrupted-garbage".getBytes(StandardCharsets.UTF_8));
        ApiException corruptedEx = assertThrows(ApiException.class, () -> pdfService.extractText(corrupted));
        assertEquals(HttpStatus.BAD_REQUEST, corruptedEx.getStatus());

        byte[] hugePagePdf;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < 101; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            hugePagePdf = out.toByteArray();
        }
        MockMultipartFile overLimit = new MockMultipartFile("file", "huge.pdf", "application/pdf", hugePagePdf);
        ApiException pageEx = assertThrows(ApiException.class, () -> pdfService.extractText(overLimit));
        assertEquals(HttpStatus.BAD_REQUEST, pageEx.getStatus());

        String longName = "../../evil\r\n/" + "a".repeat(250) + ".pdf";
        String sanitized = pdfService.sanitizeFileName(longName);
        assertTrue(sanitized.length() <= 200);
        assertTrue(sanitized.endsWith(".pdf"));
        assertFalse(sanitized.contains("/"));
        assertFalse(sanitized.contains("\r"));
    }

    private byte[] createSamplePdf(List<String> lines) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 720);
                for (String line : lines) {
                    stream.showText(line);
                    stream.newLineAtOffset(0, -18);
                }
                stream.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
