# Day 6｜本地缓存：手写一个 Caffeine

> ⏱ 约 4 小时
> 🎯 产出：题库详情走本地缓存，QPS 明显提升
> ✅ 验收：第二次请求不再打 SQL；缓存能说过期、能防穿透

---

## 步骤 1｜先想 5 分钟

你已经有 Redis 了，为什么还要本地缓存？

| | Redis | Caffeine（JVM 内） |
|---|---|---|
| 一次读取 | 0.5~1 ms（网络往返） | 约 100 ns |
| 容量 | 大（GB） | 小（受堆内存限制） |
| 多实例一致 | 天然一致 | **每个实例各存一份** |
| 挂掉影响 | 缓存失效 | 只影响本机 |

**结论：本地缓存快 1000 倍，但只适合"热且小"的数据。**

真实系统的多级缓存：

```
浏览器 → CDN → Nginx → 本地缓存 → Redis → MySQL
        越靠前越快，越靠前越"不新鲜"
```

---

## 步骤 2｜Caffeine 基本用法（30 分钟）

依赖已经有了（HotKey 自带），也可以显式加：

```xml
<dependency>
    <groupId>com.github.ben-manes.caffeine</groupId>
    <artifactId>caffeine</artifactId>
</dependency>
```

最简用法：

```java
Cache<Long, QuestionBankVO> cache = Caffeine.newBuilder()
        .maximumSize(1000)                       // 最多 1000 个 key
        .expireAfterWrite(5, TimeUnit.MINUTES)   // 写入 5 分钟后过期
        .recordStats()                           // 开启命中率统计
        .build();
```

三个参数就够了：**容量、过期、统计**。

---

## 步骤 3｜三个经典问题（40 分钟，面试必问）

### ① 缓存穿透

**问题**：查一个**不存在**的 id（比如 `-1`），缓存没有 → 查库 → 库里也没有 → 不写缓存 → 下次还查库。

恶意请求打 `id=-1` 一万次，数据库就没了。

**解法**：

1. **空值缓存**：查不到也缓存一个"空"标记，过期时间短（如 1 分钟）
2. 布隆过滤器前置（第三阶段学过）

### ② 缓存击穿

**问题**：某个**热点 key 刚好过期**，一瞬间大量请求同时打到数据库。

**解法**：

1. 加互斥锁（只让一个线程去查库）
2. 热点数据**永不过期**，靠后台更新

### ③ 缓存雪崩

**问题**：大量 key **同一时刻集体过期**，数据库瞬间被打满。

**解法**：过期时间加随机值（`5 分钟 + random(0~60s)`）。

---

## 步骤 4｜动手：给题库详情加缓存（60 分钟，今天的核心）

目标：`/questionBank/get/vo` 第二次请求不打 SQL。

在 `QuestionBankServiceImpl` 里加：

```java
// 注意：Caffeine 不允许存 null，所以用 Optional 包一层
private final Cache<Long, Optional<QuestionBankVO>> bankCache = Caffeine.newBuilder()
        .maximumSize(1000)
        .expireAfterWrite(5, TimeUnit.MINUTES)
        .recordStats()
        .build();

public QuestionBankVO getQuestionBankVOById(long id, HttpServletRequest request) {
    // ① 先查缓存
    Optional<QuestionBankVO> cached = bankCache.getIfPresent(id);
    if (cached != null) {
        return cached.orElse(null);          // 命中"空值"说明这条不存在
    }

    // ② 缓存没有，查库
    QuestionBank questionBank = this.getById(id);
    if (questionBank == null) {
        // ③ 防穿透：空值也缓存，但过期时间短
        bankCache.put(id, Optional.empty());
        throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
    }

    QuestionBankVO vo = this.getQuestionBankVO(questionBank, request);
    bankCache.put(id, Optional.of(vo));
    return vo;
}
```

### 为什么用 `Optional`

Caffeine 的 `put(key, null)` 会抛 NPE。用 `Optional.empty()` 表示"这个 key 确实不存在"，就能防穿透。

这是很多人第一次用 Caffeine 会踩的坑。

### 别忘了失效

题库被修改/删除时，要**主动清缓存**：

```java
public boolean updateQuestionBank(QuestionBank qb) {
    boolean ok = this.updateById(qb);
    bankCache.invalidate(qb.getId());   // 删缓存
    return ok;
}
```

---

## 步骤 5｜一致性：先更库还是先删缓存（30 分钟）

标准做法叫 **Cache Aside**：

```
写：更新数据库 → 删除缓存
读：读缓存 → 没有就读库 → 回填缓存
```

**为什么是"删缓存"而不是"更新缓存"？**

- 并发写时，更新缓存可能被旧值覆盖
- 删缓存更简单，下次读自然回填

**为什么先更库、后删缓存？**

反过来（先删缓存再更库）有个经典并发问题：删完缓存 → 另一个线程读库读到旧值 → 回填旧值 → 你再更新库。结果缓存里是旧数据。

想更稳就加"延迟双删"（更新后隔 500ms 再删一次）。**知道有这回事即可，别过度设计。**

---

## 步骤 6｜压测对比（40 分钟）

连续请求 100 次同一个题库详情：

```powershell
1..100 | ForEach-Object {
  curl.exe -s -o NUL -w "%{time_total}s`n" "http://localhost:8101/api/questionBank/get/vo?id=1"
}
```

**验收**：

1. 第一次有 SQL 日志，后面 99 次**没有 SQL**
2. 打开 `cache.stats()` 打日志，命中率应该 > 95%
3. 平均耗时明显下降（记下两个数字）

---

## 步骤 7｜笔记（20 分钟）

| 记什么 | 内容 |
|---|---|
| 三级缓存 | 本地 → Redis → DB，各自适用场景 |
| 三兄弟 | 穿透（空值）/ 击穿（锁）/ 雪崩（随机过期） |
| 一致性 | Cache Aside：更库 → 删缓存 |
| 坑 | Caffeine 不能存 null |

---

## 今日自测

1. 有 Redis 了为什么还要本地缓存？
2. 缓存穿透、击穿、雪崩分别是什么？怎么解？
3. Caffeine 为什么不能存 null？怎么绕过？
4. 为什么是"删缓存"而不是"更新缓存"？
5. 本地缓存最大的问题是什么？（提示：多实例）

---

## 明天

本地缓存有个致命问题：**每个实例各存一份，用户看到的可能不一样**。HotKey 用"只缓存热的"来解决它。
