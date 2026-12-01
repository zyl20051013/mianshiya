# Day 1｜环境：Sentinel Dashboard + Nacos

> ⏱ 约 4 小时
> 🎯 产出：两个控制台能打开、后端能连上
> ✅ 验收：Sentinel 控制台里能看到你的应用；Nacos 里能建配置

---

## 步骤 1｜切出第三阶段代码（10 分钟）

```powershell
cd C:\Users\周易龙\IdeaProjects\mianshiya-next
git worktree add ..\mianshiya-phase3 3de1c59
git worktree list
```

**验收**：出现 `mianshiya-phase3  3de1c59 [detached HEAD]`。

先看一眼这期加了什么：

```powershell
git diff --stat 1a6d6db 3de1c59 -- mianshiya-next-backend/src
```

你应该看到 `sentinel/`、`blackfilter/`、`satoken/`、`manager/CounterManager` 这几组新东西——这就是这周要学的主角。

---

## 步骤 2｜起 Sentinel Dashboard（20 分钟）

```powershell
docker run -d --name sentinel -p 8858:8858 bladex/sentinel-dashboard:1.8.6
docker logs -f sentinel
```

等日志出现 `Started SentinelDashboardApplication`（约 20 秒）。

打开 <http://localhost:8858>，账号密码都是 `sentinel`。

> 8858 是控制台端口，8719 是客户端和它通信的端口（同一台机器不用映射）。

---

## 步骤 3｜起 Nacos（20 分钟）

```powershell
docker run -d --name nacos `
  -p 8848:8848 -p 9848:9848 `
  -e MODE=standalone `
  nacos/nacos-server:v2.2.3
```

**验收**：<http://localhost:8848/nacos>，账号密码 `nacos` / `nacos`。

⚠️ 两个坑：

1. **9828/9848 必须映射**，Nacos 2.x 客户端走 gRPC，只开 8848 会报 `Client not connected`
2. 第一次启动慢（要初始化 Derby），等 30~60 秒

---

## 步骤 4｜改配置，让后端连上（20 分钟）

打开 `src/main/resources/application.yml`，确认/添加：

```yaml
spring:
  cloud:
    sentinel:
      transport:
        dashboard: 127.0.0.1:8858
      eager: true          # 启动就注册，不用等第一次请求
```

Nacos 那段本来就有（在第 138 行附近）：

```yaml
nacos:
  config:
    server-addr: 127.0.0.1:8848
    bootstrap:
      enable: true
    data-id: mianshiya
    group: DEFAULT_GROUP
    type: yaml
    auto-refresh: true
```

---

## 步骤 5｜启动后端（20 分钟）

**成功标志**：

```
Tomcat started on port(s): 8101
Started MainApplication in x seconds
```

然后：

1. 打开 <http://localhost:8858> → 左侧应该出现 `mianshiya-next-backend`
2. 打开 <http://localhost:8101/api/doc.html> → 接口文档正常

**Sentinel 控制台看不到应用？** 随便调一个接口（触发一次请求），或检查 `eager: true`。

---

## 步骤 6｜先建一个 Nacos 配置（30 分钟）

打开 Nacos 控制台 → 配置管理 → 配置列表 → 点「+」

| 字段 | 值 |
|---|---|
| Data ID | `mianshiya` |
| Group | `DEFAULT_GROUP` |
| 配置格式 | YAML |
| 内容 | `blackIpList: []` |

发布。

> 先建好，Day 4 的动态黑名单要用它。现在只是确认"能建、能读"。

---

## 步骤 7｜认一遍这四个包（40 分钟）

第三阶段所有代码都在这四处，今天只做"知道它在哪"，不深入：

| 包 | 文件 | 一句话 |
|---|---|---|
| `sentinel/` | `SentinelRulesManager`、`SentinelConstant` | 限流/熔断规则的加载与持久化 |
| `blackfilter/` | `BlackIpFilter`、`BlackIpUtils`、`NacosListener` | IP 黑名单：过滤器 + 布隆 + 配置监听 |
| `satoken/` | `SaTokenConfigure`、`StpInterfaceImpl`、`DeviceUtils` | 登录与权限 |
| `manager/` | `CounterManager` | Redis + Lua 计数器（反爬用） |

再打开 `QuestionController` 搜 `crawlerDetect`，看到那段"10 次告警、20 次封号"的代码——这是 Day 6 的主角。

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| Sentinel 控制台打不开 | 容器没起 / 端口占用 | `docker logs sentinel`，`netstat -ano \| findstr 8858` |
| 控制台里没有应用 | 没配 dashboard / 没触发请求 | 检查 `spring.cloud.sentinel.transport.dashboard`，加 `eager: true` |
| Nacos 启动后 8848 拒绝连接 | 还在初始化 | 等 60 秒，`docker logs -f nacos` |
| 后端报 `Client not connected` | 9848 没映射 | 重建容器，加上 `-p 9848:9848` |
| 后端启动报 Nacos 相关错误 | Nacos 没起 / dataId 不存在 | 先起 Nacos，再建 dataId |

---

## 今日自测

1. Sentinel 的 8858 和 8719 分别是干什么的？
2. Nacos 为什么要额外开 9848？
3. 为什么学习用 `3de1c59` 而不是最后一期 `16d82bb`？
4. `eager: true` 解决了什么问题？
5. 第三阶段的代码主要在哪四个包里？

---

## 明天

为什么有的接口"突然变慢就自动拒绝请求"了？——限流和熔断。
