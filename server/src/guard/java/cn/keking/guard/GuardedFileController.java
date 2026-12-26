package cn.keking.guard;

import cn.keking.model.ReturnResponse;
import cn.keking.web.controller.FileController;
import com.guardcore.spring.GuardContentTypeFilter;
import com.guardcore.spring.GuardCustomValidation;
import com.guardcore.spring.GuardDetectionExclusion;
import com.guardcore.spring.GuardMaxRequestSize;
import com.guardcore.spring.GuardReturnMonitor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.multipart.MultipartFile;

/** The guard rules of the state-changing file endpoints. Mappings and behaviour are inherited. */
public class GuardedFileController extends FileController {

    // Same ceiling as spring.servlet.multipart.max-request-size, checked on Content-Length before the body is parsed.
    @GuardContentTypeFilter(allowedTypes = "multipart/form-data")
    @GuardMaxRequestSize(sizeBytes = 524288000)
    // Path, query and headers are still scanned. The multipart body is not: spring-boot-guard 1.3.0 scans file part payloads along with form fields, and kkFileView stores and previews html, sql and shell sources that look like attacks.
    @GuardDetectionExclusion(scanBody = false)
    @GuardCustomValidation(validatorBean = GuardAdminAccessValidator.BEAN_NAME)
    @Override
    public ReturnResponse<Object> fileUpload(MultipartFile file, String path) {
        return super.fileUpload(file, path);
    }

    @GuardCustomValidation(validatorBean = GuardAdminAccessValidator.BEAN_NAME)
    @Override
    public ReturnResponse<Object> createFolder(String path, String folderName) {
        return super.createFolder(path, folderName);
    }

    @GuardCustomValidation(validatorBean = GuardAdminAccessValidator.BEAN_NAME)
    // Every failed delete (wrong password, unknown file) answers {"code":1,...}: ban a client that keeps failing, i.e. guessing the password.
    @GuardReturnMonitor(pattern = "\"code\":1", maxOccurrences = 5, window = 3600, action = "ban")
    @Override
    public ReturnResponse<Object> deleteFile(HttpServletRequest request, String fileName, String password) {
        return super.deleteFile(request, fileName, password);
    }
}
