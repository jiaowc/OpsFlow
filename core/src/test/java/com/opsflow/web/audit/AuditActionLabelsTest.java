package com.opsflow.web.audit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** 扩展接口的审计动作名 */
class AuditActionLabelsTest {

    @Test
    void 核对组织成员接口有审计动作名() {
        assertTrue(AuditActionResolver.actionLabels().contains("核对组织成员"));
    }
}
