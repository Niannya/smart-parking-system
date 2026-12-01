package org.example.backend.support;

import org.example.backend.common.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * 当前用户提供者：统一从成员 1 的 Spring Security 认证上下文取真实登录身份。
 *
 * <p>本类不解析 Cookie、不读取请求属性、不信任任何请求头/请求参数，也不提供调试身份开关：
 * 身份只能来自服务端会话。未登录时 {@link CurrentUser} 会抛 {@code BusinessException(1003)}，
 * 与统一异常处理保持一致。</p>
 */
@Component
public class RequestCurrentUserProvider implements CurrentUserProvider {

    @Override
    public CurrentUserView currentUser() {
        return new CurrentUserView(CurrentUser.id(), CurrentUser.role());
    }
}
