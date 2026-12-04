package com.opsflow.spi;

import com.opsflow.api.dto.UserDTO;
import com.opsflow.dao.model.User;

/**
 * 用户管理的扩展：保存用户后处理扩展字段（如第三方账号绑定），返回用户详情前补充扩展字段；
 * 其他模块按用户名引用用户时（如企业版审批人），可以在删除前拒绝、改名后同步。可以有多个实现。
 */
public interface UserAccountExtension {

    /** 新建或修改用户、用户和角色都已写库之后调用；异常会让本次保存失败 */
    default void afterSave(User user, UserDTO request) {
    }

    /** 组装用户详情时调用，可往 {@code dto} 里补字段 */
    default void decorate(User user, UserDTO dto) {
    }

    /** 删除用户前、任何删除动作之前调用；抛 {@code BusinessException} 就拒绝删除，提示原样返回给用户 */
    default void beforeDelete(User user) {
    }

    /** 用户名改动写库之后调用，和改名在同一个事务里；{@code user} 里已是新名字，异常会让本次修改整体回滚 */
    default void afterRename(User user, String oldUsername) {
    }
}
