package cn.keking.guard;

import cn.keking.service.FileHandlerService;
import cn.keking.service.FilePreviewFactory;
import cn.keking.service.cache.CacheService;
import cn.keking.service.impl.OtherFilePreviewImpl;
import cn.keking.web.controller.OnlinePreviewController;
import com.guardcore.spring.GuardCustomValidation;

/** The guard rule of /addTask. Mappings and behaviour are inherited. */
public class GuardedOnlinePreviewController extends OnlinePreviewController {

    public GuardedOnlinePreviewController(FilePreviewFactory filePreviewFactory, FileHandlerService fileHandlerService,
                                          CacheService cacheService, OtherFilePreviewImpl otherFilePreview) {
        super(filePreviewFactory, fileHandlerService, cacheService, otherFilePreview);
    }

    @GuardCustomValidation(validatorBean = GuardAdminAccessValidator.BEAN_NAME)
    @Override
    public String addQueueTask(String url, String key, String encryption) {
        return super.addQueueTask(url, key, encryption);
    }
}
