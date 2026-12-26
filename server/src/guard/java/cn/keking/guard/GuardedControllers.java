package cn.keking.guard;

import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Swaps the shared controllers for their guarded subclasses when the guard is on. spring-boot-guard reads its route rules
 * from annotations on the handler method, and the shared controllers must compile without the library.
 */
@Component
@ConditionalOnProperty(name = "guard.enabled", havingValue = "true")
public class GuardedControllers implements BeanDefinitionRegistryPostProcessor {

    @Override
    public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
        registry.getBeanDefinition("fileController").setBeanClassName(GuardedFileController.class.getName());
        registry.getBeanDefinition("onlinePreviewController").setBeanClassName(GuardedOnlinePreviewController.class.getName());
    }
}
