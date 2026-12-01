# Day 5｜Sa-Token 改造登录：从 Session 到 token

> ⏱ 约 5 小时（今天最重）
> 🎯 产出：登录态由 Sa-Token 管理，注解鉴权生效
> ✅ 验收：未登录调管理接口返回 401；登录后正常

---

## 步骤 1｜先想 5 分钟：Session 有什么问题

| 问题 | 说明 |
|---|---|
| 单机 | Session 存在这台机器内存里，部署两台就乱 |
| 跨域 | 前后端分离时，Cookie 要跨域带，麻烦且不安全 |
| 多端 | 想"手机登录踢掉电脑"，Session 做不到 |
| 扩展 | 想加"30 分钟不活动就冻结"，得自己写 |

**Sa-Token 就是把这些能力做成了框架**：token 存 Redis、注解鉴权、多端登录、踢人下线。

---

## 步骤 2｜认识四个概念（20 分钟）

| 概念 | 说明 |
|---|---|
| `loginId` | 你是谁（用户 id） |
| `token` | 凭证，登录后返回，后续请求带上 |
| `Session` | Sa-Token 自己的会话（可存 Redis），和 HttpSession 无关 |
| `device` | 设备标识，多端控制靠它 |

---

## 步骤 3｜读配置（20 分钟）

`application.yml` 第 148 行附近：

```yaml
sa-token:
  token-name: mianshiya        # token 的名字（也是 cookie 名 / header 名）
  timeout: 2592000             # 30 天过期
  active-timeout: -1           # 不活动冻结：-1 不限制
  is-concurrent: false         # 同一账号能否多地同时登录（false = 新登录挤掉旧的）
  is-share: true               # 多人登录时是否共用一个 token
  token-style: uuid
  is-log: true
```

**`is-concurrent: false` 就是明天"同端登录冲突"的开关。**

---

## 步骤 4｜改造清单（先看清总共动几处）

| # | 文件 | 改什么 |
|---|---|---|
| 1 | `pom.xml` | `sa-token-spring-boot-starter`（已有） |
| 2 | `application.yml` | sa-token 段（已有） |
| 3 | `satoken/SaTokenConfigure.java` | 注册拦截器，让注解生效（新建） |
| 4 | `satoken/StpInterfaceImpl.java` | 告诉 Sa-Token 当前用户有什么角色（新建） |
| 5 | `service/impl/UserServiceImpl` | 登录/取用户/登出 三处改成 Sa-Token API |
| 6 | 所有 Controller | `@AuthCheck` → `@SaCheckRole` |

改动集中在 6 处，比想象中少。

---

## 步骤 5｜三处核心代码（60 分钟）

### 5.1 登录

```java
// 之前
request.getSession().setAttribute(USER_LOGIN_STATE, user);

// 现在
StpUtil.login(user.getId(), DeviceUtils.getRequestDevice(request));  // 第二个参数是设备
StpUtil.getSession().set(USER_LOGIN_STATE, user);                    // 会话里也存一份完整用户
```

`DeviceUtils.getRequestDevice()` 从 User-Agent 判断 `pc / mobile / pad / miniProgram`，明天要用。

### 5.2 取当前用户

```java
public User getLoginUser(HttpServletRequest request) {
    Object loginUserId = StpUtil.getLoginIdDefaultNull();   // 没登录返回 null，不抛异常
    if (loginUserId == null) {
        throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
    }
    User currentUser = this.getById((String) loginUserId);  // 这里还是查库，保证数据最新
    if (currentUser == null) {
        throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
    }
    return currentUser;
}
```

**注意 `getById((String) loginUserId)`**：`StpUtil` 存的是 Object，直接强转 Long 会踩坑。

### 5.3 登出

```java
StpUtil.logout();   // 一行，替代 session.invalidate()
```

---

## 步骤 6｜让注解生效（30 分钟）

`satoken/SaTokenConfigure.java`：

```java
@Configuration
public class SaTokenConfigure implements WebMvcConfigurer {
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 注册 Sa-Token 拦截器，@SaCheckRole / @SaCheckLogin 才会生效
        registry.addInterceptor(new SaInterceptor()).addPathPatterns("/**");
    }
}
```

### 权限从哪来

`satoken/StpInterfaceImpl.java`：

```java
@Override
public List<String> getRoleList(Object loginId, String loginType) {
    // 从 Sa-Token 的 session 里取出登录时存的 User
    User user = (User) StpUtil.getSessionByLoginId(loginId).get(USER_LOGIN_STATE);
    return Collections.singletonList(user.getUserRole());
}
```

有了它，`@SaCheckRole("admin")` 才知道"这个人是不是 admin"。

---

## 步骤 7｜替换所有鉴权注解（40 分钟）

全局搜索 `@AuthCheck`，替换成：

| 原来 | 现在 |
|---|---|
| `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)` | `@SaCheckRole(UserConstant.ADMIN_ROLE)` |
| （需要登录但没角色要求） | `@SaCheckLogin` |

替换完，`annotation/AuthCheck.java` 和 `aop/AuthInterceptor.java` 就可以删了（或者留着不注册）。

> 对照提示：`3de1c59` 里 `AuthInterceptor` 上的 `@Aspect` 已经被注释掉了——用 Sa-Token 之后，AOP 鉴权就退役了。

---

## 步骤 8｜验证（50 分钟）

1. 重启后端
2. doc.html 调 `/api/user/login`，登录成功
3. 打开浏览器 F12 → Application → Cookies，应该看到名为 `mianshiya` 的 token
4. 调一个管理接口（如 `/questionBank/add`）→ 成功
5. **退出登录**，再调同一个接口 → 返回 `40100`（未登录）
6. 用普通用户登录，再调 → 返回 `40101`（无权限）

第 5、6 步的区别就是"认证"和"授权"的区别。

---

## 步骤 9｜对比表（记进笔记）

| | Session | Sa-Token | JWT |
|---|---|---|---|
| 状态存哪 | 服务端内存 | 服务端（可 Redis）+ token | 客户端（token 自带信息） |
| 多机部署 | 要共享 Session | 天然支持 | 天然支持 |
| 能否踢人 | 难 | **一行 kickout** | 难（要黑名单） |
| 可控性 | 中 | **高**（冻结、续签、多端） | 低 |
| 适合 | 单体小项目 | **中后台/多端** | 无状态 API |

面试问"你们登录怎么做的"，答"Sa-Token + Redis，支持多端和踢人下线"比"用 Session"高一个档次。

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| 所有接口 401 | 拦截器注册了但没登录 | 先 login，或检查路径是否被拦 |
| `@SaCheckRole` 不生效 | 没注册 `SaInterceptor` | 检查 `SaTokenConfigure` |
| 登录成功但下次请求还是未登录 | 前端没带 token | 检查 Cookie/header，跨域要 `withCredentials` |
| 启动报 Redis 连接失败 | Sa-Token 默认用内存存 token，除非配了 dao | 检查 sa-token 配置；要用 Redis 就加 `sa-token-redis` 依赖 |
| `ClassCastException: Long cannot be cast to String` | `getLoginId` 类型 | 用 `(String)` 或 `getLoginIdAsLong()` |

> 最后一条坑很常见：Sa-Token 存的是 `Object`，取出来要按你存进去的类型转。

---

## 今日自测

1. Sa-Token 的 token 存在哪？和 HttpSession 什么关系？
2. `is-concurrent: false` 会发生什么？
3. `StpInterfaceImpl` 是干什么的？不实现会怎样？
4. 认证和授权的区别？对应哪两个注解？
5. 为什么 `getLoginUser` 还要查一次数据库？

---

## 明天

两个"使坏"的功能：同一账号在手机上登录，把电脑踢掉；以及刷接口 20 次自动封号。
