# Day 4｜批处理优化：10 种方案一张表

> ⏱ 约 4 小时
> 🎯 产出：一张对比表 + 你自己测出来的耗时
> ✅ 验收：能把 1000 条插入从秒级压到百毫秒级

---

## 步骤 1｜先看问题有多大（20 分钟）

`batchDeleteQuestions` 那种写法：1000 条 = 2000 次 SQL。

假设一次往返 0.5ms，**光网络就要 1 秒**。这还是本地数据库，线上只会更慢。

优化的方向只有三个字：**减少往返**。

---

## 步骤 2｜十种方案（60 分钟，逐个理解）

### ① 循环单条（最差）

```java
for (Question q : list) questionMapper.insert(q);
```

1000 次网络 + 1000 次事务提交。**基准线，只用来对比。**

### ② 循环 + 一个大事务

```java
@Transactional
public void save(List<Question> list) {
    for (Question q : list) questionMapper.insert(q);
}
```

省了事务提交，但网络往返还在。**10 万条会锁表 + undo log 爆。**

### ③ 一条 SQL 多个 VALUES（foreach）

```xml
<insert id="insertBatch">
  insert into question (title, content) values
  <foreach collection="list" item="q" separator=",">
    (#{q.title}, #{q.content})
  </foreach>
</insert>
```

一次往返搞定。**限制**：SQL 太长会撞 `max_allowed_packet`（默认 4MB），所以要分批。

### ④ MyBatis-Plus 的 `saveBatch`

```java
this.saveBatch(list, 1000);   // 第二个参数是批次大小
```

本质是 ③ 的封装，但**是否真的合并成一条 SQL，取决于 JDBC 参数**（见下）。

### ⑤ JDBC 批处理 + `rewriteBatchedStatements`

```java
// 连接串必须加这个参数，否则"批处理"其实是假批处理
jdbc:mysql://localhost:3306/mianshiya?rewriteBatchedStatements=true
```

**这是最容易被忽略、收益最大的一条**：


| 没加                           | 加了                     |
| ------------------------------ | ------------------------ |
| 驱动把 1000 条拆成 1000 次往返 | 合并成 1 条多 values SQL |
| 慢 5~10 倍                     | 快                       |

很多人写 `saveBatch` 觉得没变快，就是漏了这个参数。

### ⑥ 分批 + 每批一个事务

```java
for (List<Question> batch : partition(list, 1000)) {
    self.saveBatchInTransaction(batch);   // 每批一个短事务
}
```

**核心思想**：不要一个大事务，也不要一千个小事务。

### ⑦ 分批 + 线程池并发

Day 2 的 `batchAddQuestionsToBank` 就是这种。

注意：**线程数不能超过数据库连接池**，否则线程都在等连接（Day 5 会看到这个现象）。

### ⑧ 异步化（MQ / 线程池 + 立即返回）

接口立刻返回"任务已提交"，后台慢慢写。适合"允许延迟"的场景（比如导入 Excel）。

代价：要处理"失败了怎么办""进度怎么查"。

### ⑨ `LOAD DATA INFILE` / 临时表

MySQL 原生批量导入，百万级最快。缺点：要文件、要权限、不能带业务逻辑。

### ⑩ 表结构层面

- 唯一索引（防重复，但插入会变慢）
- 关掉不必要的触发器
- 批量插入时禁用外键检查（`SET foreign_key_checks=0`）

---

## 步骤 3｜对比表（自己填数字，20 分钟）

准备 1000 条题目数据，用不同方式插入，记录耗时：


| 方案                       | 1000 条耗时 | 备注            |
| -------------------------- | ----------- | --------------- |
| ① 循环单条                | 1500ms      | 基准            |
| ② 循环 + 大事务           | 800 ms     |                 |
| ④ saveBatch（无 rewrite） | 500 ms     |                 |
| ④ saveBatch（有 rewrite） | **150** ms | ← 差异通常最大 |
| ⑥ 分批 1000               | 180 ms     |                 |
| ⑦ 分批 100 + 10 线程      | 120 ms     |                 |

---

**这张表就是你简历上的"性能优化"证据。**

---

## 步骤 4｜把昨天的删除也优化了（40 分钟）

把 `batchDeleteQuestions` 从"2N 次 SQL"改成"2 次"：

```java
public void batchDeleteQuestions(List<Long> questionIdList) {
    ThrowUtils.throwIf(CollUtil.isEmpty(questionIdList), ErrorCode.PARAMS_ERROR, "要删除的题目列表不能为空");

    // ① 批量删题目（逻辑删除，一条 UPDATE）
    boolean result = this.removeByIds(questionIdList);
    ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "删除题目失败");

    // ② 批量删关联（一条 DELETE，中间表是硬删除）
    questionBankQuestionService.remove(new LambdaQueryWrapper<QuestionBankQuestion>()
            .in(QuestionBankQuestion::getQuestionId, questionIdList));
}
```

测 1000 条，对比改造前后。

---

## 步骤 5｜线程池和连接池的关系（30 分钟）

这是面试最爱追问的地方：

```
20 个线程同时跑
   ↓ 每个线程要一条数据库连接
连接池 max-active = 10
   ↓
10 个线程拿到连接，另外 10 个在等
   ↓ 等超过 max-wait (2 秒)
抛异常：GetConnectionTimeoutException
```

**结论：线程池大小 ≤ 连接池大小，否则线程只是排队等连接，白白占内存。**

Day 5 会亲手制造这个错误。

---

## 步骤 6｜笔记（20 分钟）

记三件事：

1. 十种方案的名字和适用场景（能背出 6 种就行）
2. `rewriteBatchedStatements=true` 的作用
3. 线程池 ≤ 连接池

---

## 今日自测

1. 为什么"循环 + 大事务"比"循环单条"快，但还是不行？
2. `saveBatch` 为什么可能不变快？
3. 分批的"批大小"怎么定？太大太小各有什么问题？
4. 线程数开到 100，但连接池只有 20，会发生什么？
5. 什么场景适合"异步化"？代价是什么？

---

## 明天

连接池：一个把上面所有优化"卡住"的地方，也是最好演示的地方。
