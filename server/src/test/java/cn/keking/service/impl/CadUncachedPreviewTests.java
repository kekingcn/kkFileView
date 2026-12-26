package cn.keking.service.impl;

import cn.keking.config.ConfigConstants;
import cn.keking.model.FileAttribute;
import cn.keking.model.FileType;
import cn.keking.service.CadToPdfService;
import cn.keking.service.FileHandlerService;
import cn.keking.service.FilePreview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ui.ExtendedModelMap;

import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CadUncachedPreviewTests {
    @TempDir Path temp;
    private final FileHandlerService files = mock(FileHandlerService.class);
    private final CadToPdfService converter = mock(CadToPdfService.class);
    private final CadFilePreviewImpl preview = new CadFilePreviewImpl(files, new OtherFilePreviewImpl(),
            converter, mock(OfficeFilePreviewImpl.class));
    private final ExtendedModelMap model = new ExtendedModelMap();

    private String open(boolean cacheEnabled, boolean success) {
        FileAttribute file = new FileAttribute(FileType.CAD, "dxf", "text.dxf", "https://example.org/text.dxf", "pdf");
        try (var config = mockStatic(ConfigConstants.class, CALLS_REAL_METHODS)) {
            config.when(ConfigConstants::getFileDir).thenReturn(temp + File.separator);
            config.when(ConfigConstants::getDeleteSourceFile).thenReturn(false);
            config.when(ConfigConstants::isCacheEnabled).thenReturn(cacheEnabled);
            config.when(ConfigConstants::getCadPreviewType).thenReturn("svg");
            config.when(ConfigConstants::getCadConverterPath).thenReturn("false");
            file.setCacheName("textdxf.svg");
            file.setOutFilePath(temp.resolve(file.getCacheName()).toString());
            file.setSkipDownLoad(true);
            when(converter.cadToPdfAsync(anyString(), eq(file.getOutFilePath()), eq(file.getCacheName()), eq("svg"), same(file)))
                    .thenReturn(cacheEnabled ? new CompletableFuture<>() : CompletableFuture.completedFuture(success));
            return preview.filePreviewHandle(file.getUrl(), model, file);
        }
    }

    @Test
    void uncachedConversionRendersInTheOriginalRequest() {
        assertEquals(FilePreview.SVG_FILE_PREVIEW_PAGE, open(false, true));
        assertEquals("textdxf.svg", model.get("currentUrl"));
        verify(files, never()).addConvertedFile(any(), any());
    }

    @Test
    void uncachedFailureDoesNotStartAnotherPollingCycle() {
        assertEquals(FilePreview.NOT_SUPPORTED_FILE_PAGE, open(false, false));
    }

    @Test
    void cachedConversionKeepsTheWaitingPage() {
        assertEquals(FilePreview.WAITING_FILE_PREVIEW_PAGE, open(true, true));
    }
}
