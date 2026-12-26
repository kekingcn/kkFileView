package cn.keking.service.impl;

import cn.keking.config.ConfigConstants;
import cn.keking.model.FileAttribute;
import cn.keking.model.FileType;
import cn.keking.service.FileHandlerService;
import cn.keking.service.FilePreview;
import cn.keking.service.OfficeToPdfService;
import org.jodconverter.core.office.OfficeException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ui.ExtendedModelMap;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OfficeConcurrentPreviewTests {
    private static final String SOURCE = "https://example.org/reports/test.docx";
    private static final String OUTPUT = "testdocx.pdf";
    private final FileHandlerService files = mock(FileHandlerService.class);
    private final OfficeToPdfService converter = mock(OfficeToPdfService.class);
    private final OfficeFilePreviewImpl preview = new OfficeFilePreviewImpl(files, converter, new OtherFilePreviewImpl(), null);
    private final Boolean previousCache = ConfigConstants.isCacheEnabled();
    private final Boolean previousDelete = ConfigConstants.getDeleteSourceFile();
    private final String previousDir = ConfigConstants.getFileDir();
    private final String previousWeb = ConfigConstants.getOfficeTypeWeb();

    @BeforeEach
    void configure(@TempDir Path temp) {
        ConfigConstants.setFileDirValue(temp.toString());
        ConfigConstants.setOfficeTypeWebValue("web");
        ConfigConstants.setCacheEnabledValueValue(true);
        ConfigConstants.setDeleteSourceFileValue(false);
    }

    @AfterEach
    void restore() {
        ConfigConstants.setFileDirValue(previousDir);
        ConfigConstants.setOfficeTypeWebValue(previousWeb);
        ConfigConstants.setCacheEnabledValueValue(previousCache);
        ConfigConstants.setDeleteSourceFileValue(previousDelete);
    }

    private String open(String url) {
        FileAttribute file = new FileAttribute(FileType.OFFICE, "docx", "test.docx", url, "pdf");
        file.setCacheName(OUTPUT);
        file.setOutFilePath(ConfigConstants.getFileDir() + OUTPUT);
        file.setSkipDownLoad(true);
        return preview.filePreviewHandle(url, new ExtendedModelMap(), file);
    }

    @Test
    void duplicateRequestsWaitForOneConversionThenUseTheCache() throws Exception {
        CountDownLatch converting = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> {
            converting.countDown();
            assertTrue(release.await(10, TimeUnit.SECONDS));
            return null;
        }).doNothing().when(converter).openOfficeToPDF(any(), any(), any());

        try (var pool = Executors.newSingleThreadExecutor()) {
            var first = pool.submit(() -> open(SOURCE));
            try {
                assertTrue(converting.await(10, TimeUnit.SECONDS));
                assertEquals(FilePreview.WAITING_FILE_PREVIEW_PAGE, open(SOURCE));
                assertEquals(FilePreview.WAITING_FILE_PREVIEW_PAGE, open(SOURCE));
                verify(converter).openOfficeToPDF(any(), any(), any());
                // A matching basename alone does not identify this request.
                assertEquals(FilePreview.PDF_FILE_PREVIEW_PAGE, open("https://other.example/test.docx"));
            } finally {
                release.countDown();
            }
            assertEquals(FilePreview.PDF_FILE_PREVIEW_PAGE, first.get(10, TimeUnit.SECONDS));
            when(files.listConvertedFiles()).thenReturn(Map.of(OUTPUT, OUTPUT));
            assertEquals(FilePreview.PDF_FILE_PREVIEW_PAGE, open(SOURCE));
            verify(converter, times(2)).openOfficeToPDF(any(), any(), any());
        }
    }

    @Test
    void failureReleasesTheConversionSlot() throws Exception {
        doThrow(new OfficeException("failed")).doNothing().when(converter).openOfficeToPDF(any(), any(), any());
        assertEquals(FilePreview.NOT_SUPPORTED_FILE_PAGE, open(SOURCE));
        assertEquals(FilePreview.PDF_FILE_PREVIEW_PAGE, open(SOURCE));
        verify(converter, times(2)).openOfficeToPDF(any(), any(), any());
    }
}
