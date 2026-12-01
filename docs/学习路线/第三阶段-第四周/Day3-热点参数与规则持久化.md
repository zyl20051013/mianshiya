# Day 3｜热点参数限流 + 规则持久化

> ⏱ 约 4 小时
> 🎯 产出：单 IP 每分钟 60 次的限制，重启规则不丢
> ✅ 验收：连续刷新 70 次，被拦；重启后规则还在

---

## 步骤 1｜先想 5 分钟

昨天是"整个接口最多 2 QPS"——这会把**所有人**都限住。

真实场景要的是：**张三刷 100 次不影响李四**。

这就需要一个维度：按什么分组？答案是**调用方**——IP、用户 id、接口参数。

Sentinel 叫它**热点参数限流**（ParamFlow）。

---

## 步骤 2｜读代码：手动埋点（40 分钟）

打开 `3de1c59` 的 `controller/QuestionController.java`，搜 `/list/page/vo/sentinel`。

这里没有用注解，而是**手动埋点**：

```java
@PostMapping("/list/page/vo/sentinel")
public BaseResponse<Page<QuestionVO>> listQuestionVOByPageSentinel(
        @RequestBody QuestionQueryRequest questionQueryRequest,
        HttpServletRequest request) {
    Entry entry = null;
    try {
        String remoteAddr = NetUtils.getIpAddress(request);
        // 关键：把 IP 作为"热点参数"传进去（第 4 个参数是参数值）
        entry = SphU.entry(SentinelConstant.listQuestionVOByPage, EntryType.IN, 1, remoteAddr);
        // 被保护的业务逻辑
        Page<Question> questionPage = questionService.listQuestionByPage(questionQueryRequest);
        return ResultUtils.success(questionService.getQuestionVOPage(questionPage, request));
    } catch (BlockException e) {
        // 被限流了
        return ResultUtils.error(ErrorCode.TOO_MANY_REQUEST, "请求过于频繁，请稍后再试");
    } finally {
        if (entry != null) {
            entry.exit();
        }
    }
}
```

### 为什么要手动埋点，不用注解？

因为注解只能按"方法参数"限流，而这里要限流的维度是 **IP**——它不是方法参数，是从 `request` 里取出来的。

`SphU.entry(resource, EntryType.IN, 1, remoteAddr)` 的第 4 个参数就是"热点参数值"，对应规则里的 `paramIdx = 0`。

---

## 步骤 3｜读规则（30 分钟）

`sentinel/SentinelRulesManager.java`：

```java
ParamFlowRule rule = new ParamFlowRule(SentinelConstant.listQuestionVOByPage)
        .setParamIdx(0)        // 第 0 个热点参数（即传进去的 IP）
        .setCount(60)          // 每分钟最多 60 次
        .setDurationInSec(60); // 统计周期 60 秒
ParamFlowRuleManager.loadRules(Collections.singletonList(rule));
```

对照理解：

| 概念 | 含义 |
|---|---|
| `paramIdx` | 第几个热点参数（从 0 开始） |
| `count` | 在这个统计窗口内允许的次数 |
| `durationInSec` | 统计窗口长度（这里是 60 秒，所以是"每分钟"） |

---

## 步骤 4｜验证：手动刷新触发限流（40 分钟）

重启后端，然后循环调那个接口 70 次：

```powershell
'{"pageSize":1}' | Set-Content -Encoding utf8 "$env:TEMP\q.json"

1..70 | ForEach-Object {
  $r = curl.exe -s -X POST "http://localhost:8101/api/question/list/page/vo/sentinel" `
    -H "Content-Type: application/json" --data-binary "@$env:TEMP\q.json"
  if ($r -match '请求过于频繁') { Write-Output "第 $_ 次被限流"; break }
}
```

**验收**：大约第 60 次左右开始返回"请求过于频繁"。

### 再做一个对照实验（很重要）

把 `setCount(60)` 改成 `setCount(3)`，重启，再跑——第 4 次就被拦。

**这一步必须亲手做**，你会立刻理解"阈值是每个参数值独立计算的"。

---

## 步骤 5｜规则持久化（50 分钟，今天的重点）

### 问题

控制台配的规则存在**内存**里。应用一重启，规则全丢——线上根本没法用。

### Sentinel 的三种推送模式

| 模式 | 规则存哪 | 谁推 | 特点 |
|---|---|---|---|
| 原始模式 | 控制台内存 | 控制台 | 重启丢，只能测试 |
| **Pull** | 本地文件/DB | 客户端定时拉 | 简单，延迟高 |
| **Push** | 配置中心（Nacos） | 控制台推给中心 | 生产标准做法 |

### 项目的做法：本地文件（Pull 的简化版）

看 `SentinelRulesManager.listenRules()`：

```java
String rootPath = System.getProperty("user.dir");
File sentinelDir = new File(rootPath, "sentinel");   // 项目根目录下建 sentinel 文件夹
String flowRulePath = new File(sentinelDir, "FlowRule.json").getAbsolutePath();

// 读：文件变了自动刷新
ReadableDataSource<String, List<FlowRule>> ds = new FileRefreshableDataSource<>(flowRulePath, flowRuleListParser);
FlowRuleManager.register2Property(ds.getProperty());

// 写：控制台改规则时，回写到文件
WritableDataSource<List<FlowRule>> wds = new FileWritableDataSource<>(flowRulePath, this::encodeJson);
WritableDataSourceRegistry.registerFlowDataSource(wds);
```

**验收**：

1. 启动应用（会自动生成 `sentinel/FlowRule.json` 和 `DegradeRule.json`）
2. 在控制台改一条规则
3. 打开 `FlowRule.json` 看内容变了没有
4. 重启应用 → 规则还在

### 生产上怎么升级

把 `FileRefreshableDataSource` 换成 `NacosDataSource`，规则就存在 Nacos 里了。代码只改一行——这也是明天学 Nacos 的伏笔。

---

## 步骤 6｜想一个面试问题（20 分钟）

**问**：热点参数限流和普通限流，什么时候用哪个？

**答**：

- 普通限流：接口整体容量有限（比如数据库连接池只有 20 个），要保护系统
- 热点参数限流：要"公平"，防单个用户刷，同时不影响其他用户

两者可以叠加：整体限流兜底，热点限流防刷。

---

## 卡住了看这里

| 现象 | 原因 | 解决 |
|---|---|---|
| 调 `/sentinel` 接口 404 | 你用的是 `16d82bb`（第 9 期），这个演示接口被删了 | 用 `3de1c59` |
| 70 次都没被限流 | 规则没生效 / paramIdx 不对 | 看控制台「簇点链路」里有没有这个资源 |
| 一上来就全被限 | 上次测试的计数还在窗口内 | 等 60 秒，或重启 |
| 重启后规则丢了 | `listenRules` 没执行 / 目录没写权限 | 看项目根目录有没有 `sentinel/` 文件夹 |
| 文件生成在奇怪的地方 | `user.dir` 是启动目录 | 用 IDEA 启动时就是模块目录 |

---

## 今日自测

1. `SphU.entry` 的第 4 个参数是什么？为什么注解做不到？
2. `paramIdx = 0` 指的是哪个参数？
3. 为什么热点参数限流能"只限刷的人，不影响别人"？
4. Pull 和 Push 模式的区别？
5. `FileRefreshableDataSource` 和 `FileWritableDataSource` 分别解决什么？

---

## 明天

不用重启就能改配置——Nacos 配置中心，以及一个"看不见摸不着"的过滤器：布隆过滤器。
