# Day 2｜批量添加（后端）：线程池 + 分批 + 小事务

> ⏱ 约 4 小时
> 🎯 产出：看懂并把这段代码默写出来
> ✅ 验收：能说出每一行为什么这么写，包括那个"自注入"的坑

---

## 步骤 1｜先读一遍（30 分钟）

打开 `service/impl/QuestionBankQuestionServiceImpl.java`，找 `batchAddQuestionsToBank`（约 213 行）。

整体结构：

```java
public void batchAddQuestionsToBank(List<Long> questionIdList, long questionBankId, User loginUser) {
    // ① 参数校验
    // ② 查这批题目里哪些真实存在
    // ③ 建线程池
    // ④ 分批，每批 1000，异步提交
    // ⑤ 等待全部完成
    // ⑥ 关闭线程池
}
```

下面逐段拆。

---

## 步骤 2｜① 参数校验（20 分钟）

```java
ThrowUtils.throwIf(CollUtil.isEmpty(questionIdList), ErrorCode.PARAMS_ERROR, "题目列表不能为空");
ThrowUtils.throwIf(questionBankId <= 0, ErrorCode.PARAMS_ERROR, "题库 id 非法");
ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR);
```

为什么 `loginUser` 要单独判？因为 Service 是"可被任何地方调用"的，不能假设上层一定登录了。

---

## 步骤 3｜② 过滤不存在的题目（25 分钟）

```java
LambdaQueryWrapper<Question> wrapper = Wrappers.lambdaQuery(Question.class)
        .in(Question::getId, questionIdList)
        .select(Question::getId);
List<Long> validQuestionIdList = questionService.list(wrapper)
        .stream().map(Question::getId).collect(Collectors.toList());
```

**一次 `in` 查询**，而不是循环 `getById`。这就是第一阶段学的"避免 N+1"。

三个细节：

- `select(Question::getId)`：只查 id 列，不查 content/answer 这种大字段
- 返回的是"真实存在的 id 列表"，天然去掉了不存在的
- 如果 `validQuestionIdList` 为空，后面直接 return（否则白建线程池）

---

## 步骤 4｜③ 线程池（30 分钟，重点）

```java
ThreadPoolExecutor customExecutor = new ThreadPoolExecutor(
        20,                                   // 核心线程数
        50,                                   // 最大线程数
        60L, TimeUnit.SECONDS,                // 空闲存活时间
        new LinkedBlockingQueue<>(10000),     // 阻塞队列
        new ThreadPoolExecutor.CallerRunsPolicy()   // 拒绝策略
);
```

三个参数怎么定的（面试必问）：

| 参数 | 值 | 理由 |
|---|---|---|
| 核心线程 | 20 | 任务是 IO 密集型（等数据库），线程数可以 > CPU 核数 |
| 最大线程 | 50 | 突发时扩容上限，防止把数据库打垮 |
| 队列 | 10000 | 够大但不无限（`LinkedBlockingQueue` 默认是 `Integer.MAX_VALUE`，**会 OOM**） |
| 拒绝策略 | `CallerRunsPolicy` | 队列满时让调用线程自己跑，**天然限速**，不丢任务 |

### 这段代码有一个可以改进的地方（记进笔记）

每次调用都 `new` 一个线程池，用完 `shutdown()`——**创建和销毁线程池本身有开销**，而且并发调用时会创建多个池。

改进：做成一个 Spring Bean（`ThreadPoolTaskExecutor`），全局共享，用 `@Async` 或直接注入。

> 面试时你可以说："这个实现是教学向的简化，生产上我会注入共享线程池。" 这句话很值钱。

---

## 步骤 5｜④ 分批 + 异步（40 分钟，今天的主菜）

```java
List<CompletableFuture<Void>> futures = new ArrayList<>();
int batchSize = 1000;
int total = validQuestionIdList.size();

for (int i = 0; i < total; i += batchSize) {
    List<Long> subList = validQuestionIdList.subList(i, Math.min(i + batchSize, total));
    List<QuestionBankQuestion> list = subList.stream().map(qid -> {
        QuestionBankQuestion qbq = new QuestionBankQuestion();
        qbq.setQuestionBankId(questionBankId);
        qbq.setQuestionId(qid);
        qbq.setUserId(loginUser.getId());
        return qbq;
    }).collect(Collectors.toList());

    CompletableFuture<Void> future = CompletableFuture.runAsync(
            () -> questionBankQuestionService.batchAddQuestionsToBankInner(list),
            customExecutor);
    futures.add(future);
}

CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
```

### 为什么每批 1000

| 太小 | 太大 |
|---|---|
| 批次多，线程调度开销大 | 单批事务长，锁和 undo log 压力大 |
| | 一条 SQL 的参数过多（MySQL 有 `max_allowed_packet` 限制） |

1000 是经验值。真实项目要压测后调。

### `allOf(...).join()` 是什么

`runAsync` 只是**提交任务**，不等结果。`join()` 才是"等所有批次都干完"。

没有它，方法会立刻返回，线程池马上被 `shutdown()`，任务可能还没跑完。

---

## 步骤 6｜⑤ 那个"自注入"的坑（40 分钟，全周最重要）

看这一行：

```java
questionBankQuestionService.batchAddQuestionsToBankInner(list)
```

为什么不是 `this.batchAddQuestionsToBankInner(list)`？

因为 `batchAddQuestionsToBankInner` 上有 `@Transactional`：

```java
@Override
@Transactional(rollbackFor = Exception.class)
public void batchAddQuestionsToBankInner(List<QuestionBankQuestion> questionBankQuestions) {
    boolean result = this.saveBatch(questionBankQuestions);
    ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "向题库添加题目失败");
}
```

**`@Transactional` 是靠 Spring AOP 代理实现的。** `this.xxx()` 调用的是原始对象，不走代理 → **事务不生效**。

所以类里必须注入自己（自注入）：

```java
@Resource
private QuestionBankQuestionService questionBankQuestionService;   // 指向代理对象
```

这样 `questionBankQuestionService.xxx()` 才会经过代理，事务才生效。

### 这是面试高频题

> 问：为什么 `@Transactional` 加在同类方法上不生效？
> 答：AOP 代理拦截的是"外部调用"，`this` 调用不经过代理。解法有三种：自注入、`AopContext.currentProxy()`、拆到另一个 Bean。

---

## 步骤 7｜⑥ 异常处理（25 分钟）

```java
} catch (DataIntegrityViolationException e) {
    log.error("数据库唯一键冲突...", e.getMessage());
    throw new BusinessException(ErrorCode.OPERATION_ERROR, "题目已存在于该题库，无法重复添加");
} catch (DataAccessException e) {
    log.error("数据库连接/事务问题...", e.getMessage());
    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "数据库操作失败");
}
```

为什么会有唯一键冲突？因为 `question_bank_question` 上有 `UNIQUE(questionBankId, questionId)`。

前面明明查过"已关联"的，为什么还会冲突？**并发**——两个管理员同时加同一道题，都通过了检查，插入时数据库兜底。

**这就是"唯一索引是最后一道防线"的含义。**

---

## 步骤 8｜实测（30 分钟）

准备 1000 个题目 id（可以写个循环批量插入），然后调：

```
POST /api/questionBankQuestion/add/batch
{"questionIdList": [...], "questionBankId": 1}
```

用 doc.html 或脚本，看后端耗时（日志里 `batchAddQuestionsToBank` 前后打时间）。

**对比实验**：把 `batchSize` 改成 100，再跑一次，感受耗时变化。

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| 全部失败，提示已存在 | 之前测过，数据还在 | 先清空关联表 |
| 部分批次失败但接口返回成功 | 异常被线程池吞了 | `join()` 会抛 `CompletionException`，要捕获解包 |
| 数据库连接被打满 | 线程太多 / 连接池太小 | 降线程数或调 Druid（Day 5） |
| 事务不生效 | 用了 `this.` 调用 | 改成注入的 service 调用 |

---

## 今日自测

1. 为什么用一次 `in` 查询，而不是循环 `getById`？
2. 线程池的 5 个参数分别是什么？`CallerRunsPolicy` 为什么好？
3. 为什么 `LinkedBlockingQueue` 一定要给容量？
4. `@Transactional` 为什么在 `this.xxx()` 上不生效？三种解法是什么？
5. 为什么查过重复了，还要靠唯一索引兜底？

---

## 明天

反过来看"删除"：同样是批量，为什么作者写得比"添加"朴素得多？以及前端多选怎么做。
