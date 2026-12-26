package cn.keking.utils;

import cn.keking.service.FileHandlerService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class WebUtilsTests {

    @Test
    void encodeUrlFileNameTest() {
        // 测试对URL中的文件名部分进行UTF-8编码
        String in = "https://file.keking.cn/demo/hello#0.txt";
        String out = "https://file.keking.cn/demo/hello%230.txt";
        assert WebUtils.encodeUrlFileName(in).equals(out);
    }

    @Test
    void encodeUrlFileNameTestWithParams() {
        // 测试对URL中的文件名部分进行UTF-8编码
        // URL带参数
        // 文件名"#hello&world"中的"&"应该被编码成为"%26"，而?后的参数列表中的"&"不会被编码
        String in = "https://file.keking.cn/demo/#hello&world.txt?param0=0&param1=1";
        String out = "https://file.keking.cn/demo/%23hello%26world.txt?param0=0&param1=1";
        assert WebUtils.encodeUrlFileName(in).equals(out);
    }

    @Test
    void preserveEncodedQueryWhenEscapingPreviewPath() {
        String query = "?response-content-disposition=attachment%3B%20filename%3D%22a%2520b%22"
                + "&value=%2B%2F%3A%3D+%26&part=%2f&part=2";
        String raw = "https://example.org/表 1.xlsx" + query;
        String encoded = "https://example.org/%E8%A1%A8%201.xlsx" + query;

        assertEquals(encoded, WebUtils.urlEncoderencode(raw));
        assertEquals(encoded, WebUtils.urlEncoderencode(encoded));
    }

    @Test
    void preserveEncodedQueryWhenPreparingOfficeDownload() {
        String query = "?response-content-disposition=inline%3B%20filename%3Da.docx&value=%2B%2F%3A%3D+%26";
        String raw = "https://example.org/表 1.docx" + query;

        assertEquals("https://example.org/%E8%A1%A8%201.docx" + query,
                new FileHandlerService(null).getFileAttribute(raw, null).getUrl());
    }

    @Test
    void preserveLiteralFilePathDelimitersWhenPreparingLocalOfficeDownload() throws Exception {
        String query = "?name=a%26b%3Dc";
        String source = "file:///preview/a&b=c.docx" + query;
        String download = new FileHandlerService(null).getFileAttribute(source, null).getUrl();

        assertEquals(source, download);
        assertEquals("/preview/a&b=c.docx", WebUtils.normalizedURL(download).getPath());
    }
}
