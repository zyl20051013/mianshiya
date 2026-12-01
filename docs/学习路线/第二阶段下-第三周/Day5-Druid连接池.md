# Day 5｜Druid 连接池：把"卡住"的地方看清楚

> ⏱ 约 4 小时
> 🎯 产出：看得懂监控页，能亲手制造一次连接池耗尽
> ✅ 验收：把 `max-active` 改成 1，压测能看到超时

---

## 步骤 1｜先想 5 分钟

数据库连接是**很贵的资源**：建一次 TCP + 认证 + 会话初始化，可能要几十毫秒。

如果每个请求都新建连接，QPS 上到几百就崩了。

**连接池的作用：提前建好一批连接，用完还回去。**

---

## 步骤 2｜为什么用 Druid 而不是默认的 Hikari（25 分钟）

Spring Boot 默认用 HikariCP，性能更好。那为什么项目选 Druid？

| 能力 | Hikari | Druid |
|---|---|---|
| 性能 | **更好** | 好 |
| 监控面板 | 无 | **有**（`/druid`） |
| 慢 SQL 记录 | 无 | **有** |
| SQL 防火墙 | 无 | **有** |
| 统计（QPS、连接数） | 无 | **有** |

**结论：Druid 不是性能最好，是"最好观察"。** 面试这么答，比"因为 Druid 快"正确得多。

---

## 步骤 3｜读配置（30 分钟）

`application.yml` 的 `spring.datasource.druid` 段，挑关键的看：

```yaml
initial-size: 20        # 启动就建 20 条
min-idle: 20            # 最少保留 20 条
max-active: 200         # 最多 200 条
max-wait: 2000          # 拿不到连接最多等 2 秒，超时抛异常
validation-query: select 1
test-while-idle: true   # 空闲时检测连接是否还活着
keep-alive: true        # 保活，防止被 MySQL 踢掉
```

### 三个必须理解的参数

| 参数 | 作用 | 配错的后果 |
|---|---|---|
| `max-active` | 连接上限 | 太小：请求排队超时；太大：打爆数据库 `max_connections` |
| `max-wait` | 等连接超时 | 太小：偶发高峰就报错；太大：请求全卡住 |
| `min-idle` | 常驻连接 | 太小：每次都要新建；太大：浪费 |

**经验**：`max-active` 不要超过 MySQL 的 `max_connections`（默认 151）除以实例数。

---

## 步骤 4｜看监控页（30 分钟）

启动后打开 <http://localhost:8101/api/druid/index.html>

> 注意：context-path 是 `/api`，所以路径里要带 `/api`。

账号密码在 yml 里：`root` / `123`。

看四个地方：

1. **数据源**：当前连接数、活跃数、等待数
2. **SQL 监控**：每条 SQL 的执行次数、平均耗时
3. **慢 SQL**：超过 2 秒的（配置里 `slow-sql-millis: 2000`）
4. **Web 应用**：URI 维度的统计

⚠️ 如果 SQL 监控是空的，检查 `filters` 里有没有 `stat`，以及 `aop-patterns` 配的包名对不对。

---

## 步骤 5｜亲手制造一次连接池耗尽（50 分钟，今天的核心）

这是理解连接池最快的方式。

### 5.1 改小连接池

```yaml
max-active: 1
max-wait: 1000
```

### 5.2 并发压测

写一个接口，里面 `Thread.sleep(2000)`（模拟慢 SQL），然后并发 5 次：

```powershell
1..5 | ForEach-Object -Parallel {
  curl.exe -s -o NUL -w "$_ => %{http_code} %{time_total}s`n" "http://localhost:8101/api/questionBank/count"
} -ThrottleLimit 5
```

### 5.3 观察

- 一个请求 2 秒返回
- 其余请求等 1 秒后报错：`GetConnectionTimeoutException` / `wait millis 1000`

**这就是"连接池不够"的真实表现**。线上看到这个异常，第一反应就是：慢 SQL 占着连接不放，或者池子太小。

### 5.4 改回来

```yaml
max-active: 200
max-wait: 2000
```

---

## 步骤 6｜把连接池和线程池连起来（30 分钟）

回顾 Day 2 的线程池：20 核心 / 50 最大。

```
50 个线程同时要连接
   ↓
连接池只有 200，够用 ✅

但如果 max-active 改成 10：
   40 个线程在等，等 2 秒还没拿到 → 报错
```

**所以批处理优化的上限，往往不是线程池，而是连接池。**

一句话记牢：

> **线程池决定"能并发多少任务"，连接池决定"能真正同时访问数据库多少"。**

---

## 步骤 7｜慢 SQL 怎么查（25 分钟）

监控页 → 慢 SQL 列表。这里能看到：

- 具体 SQL
- 执行次数
- 最大耗时
- 是否用了索引

结合第二阶段学的"`like '%x%'` 用不上索引"，你会发现**最慢的 SQL 往往就是你写的那条模糊查询**。

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| 监控页 404 | 少了 `/api` | `localhost:8101/api/druid/index.html` |
| 监控页要密码 | `stat-view-servlet` 配了 | 用 yml 里的 root/123 |
| SQL 监控没数据 | `filters` 缺 `stat` | 配置里加上 `stat,wall` |
| 启动报 `druid` 相关错误 | 缺依赖 / 配置缩进 | 检查 pom 和 yaml 缩进 |
| 压测直接全挂 | `max-active=1` 且接口很慢 | 这是预期，改回来即可 |

---

## 今日自测

1. 为什么选 Druid 而不是 Hikari？各有什么优势？
2. `max-active` 和 `max-wait` 配错分别会怎样？
3. 连接池耗尽时报什么异常？线上怎么定位？
4. 线程池和连接池是什么关系？
5. 慢 SQL 在哪里看？看到之后第一步做什么？

---

## 明天

数据库这边到顶了，往上加一层缓存——把"每次都查库"变成"查内存"。
