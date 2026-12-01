# Day 7｜上线：镜像、多环境、降级 + 复盘

> ⏱ 约 6 小时（周末）
> 🎯 产出：能讲清一套上线方案
> ✅ 验收：用 prod 配置本地起一次；能说出"上线要关哪些中间件、为什么"

---

## 步骤 1｜先想 5 分钟

你的项目在本地能跑。放到服务器上，会遇到什么？

1. **配置不同**：数据库密码、Redis 地址、端口
2. **依赖不同**：服务器上有没有 MySQL/Redis/ES？
3. **构建**：服务器上要装 JDK 和 Maven 吗？
4. **故障**：ES 挂了，整个搜索功能就不可用吗？

今天逐个回答。

---

## 步骤 2｜读 Dockerfile，找一个坑（40 分钟）

`mianshiya-next-backend/Dockerfile`：

```dockerfile
FROM maven:3.8.1-jdk-8-slim as builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn package -DskipTests
CMD ["java","-jar","/app/target/mianshiya-next-backend-0.0.1-SNAPSHOT.jar","--spring.profiles.active=prod"]
```

**它能跑，但有问题**：

- 只写了 `as builder`，却**没有第二个 `FROM`**
- 结果：镜像里带着 Maven、源码、`.m2` 缓存，**体积 700MB+**
- 生产镜像就该只有 JRE + 一个 jar（约 150MB）

### 你来改（10 分钟）

在 `CMD` 前补一段：

```dockerfile
# 第二阶段：只留运行环境
FROM openjdk:8-jre-slim
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
EXPOSE 8101
CMD ["java","-jar","app.jar","--spring.profiles.active=prod"]
```

> 这就是"多阶段构建"：编译用大镜像，运行用小镜像。面试问 Docker 优化，这就是标准答案。

---

## 步骤 3｜多环境配置（30 分钟）

看 `application-prod.yml`：

| 配置 | prod 值 | 为什么 |
|---|---|---|
| `spring.datasource` | 真实库地址 | 和 dev 不同 |
| `spring.redis.password` | 有密码 | 线上必须开认证 |
| `mybatis-plus.configuration.log-impl` | `''`（空） | **关掉 SQL 日志**，否则日志爆炸 |
| `knife4j.basic` | 开启 + 账号密码 | **接口文档不能裸奔** |

**这是最容易出事的地方**：很多人的接口文档 `doc.html` 直接暴露在公网，等于把后台送人。

---

## 步骤 4｜前端请求地址切换（30 分钟）

打开 `mianshiya-next-frontend/src/libs/request.ts`：

```ts
const DEV_BASE_URL = "http://localhost:8101";
const PROD_BASE_URL = "http://xx.xx.xx.xx";
const myAxios = axios.create({
  baseURL: DEV_BASE_URL,     // ← 上线前要改这里
```

三种做法，从差到好：

| 做法 | 说明 |
|---|---|
| 手动改常量 | 容易忘，改错就白屏 |
| `process.env.NODE_ENV` 判断 | 比手动好，但 build 时还不灵活 |
| 环境变量注入（`.env.production`） | **推荐**，构建时决定 |

至少要知道：**上线前必须确认前端打出来的包里，baseURL 是线上地址**。

---

## 步骤 5｜理解第 9 期的"降级改造"（60 分钟，今天最重要）

打开最后一个版本 `16d82bb`，和 `3de1c59` 对比：

```powershell
git diff --stat 3de1c59 16d82bb -- mianshiya-next-backend
```

你会看到：**ES、HotKey、Sentinel、Nacos 全被注释/关闭了**。

为什么？

| 原因 | 说明 |
|---|---|
| 部署成本 | 一台小服务器跑不动 ES（要 2G 内存起步） |
| 稳定性 | 少一个中间件，少一个故障点 |
| 可降级 | 没有 ES，搜索退回 MySQL `like`，功能还在 |

看这段代码（`QuestionController.searchQuestionVOByPage`）：

```java
// todo 取消注释开启 ES（须先配置 ES）
// Page<Question> questionPage = questionService.searchFromEs(questionQueryRequest);
// 查询数据库（作为没有 ES 的降级方案）
Page<Question> questionPage = questionService.listQuestionByPage(questionQueryRequest);
```

**这就是"可用性"三个字的真实含义**：宁可功能差一点，也不能整个挂掉。

---

## 步骤 6｜本地用 prod 配置跑一次（40 分钟）

不用真的上服务器，先验证"生产配置能不能起来"：

```powershell
cd ..\mianshiya-phase3\mianshiya-next-backend
.\mvnw.cmd -DskipTests package
java -jar target\mianshiya-next-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

**验收**：

1. 能起来（如果 prod 里数据库密码不对，就会报错——这正好让你体会"多环境"的意义）
2. 打开 `doc.html`，应该**要求输入账号密码**
3. 控制台**没有** SQL 日志

> 注意：ES 如果 prod 里还开着而你没启动 ES，可能报错——这正好是步骤 5 说的"该关就关"。

---

## 步骤 7｜上线检查清单（记进笔记）

| 检查项 | 为什么 |
|---|---|
| 数据库/Redis 密码改成环境变量 | 不能写死在代码里 |
| 关闭 SQL 日志 | 日志量、性能、脱敏 |
| 接口文档加密码 或 关闭 | 别把后台送人 |
| 关闭不用的中间件 | ES/HotKey/Sentinel/Nacos，少一个故障点 |
| 前端 baseURL 改对 | 否则全站白屏 |
| 端口/防火墙 | 8101 是否对外开放 |
| 健康检查 | `/actuator/health` 或一个轻量接口 |
| 日志落盘 | 容器重启后还能查 |

---

## 步骤 8｜复盘（90 分钟）

### 8.1 画一张"安全体系图"

```
请求进来
  ↓
① Filter：IP 黑名单（布隆过滤器 + Nacos 动态配置）
  ↓
② Sentinel：QPS 限流 / 熔断 / 热点参数限流
  ↓
③ Sa-Token：登录认证 + 角色鉴权（同端互踢）
  ↓
④ Controller：业务级反爬（Redis 计数 → 告警/封号）
  ↓
业务逻辑
```

**这张图就是你面试时讲"项目安全"的提纲。**

### 8.2 三个必答题，先自己写答案

1. 你的项目怎么防爬虫？
2. 你的项目怎么做限流？限流和熔断什么区别？
3. 你的登录怎么做的？怎么支持多端和踢人？

### 8.3 简历素材（攒够 3 条再写）

- 基于 Sentinel 实现接口级流控与熔断，按 IP 做热点参数限流（60 次/分钟），并通过文件数据源实现规则持久化
- 基于 Nacos 配置中心 + 布隆过滤器实现动态 IP 黑名单，配置变更秒级生效，无需重启
- 基于 Sa-Token 重构登录体系，支持多端登录与同端冲突检测，配合 Redis 计数器实现分级反爬（告警 → 封号）

---

## 周验收（逐条打勾）

- [ ] Sentinel 控制台能看到应用，能配流控并生效
- [ ] 能解释 `blockHandler` / `fallback` 的区别
- [ ] 能说出热点参数限流的原理
- [ ] 能讲清布隆过滤器的误判和"不能删"
- [ ] 登录已切到 Sa-Token，注解鉴权生效
- [ ] 验证过同端互踢
- [ ] 验证过刷 20 次被封号
- [ ] 能说出上线要关哪些中间件、为什么
- [ ] 画得出那张"安全体系图"

---

## 最后：三个阶段都学完了，然后呢

| 下一步 | 做什么 |
|---|---|
| 补第 6 期 | 批量操作、Druid、缓存、HotKey（简历最值钱的部分） |
| 把项目跑上线 | 一台 2C4G 服务器 + Docker Compose 足够 |
| 写简历 | 三条素材 + 一张架构图 + 量化数据 |
| 准备面试题 | 每个技术点准备"为什么用它、不用会怎样" |

**项目经历不是"我做了什么"，是"我解决了什么问题、付出了什么代价、得到了什么结果"。**
