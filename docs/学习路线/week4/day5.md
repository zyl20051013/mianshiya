# SaToken改造登录

## 自测题

### 面试官提问 1：Sa-Token 的 token 存在哪？和 HttpSession 什么关系？

a：

* **存在哪**：Sa-Token 默认将 Token 存在服务端内存中，但在生产环境（如引入了 `sa-token-redis` 依赖后），它会将 Token 和对应的 Session 数据存在 **Redis** 中。前端只保存一个 Token 字符串（通常放在 Cookie 或 LocalStorage 里）。
* **和 HttpSession 的关系**：**毫无关系**。HttpSession 是 Java Servlet 原生规范，强依赖 Tomcat 服务器；而 Sa-Token 的 Session 是框架自己维护的轻量级数据容器，底层存在 Redis 里，天然支持跨服务器、跨端共享。


### 面试官提问 2：`is-concurrent: false` 会发生什么？

a：它代表**禁止同一账号多地同时登录**。
如果配置为 `false`，当用户在设备 A 登录后，又去设备 B 登录，Sa-Token 会自动让设备 A 的 Token 失效（也就是“踢人下线”）。设备 A 下次发起请求时，就会被拦截并提示“未登录”或“账号已在其他地方登录”。


### 面试官提问 3：`StpInterfaceImpl` 是干什么的？不实现会怎样？

a：`StpInterfaceImpl` 是 Sa-Token 提供给开发者用来**获取用户角色和权限**的接口。
当我们在 Controller 上使用 `@SaCheckRole("admin")` 时，Sa-Token 的拦截器不知道当前用户是不是 admin。它就会调用 `StpInterfaceImpl` 里的 `getRoleList` 方法去查。
**如果不实现它**，Sa-Token 会认为所有用户都没有任何角色，导致所有带角色校验的接口都报 `40101`（无权限）。


### 面试官提问 4：认证和授权的区别？对应哪两个注解？

a：**认证（Authentication）**：解决的是“**你是谁**”的问题，也就是校验你是否登录了。

对应注解：`@SaCheckLogin`。

**授权（Authorization）**：解决的是“**你能干什么**”的问题，也就是校验你是否有某个角色的权限。

对应注解：`@SaCheckRole` 或 `@SaCheckPermission`。


### 面试官提问 5：为什么 `getLoginUser` 还要查一次数据库？

a：因为 Token/Session 里保存的用户信息可能是旧的（比如用户刚刚改了头像或用户名）。
为了确保返回给前端的数据永远是最新的，我们通常只从 Sa-Token 中取出 `loginId`，然后再去数据库里执行一次 `getById`，查出最新的完整 User 对象。这是**为了数据一致性而做出的微小性能妥协**
