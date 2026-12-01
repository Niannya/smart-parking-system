package org.example.backend.support;

/**
 * 当前登录用户的提供者（成员 2 模块的端口）。
 *
 * <p>实现约定：未登录时必须抛 {@code BusinessException(1003)}，角色不符由调用方判断后抛
 * {@code BusinessException(1004)}。身份只能来自服务端会话，任何请求参数、请求头或请求属性
 * 都不能影响结果。</p>
 *
 * <p>与成员 1 的对接方式（唯一方式）：{@link RequestCurrentUserProvider} 直接委托
 * {@code common.CurrentUser} 的 {@code id()/role()}，把 Spring Security 的认证结果
 * 转成 {@link CurrentUserView}。不再使用请求属性或本地调试身份。</p>
 */
public interface CurrentUserProvider {

    CurrentUserView currentUser();
}
