<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="utf-8"/>
    <meta name="viewport" content="width=device-width, user-scalable=yes, initial-scale=1.0">
    <title>PDF预览</title>
    <#include "*/commonHeader.ftl">
    <script src="js/base64.min.js" type="text/javascript"></script>
    <style>
        /* 简单全屏布局，无滚动条 */
        html, body {
            margin: 0;
            padding: 0;
            height: 100%;
            overflow: hidden;
        }
        iframe {
            width: 100%;
            height: 100%;
            border: none;
            display: block;
        }
        .img-preview {
            position: fixed;
            bottom: 20px;
            right: 20px;
            cursor: pointer;
            z-index: 999;
            width: 48px;
            height: 48px;
        }
        #pdfError {
            position: fixed;
            top: 50%;
            left: 50%;
            transform: translate(-50%, -50%);
            padding: 1rem;
            background: white;
            color: #333;
            box-shadow: 0 2px 12px #0003;
            text-align: center;
        }
        #pdfError button { padding: .5rem 1rem; cursor: pointer; }
    </style>
</head>
<body>

<#if pdfUrl?contains("http://") || pdfUrl?contains("https://")>
    <#assign finalUrl="${pdfUrl}">
<#else>
    <#assign finalUrl="${baseUrl}${pdfUrl}">
</#if>

<iframe id="pdfFrame" src="about:blank" title="PDF 预览"></iframe>
<div id="pdfError" role="alert" hidden>
    <p id="pdfErrorMessage"></p>
    <button type="button" id="pdfRetry">重新加载</button>
</div>

<#if "false" == switchDisabled>
    <img class="img-preview" src="images/jpg.svg" alt="使用图片预览" title="使用图片预览" onclick="goForImage()"/>
</#if>

<script type="text/javascript">
    var url = '${finalUrl?js_string}';
    var kkagent = '${kkagent}';
    var baseUrl = '${baseUrl}'.endsWith('/') ? '${baseUrl}' : '${baseUrl}' + '/';
    if (kkagent === 'true' || !url.startsWith(baseUrl)) {
        url = baseUrl + 'getCorsFile?urlPath=' + encodeURIComponent(Base64.encode(url)) + "&key=${kkkey}";
    }
    var viewerUrl = baseUrl + "pdfjs/web/viewer.html?file=" + encodeURIComponent(url);
    var watermarkParams = {
        watermarktxt: '${watermarkTxt?js_string}',
        watermarkxspace: '${watermarkXSpace?js_string}',
        watermarkyspace: '${watermarkYSpace?js_string}',
        watermarkfont: '${watermarkFont?js_string}',
        watermarkfontsize: '${watermarkFontsize?js_string}',
        watermarkcolor: '${watermarkColor?js_string}',
        watermarkalpha: '${watermarkAlpha?js_string}',
        watermarkwidth: '${watermarkWidth?js_string}',
        watermarkheight: '${watermarkHeight?js_string}',
        watermarkangle: '${watermarkAngle?js_string}'
    };
    var highlightEncoded = encodeURIComponent('${highlightall?js_string}');
    viewerUrl += "&disablepresentationmode=${pdfPresentationModeDisable}";
    viewerUrl += "&disableopenfile=${pdfOpenFileDisable}";
    viewerUrl += "&disableprint=${pdfPrintDisable}";
    viewerUrl += "&disabledownload=${pdfDownloadDisable}";
    viewerUrl += "&disablebookmark=${pdfBookmarkDisable}";
    viewerUrl += "&disableediting=${pdfDisableEditing}";
    Object.keys(watermarkParams).forEach(function (name) {
        viewerUrl += "&" + name + "=" + encodeURIComponent(watermarkParams[name]);
    });
    viewerUrl += "&pdfhighlightall=" + highlightEncoded;
    viewerUrl += "#page=${page}";   // ?c 确保数字不包含千位分隔符
<#if "true" == pdfSidebarOpen>
	viewerUrl += "&pagemode=thumbs";
<#else>
	viewerUrl += "&pagemode=none";
</#if>
    const pdfError = document.getElementById('pdfError');

    function loadViewer(frame) {
        pdfError.hidden = true;
        frame.src = viewerUrl;
        let deadline = Date.now() + 30000;
        let loadingTask;

        function setMessage(message) {
            if (!frame.isConnected) return;
            document.getElementById('pdfErrorMessage').textContent = message || '';
            pdfError.hidden = !message;
        }

        function finish(message) {
            clearInterval(timer);
            setMessage(message);
        }

        const timer = setInterval(function () {
            if (!frame.isConnected) {
                clearInterval(timer);
                return;
            }
            let app;
            try {
                app = frame.contentWindow.PDFViewerApplication;
            } catch (error) {
                // Cross-origin viewers cannot be monitored from the parent.
                finish();
                return;
            }
            if (app && app.pdfDocument) {
                finish();
                return;
            }
            if (!loadingTask && app && app.pdfLoadingTask) {
                loadingTask = app.pdfLoadingTask;
                setMessage();
                deadline = Date.now() + 20000;
                loadingTask.promise.then(function () {
                    finish();
                }, function () {
                    finish('文件加载失败，请稍后重试');
                });
            }
            // PDF.js 5 creates the transport after worker startup. Keep observing
            // the promise for errors, but never time the document download itself.
            if (loadingTask && loadingTask._transport) {
                finish();
            } else if (Date.now() >= deadline && pdfError.hidden) {
                // The original frame may still recover before the user retries.
                setMessage('文件加载超时，请检查网络后重试');
            }
        }, 500);
    }

    document.getElementById('pdfRetry').addEventListener('click', function () {
        const previous = document.getElementById('pdfFrame');
        const next = previous.cloneNode(false);
        next.src = 'about:blank';
        previous.replaceWith(next);
        loadViewer(next);
    });
    loadViewer(document.getElementById('pdfFrame'));

    // 图片预览切换
    function goForImage() {
        var href = window.location.href;
        if (href.indexOf("officePreviewType=pdf") !== -1) {
            href = href.replace("officePreviewType=pdf", "officePreviewType=image");
        } else {
            href += (href.indexOf('?') === -1 ? '?' : '&') + "officePreviewType=image";
        }
        window.location.href = href;
    }
</script>
</body>
</html>
