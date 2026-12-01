package com.opsflow.web.controller;

import com.opsflow.common.exception.BusinessException;
import com.opsflow.dao.model.Component;
import com.opsflow.integration.registry.ImageRegistryService;
import com.opsflow.integration.registry.RegistryException;
import com.opsflow.support.MockInjector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** /api/registry：能力查询、设默认、错误转成业务异常；/api/harbor 旧接口照常可用 */
class RegistryControllerTest {

    private RegistryController controller;
    private ImageRegistryService service;

    @BeforeEach
    void setUp() {
        controller = MockInjector.inject(new RegistryController());
        service = MockInjector.field(controller, "imageRegistryService");
    }

    @Test
    void capabilitiesDescribeTheDefaultRegistry() {
        Component component = new Component();
        component.setId(4L);
        component.setName("lab-registry");
        when(service.resolveDefaultComponent()).thenReturn(component);
        when(service.defaultType()).thenReturn("registry_v2");
        when(service.getRegistryHost(null)).thenReturn("10.0.0.5:5000");
        when(service.supportsBrowse()).thenReturn(false);

        Map<String, Object> caps = controller.capabilities();
        assertEquals(true, caps.get("configured"));
        assertEquals("registry_v2", caps.get("type"));
        assertEquals(4L, caps.get("componentId"));
        assertEquals("10.0.0.5:5000", caps.get("registry"));
        assertEquals(false, caps.get("supportsBrowse"));
    }

    @Test
    void setDefaultParsesIdAndClears() {
        controller.setDefault(Collections.singletonMap("componentId", "7"));
        verify(service).setDefaultComponent(7L);
        controller.setDefault(Collections.singletonMap("componentId", ""));
        verify(service).setDefaultComponent(null);

        assertEquals("组件 ID 无效", assertThrows(BusinessException.class,
                () -> controller.setDefault(Collections.singletonMap("componentId", "x"))).getMessage());
        doThrow(new RegistryException("只能把启用的镜像仓库组件设为默认")).when(service).setDefaultComponent(9L);
        assertEquals("只能把启用的镜像仓库组件设为默认", assertThrows(BusinessException.class,
                () -> controller.setDefault(Collections.singletonMap("componentId", 9))).getMessage());
    }

    @Test
    void missingRegistryAndFailuresBecomeBusinessErrors() {
        assertThrows(BusinessException.class, controller::getRegistry);
        when(service.listNamespaces()).thenThrow(new RegistryException("未找到启用的镜像仓库组件，请在「凭据与组件」中配置"));
        assertEquals("获取命名空间失败: 未找到启用的镜像仓库组件，请在「凭据与组件」中配置",
                assertThrows(BusinessException.class, controller::namespaces).getMessage());
    }

    @Test
    void legacyHarborEndpointsDelegateToTheSameService() {
        HarborController legacy = MockInjector.inject(new HarborController());
        ImageRegistryService legacyService = MockInjector.field(legacy, "imageRegistryService");
        when(legacyService.getRegistryHost(null)).thenReturn("harbor.local");
        when(legacyService.listServiceVersions("order", "prod")).thenReturn(Collections.singletonList("v1"));
        assertEquals("harbor.local", legacy.getRegistry().get("registry"));
        assertEquals(Collections.singletonList("v1"), legacy.getServiceVersions("order", "prod"));
    }
}
