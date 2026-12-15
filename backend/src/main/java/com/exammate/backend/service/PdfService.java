package com.exammate.backend.service;

import com.exammate.backend.exception.ApiException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class PdfService {

    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L; // 10 MB
    private static final int MAX_PDF_PAGES = 100;
    private static final int MAX_FILENAME_LENGTH = 200;

    public String extractText(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please upload a non-empty PDF file.");
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "PDF file is too large. Maximum allowed size is 10 MB."
            );
        }

        String fileName = sanitizeFileName(file.getOriginalFilename());
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only PDF (.pdf) files are currently supported.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to read uploaded file.", ex);
        }

        if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The uploaded file is not a valid PDF document.");
        }

        try (PDDocument document = Loader.loadPDF(bytes)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount == 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "The uploaded PDF contains no pages.");
            }
            if (pageCount > MAX_PDF_PAGES) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "PDF exceeds the maximum supported limit of " + MAX_PDF_PAGES + " pages."
                );
            }

            PDFTextStripper stripper = new PDFTextStripper();
            String extracted = stripper.getText(document);

            if (extracted == null || extracted.isBlank()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "No selectable text was found in this PDF (it may be a scanned image)."
                );
            }

            return extracted;
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Unable to extract text from the PDF. The file may be corrupted or encrypted.",
                    ex
            );
        }
    }

    public String sanitizeFileName(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "question-paper.pdf";
        }
        String normalized = originalFilename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        baseName = baseName.replaceAll("[\\p{Cntrl}]", "").trim();
        if (baseName.length() > MAX_FILENAME_LENGTH) {
            int dotIndex = baseName.lastIndexOf('.');
            if (dotIndex > 0 && baseName.length() - dotIndex <= 10) {
                String ext = baseName.substring(dotIndex);
                baseName = baseName.substring(0, MAX_FILENAME_LENGTH - ext.length()) + ext;
            } else {
                baseName = baseName.substring(0, MAX_FILENAME_LENGTH);
            }
        }
        return baseName.isEmpty() ? "question-paper.pdf" : baseName;
    }
}
